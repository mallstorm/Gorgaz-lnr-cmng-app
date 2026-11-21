package app.gaslk.core.network

import app.gaslk.core.model.DashboardSnapshot
import app.gaslk.core.network.parsers.ProfilePageParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MultipartBody
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import org.jsoup.Jsoup
import okhttp3.OkHttpClient
import okhttp3.Request
import app.gaslk.core.network.parsers.PublicAuthPageParser

class AuthGateway(
    private val client: OkHttpClient,
    private val cookieJar: PersistentCookieJar,
    private val sessionContext: SessionContext,
    private val operationContextStore: OperationContextStore,
    private val publicAuthPageParser: PublicAuthPageParser = PublicAuthPageParser(),
    private val profilePageParser: ProfilePageParser = ProfilePageParser(),
) {
    data class CaptchaChallenge(
        val code: String,
        val imageBytes: ByteArray,
        val mimeType: String,
    )

    data class PublicOperationResult(val success: Boolean, val message: String)

    suspend fun login(login: String, password: String): DashboardSnapshot = withContext(Dispatchers.IO) {
        loadLandingHtml()
        val url = BackendConfig.baseUrl.resolve("/local/ajax/auth.php")!!
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("username", login.trim())
            .addFormDataPart("password", password)
            .addFormDataPart("remember", "true")
            .addFormDataPart("sessid", sessionContext.sessid().orEmpty())
            .addFormDataPart("action", "login")
            .addFormDataPart("ajax", "Y")
            .build()
        val request = Request.Builder().url(url)
            .header("Accept", "application/json")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Referer", BackendConfig.baseUrl.resolve("/lk/").toString())
            .post(body).build()
        client.newCall(request).await().use { response ->
            val raw = response.body.string()
            if (ChallengeDetector.isDdosGuardPage(raw)) {
                throw BackendCompatibilityException("Login requires additional verification")
            }
            if (!response.isSuccessful) throw BackendHttpException(response.code)
            val obj = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrElse {
                throw BackendCompatibilityException("Login returned non-JSON response")
            }
            if (obj["success"]?.jsonPrimitive?.booleanOrNull != true) {
                if (obj["requires_verification"]?.jsonPrimitive?.booleanOrNull == true) {
                    throw AuthenticationRejectedException("E-mail не подтверждён. Перейдите по ссылке из письма и повторите вход.")
                }
                throw AuthenticationRejectedException(extractAuthError(serverMessage(obj).orEmpty()))
            }
        }
        // An AJAX success alone is not an authenticated account. Confirm the server-side cookie session.
        val profile = BackendConfig.baseUrl.resolve("/lk/profile.php")!!
        val confirmed = SessionPageClient(client).get(Request.Builder().url(profile).get().build()).use { response ->
            val html = response.body.string()
            if (!response.isSuccessful || response.request.url.encodedPath != "/lk/profile.php" ||
                BackendPageClassifier.classify(html) != BackendPageKind.CONTENT ||
                Jsoup.parse(html).selectFirst(".dropdown-item.active[data-account], .account-info .account-number") == null
            ) {
                throw AuthenticationRejectedException("Сервис не подтвердил вход в личный кабинет")
            }
            val parsed = profilePageParser.parse(html, response.request.url)
            sessionContext.updateSessid(parsed.sessid)
            operationContextStore.replace(parsed.operationContext)
            parsed.dashboard
        }
        cookieJar.checkpoint()
        confirmed
    }

    /** Loads a fresh CAPTCHA using the same cookie session as the registration form. */
    suspend fun loadRegistrationCaptcha(): CaptchaChallenge = withContext(Dispatchers.IO) {
        val html = loadLandingHtml()
        val descriptor = publicAuthPageParser.parseCaptcha(html, BackendConfig.baseUrl.resolve("/lk/")!!)
        val code = descriptor.code
        val imageUrl = descriptor.imageUrl

        val imageRequest = Request.Builder().url(imageUrl).header("Referer", BackendConfig.baseUrl.resolve("/lk/").toString()).get().build()
        client.newCall(imageRequest).await().use { response ->
            if (!response.isSuccessful) throw BackendHttpException(response.code)
            val bytes = response.body.bytes()
            if (bytes.isEmpty()) throw BackendCompatibilityException("Registration CAPTCHA image is empty")
            CaptchaChallenge(code, bytes, response.header("Content-Type").orEmpty().substringBefore(';').ifBlank { "image/jpeg" })
        }
    }

    /** Current site's AJAX registration fields; the server owns validation and consent checks. */
    suspend fun register(
        firstName: String,
        lastName: String,
        email: String,
        phone: String,
        password: String,
        passwordRetype: String,
        consent: Boolean,
    ): PublicOperationResult = withContext(Dispatchers.IO) {
        require(consent) { "Consent is required" }
        loadLandingHtml()
        // Same multipart contract as the site's sendAuthRequest('register', …): `agree` is required.
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("agree", "1")
            .addFormDataPart("firstName", firstName.trim())
            .addFormDataPart("lastName", lastName.trim())
            .addFormDataPart("email", email.trim())
            .addFormDataPart("phone", phone.trim())
            .addFormDataPart("password", password)
            .addFormDataPart("confirmPassword", passwordRetype)
            .addFormDataPart("sessid", sessionContext.sessid().orEmpty())
            .addFormDataPart("action", "register")
            .addFormDataPart("ajax", "Y").build()
        val obj = authJson(body)
        if (obj["success"]?.jsonPrimitive?.booleanOrNull != true) {
            throw BackendOperationException(serverMessage(obj) ?: "Сервис отклонил регистрацию")
        }
        val needsVerification = obj["requires_verification"]?.jsonPrimitive?.booleanOrNull == true
        PublicOperationResult(
            true,
            if (needsVerification) "Регистрация выполнена. Подтвердите e-mail по ссылке из письма, затем войдите."
            else "Регистрация выполнена. Теперь можно войти.",
        )
    }

    suspend fun recoverPassword(email: String): PublicOperationResult = withContext(Dispatchers.IO) {
        loadLandingHtml()
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("email", email.trim())
            .addFormDataPart("sessid", sessionContext.sessid().orEmpty())
            .addFormDataPart("action", "forgot")
            .addFormDataPart("ajax", "Y").build()
        val obj = authJson(body)
        if (obj["success"]?.jsonPrimitive?.booleanOrNull != true) {
            throw BackendOperationException(serverMessage(obj) ?: "Сервис не подтвердил отправку инструкции")
        }
        PublicOperationResult(
            true,
            serverText(obj["message"]) ?: "Если адрес зарегистрирован, инструкция будет отправлена на e-mail.",
        )
    }

    private suspend fun authJson(body: MultipartBody): kotlinx.serialization.json.JsonObject {
        val request = Request.Builder().url(BackendConfig.baseUrl.resolve("/local/ajax/auth.php")!!)
            .header("Accept", "application/json")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Referer", BackendConfig.baseUrl.resolve("/lk/").toString())
            .post(body).build()
        return client.newCall(request).await().use { response ->
            val raw = response.body.string()
            if (ChallengeDetector.isDdosGuardPage(raw)) throw BackendCompatibilityException("Authentication verification required")
            if (!response.isSuccessful) throw BackendHttpException(response.code)
            runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrElse {
                throw BackendCompatibilityException("Authentication returned non-JSON response")
            }
        }
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        try {
            val sessid = sessionContext.sessid()
            if (sessid != null) {
                val url = BackendConfig.baseUrl.resolve("/lk/")!!.newBuilder()
                    .addQueryParameter("logout", "yes")
                    .addQueryParameter("sessid", sessid)
                    .build()
                client.newCall(Request.Builder().url(url).get().build()).await().close()
            }
        } finally {
            clearLocalSession()
        }
    }

    fun clearLocalSession() {
        sessionContext.clear()
        operationContextStore.clear()
        cookieJar.clear()
    }

    private suspend fun loadLandingHtml(): String {
        val request = Request.Builder().url(BackendConfig.baseUrl.resolve("/lk/")!!).get().build()
        return SessionPageClient(client).get(request).use { response ->
            val html = response.body.string()
            if (ChallengeDetector.isDdosGuardPage(html)) {
                throw BackendCompatibilityException("DDoS-Guard challenge requires compatibility update")
            }
            if (response.code >= 500) throw BackendHttpException(response.code)
            if (!response.isSuccessful) throw BackendHttpException(response.code)
            html
        }
    }

    /** The site returns validation problems as `errors: [...]` and notices as `message`. */
    private fun serverMessage(obj: kotlinx.serialization.json.JsonObject): String? {
        val errors = (obj["errors"] as? kotlinx.serialization.json.JsonArray)
            ?.mapNotNull { serverText(it) }
            ?.takeIf { it.isNotEmpty() }
            ?.joinToString("\n")
        return errors ?: serverText(obj["message"]) ?: serverText(obj["error"])
    }

    private fun serverText(element: kotlinx.serialization.json.JsonElement?): String? =
        (element as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
            ?.replace(Regex("<[^>]+>"), " ")
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals("null", true) }

    private fun extractAuthError(html: String): String {
        val lower = html.lowercase()
        return when {
            "невер" in lower && ("логин" in lower || "парол" in lower) -> "Неверный логин или пароль"
            "captcha" in lower -> "Сервис запросил дополнительную проверку"
            else -> "Не удалось выполнить вход"
        }
    }


}
