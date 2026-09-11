package app.gaslk.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import app.gaslk.core.network.parsers.PublicAuthPageParser

class AuthGateway(
    private val client: OkHttpClient,
    private val cookieJar: PersistentCookieJar,
    private val sessionContext: SessionContext,
    private val operationContextStore: OperationContextStore,
    private val publicAuthPageParser: PublicAuthPageParser = PublicAuthPageParser(),
) {
    data class CaptchaChallenge(
        val code: String,
        val imageBytes: ByteArray,
        val mimeType: String,
    )

    data class PublicOperationResult(val success: Boolean, val message: String)

    suspend fun login(login: String, password: String) = withContext(Dispatchers.IO) {
        loadLandingHtml()
        val url = BackendConfig.baseUrl.resolve("/lk/?login=yes")!!
        val body = FormBody.Builder()
            .add("AUTH_FORM", "Y")
            .add("TYPE", "AUTH")
            .add("backurl", "/lk/")
            .add("USER_LOGIN", login.trim())
            .add("USER_PASSWORD", password)
            .add("USER_REMEMBER", "Y")
            .add("Login", "Войти")
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Referer", BackendConfig.baseUrl.resolve("/lk/").toString())
            .post(body)
            .build()

        client.newCall(request).execute().use { response ->
            val responseBody = response.body.string()
            if (ChallengeDetector.isDdosGuardPage(responseBody)) {
                throw BackendCompatibilityException("DDoS-Guard challenge requires compatibility update")
            }
            if (response.code in 300..399) {
                val location = response.header("Location").orEmpty()
                val target = url.resolve(location)
                if (target == null || !SessionPageClient.sameOrigin(url, target)) {
                    throw BackendCompatibilityException("Unexpected login redirect")
                }
                SessionPageClient(client).get(
                    Request.Builder().url(target).get().build(),
                ).use { confirmed ->
                    val html = confirmed.body.string()
                    if (ChallengeDetector.isDdosGuardPage(html)) {
                        throw BackendCompatibilityException("Session confirmation requires additional verification")
                    }
                    if (!confirmed.isSuccessful) throw BackendHttpException(confirmed.code)
                    if (BackendPageClassifier.classify(html) == BackendPageKind.LOGIN || !looksAuthenticated(html)) {
                        throw AuthenticationRejectedException(extractAuthError(html))
                    }
                }
                cookieJar.checkpoint()
                return@withContext
            }
            if (response.isSuccessful &&
                BackendPageClassifier.classify(responseBody) != BackendPageKind.LOGIN &&
                looksAuthenticated(responseBody)
            ) {
                cookieJar.checkpoint()
                return@withContext
            }
            if (response.isSuccessful) throw AuthenticationRejectedException(extractAuthError(responseBody))
            throw BackendHttpException(response.code)
        }
    }

    /** Loads a fresh CAPTCHA using the same cookie session as the registration form. */
    suspend fun loadRegistrationCaptcha(): CaptchaChallenge = withContext(Dispatchers.IO) {
        val html = loadLandingHtml()
        val descriptor = publicAuthPageParser.parseCaptcha(html, BackendConfig.baseUrl.resolve("/lk/")!!)
        val code = descriptor.code
        val imageUrl = descriptor.imageUrl

        val imageRequest = Request.Builder().url(imageUrl).header("Referer", BackendConfig.baseUrl.resolve("/lk/").toString()).get().build()
        client.newCall(imageRequest).execute().use { response ->
            if (!response.isSuccessful) throw BackendHttpException(response.code)
            val bytes = response.body.bytes()
            if (bytes.isEmpty()) throw BackendCompatibilityException("Registration CAPTCHA image is empty")
            CaptchaChallenge(code, bytes, response.header("Content-Type").orEmpty().substringBefore(';').ifBlank { "image/jpeg" })
        }
    }

    /**
     * Public registration form contract recovered from the service landing page.
     * The CAPTCHA is never bypassed or solved automatically.
     */
    suspend fun register(
        login: String,
        password: String,
        passwordRetype: String,
        captchaCode: String,
        captchaWord: String,
        consent: Boolean,
    ): PublicOperationResult = withContext(Dispatchers.IO) {
        require(consent) { "Consent is required" }
        val url = BackendConfig.baseUrl.resolve("/lk/")!!
        val body = FormBody.Builder()
            .add("loginUser", login.trim())
            .add("passwrd", password)
            .add("passwordRetype", passwordRetype)
            .add("captcha_code", captchaCode)
            .add("captcha_word", captchaWord.trim())
            .add("consent", "Y")
            .add("register", "1")
            .build()
        val html = postPublicForm(url.toString(), body)
        val error = publicAuthPageParser.registrationError(html)
        if (error != null) throw BackendOperationException(error)
        val message = when {
            html.contains("успеш", true) -> "Регистрация выполнена. Теперь можно войти."
            html.contains("зарегистр", true) -> "Запрос регистрации отправлен. Теперь попробуйте войти."
            else -> "Регистрация отправлена. Проверьте результат входом в аккаунт."
        }
        PublicOperationResult(true, message)
    }

    suspend fun recoverPassword(email: String): PublicOperationResult = withContext(Dispatchers.IO) {
        val url = BackendConfig.baseUrl.resolve("/lk/")!!
        val body = FormBody.Builder()
            .add("changePassword", "1")
            .add("changePasswordLogin", email.trim())
            .build()
        val html = postPublicForm(url.toString(), body)
        val lower = html.lowercase()
        if ("ошиб" in lower && "email" !in lower && "e-mail" !in lower) {
            throw BackendOperationException("Сервис не принял запрос восстановления")
        }
        PublicOperationResult(true, "Если адрес зарегистрирован в сервисе, инструкции по восстановлению будут отправлены на e-mail.")
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        try {
            val sessid = sessionContext.sessid()
            if (sessid != null) {
                val url = BackendConfig.baseUrl.resolve("/lk/")!!.newBuilder()
                    .addQueryParameter("logout", "yes")
                    .addQueryParameter("sessid", sessid)
                    .build()
                client.newCall(Request.Builder().url(url).get().build()).execute().close()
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

    private fun loadLandingHtml(): String {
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

    private fun postPublicForm(url: String, body: FormBody): String {
        val request = Request.Builder()
            .url(url)
            .header("Referer", BackendConfig.baseUrl.resolve("/lk/").toString())
            .post(body)
            .build()
        return client.newCall(request).execute().use { response ->
            val html = response.body.string()
            if (ChallengeDetector.isDdosGuardPage(html)) throw BackendCompatibilityException("DDoS-Guard challenge requires compatibility update")
            if (!response.isSuccessful && response.code !in 300..399) throw BackendHttpException(response.code)
            html
        }
    }

    private fun looksAuthenticated(html: String): Boolean =
        html.contains("profile.php", ignoreCase = true) ||
            html.contains("Баланс", ignoreCase = true) ||
            html.contains("История показаний", ignoreCase = true)

    private fun extractAuthError(html: String): String {
        val lower = html.lowercase()
        return when {
            "невер" in lower && ("логин" in lower || "парол" in lower) -> "Неверный логин или пароль"
            "captcha" in lower -> "Сервис запросил дополнительную проверку"
            else -> "Не удалось выполнить вход"
        }
    }


}

