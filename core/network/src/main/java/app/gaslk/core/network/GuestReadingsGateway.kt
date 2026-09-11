package app.gaslk.core.network

import app.gaslk.core.network.parsers.GuestReadingsContractResolver
import app.gaslk.core.network.parsers.GuestReadingsPageParser
import app.gaslk.core.network.parsers.GuestReadingsResponseParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class GuestReadingsGateway(
    private val client: OkHttpClient,
    private val cookieJar: GuestReadingsCookieJar,
    private val json: Json,
    private val pageParser: GuestReadingsPageParser = GuestReadingsPageParser(),
    private val responseParser: GuestReadingsResponseParser = GuestReadingsResponseParser(),
    private val payloadFactory: GuestReadingsPayloadFactory = GuestReadingsPayloadFactory(),
    private val contractResolver: GuestReadingsContractResolver = GuestReadingsContractResolver(pageParser),
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val dateFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    private val origin = "https://www.chmng.ru"
    private val browserUserAgent =
        "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36"

    suspend fun loadBootstrap(): GuestReadingsBootstrap = withContext(Dispatchers.IO) {
        val parsed = loadPage()
        GuestReadingsBootstrap(
            branches = parsed.branches,
            managements = parsed.managements,
            fields = parsed.fields,
            captcha = loadCaptcha(parsed.captcha),
            accountMaxLength = parsed.accountMaxLength,
        )
    }

    suspend fun refreshCaptcha(): GuestCaptchaChallenge = withContext(Dispatchers.IO) {
        val parsed = loadPage()
        loadCaptcha(parsed.captcha)
    }

    suspend fun loadMeters(
        accountNumber: String,
        branch: GuestBranchOption,
        fields: GuestReadingsFieldNames,
    ): List<GuestMeter> {
        val account = normalizeAccount(accountNumber)
        val payload = payloadFactory.meters(account, branch, fields)
        return responseParser.parseMeters(postJson(payload))
    }

    suspend fun verify(
        branch: GuestBranchOption,
        management: GuestManagementOption,
        accountNumber: String,
        newValue: String,
        meter: GuestMeter,
        captchaCode: String,
        captchaWord: String,
        consent: Boolean,
        fields: GuestReadingsFieldNames,
    ): GuestReadingVerification {
        require(consent) { "Consent is required" }
        val account = normalizeAccount(accountNumber)
        val reading = normalizeReading(newValue)
        val captcha = captchaWord.trim()
        if (captcha.isBlank()) throw IllegalArgumentException("CAPTCHA is required")

        val payload = payloadFactory.verify(
            branch = branch,
            management = management,
            accountNumber = account,
            newValue = reading,
            meter = meter,
            captchaCode = captchaCode.trim(),
            captchaWord = captcha,
            fields = fields,
        )
        val today = LocalDate.now().format(dateFormatter)
        return responseParser.parseVerification(
            element = postJson(payload),
            branchLabel = branch.label,
            managementLabel = management.label,
            accountNumber = account,
            newValue = reading,
            dateFallback = today,
            base = branch.base,
        )
    }

    suspend fun submit(verification: GuestReadingVerification): GuestReadingSubmissionResult {
        val payload = payloadFactory.submit(verification)
        return responseParser.parseSubmission(postJson(payload))
    }

    fun resetSession() {
        cookieJar.clear()
    }

    private fun loadPage(): GuestReadingsPageParser.ParsedPage {
        val request = Request.Builder()
            .url(GuestReadingsEndpointPolicy.requireAllowed(GuestReadingsConfig.formUrl))
            .header("User-Agent", browserUserAgent)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "ru-RU,ru;q=0.9")
            .header("Cache-Control", "no-cache")
            .header("Upgrade-Insecure-Requests", "1")
            .header("Sec-Fetch-Site", "none")
            .header("Sec-Fetch-Mode", "navigate")
            .header("Sec-Fetch-Dest", "document")
            .get()
            .build()
        return executeSafeGet(request).use { response ->
            val html = response.body.string()
            if (ChallengeDetector.isDdosGuardPage(html)) {
                throw BackendCompatibilityException("Public readings service requested anti-bot challenge")
            }
            if (!response.isSuccessful) throw BackendHttpException(response.code)
            contractResolver.parse(html, response.request.url)
        }
    }

    private fun loadCaptcha(descriptor: GuestCaptchaDescriptor): GuestCaptchaChallenge {
        val request = Request.Builder()
            .url(GuestReadingsEndpointPolicy.requireAllowed(descriptor.imageUrl))
            .header("User-Agent", browserUserAgent)
            .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
            .header("Accept-Language", "ru-RU,ru;q=0.9")
            .header("Referer", GuestReadingsConfig.formUrl.toString())
            .header("Sec-Fetch-Site", "same-origin")
            .header("Sec-Fetch-Mode", "no-cors")
            .header("Sec-Fetch-Dest", "image")
            .get()
            .build()
        return executeSafeGet(request).use { response ->
            if (!response.isSuccessful) throw BackendHttpException(response.code)
            val bytes = response.body.bytes()
            if (bytes.isEmpty()) throw BackendCompatibilityException("Guest CAPTCHA image is empty")
            val mime = response.header("Content-Type").orEmpty().substringBefore(';')
                .ifBlank { "image/jpeg" }
            if (!mime.startsWith("image/", ignoreCase = true)) {
                throw BackendCompatibilityException("Guest CAPTCHA response is not an image")
            }
            GuestCaptchaChallenge(descriptor.code, bytes, mime)
        }
    }

    private suspend fun postJson(payload: kotlinx.serialization.json.JsonObject): JsonElement = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(GuestReadingsEndpointPolicy.requireAllowed(GuestReadingsConfig.responseUrl))
            .header("User-Agent", browserUserAgent)
            .header("Accept", "application/json, text/plain, */*")
            .header("Accept-Language", "ru-RU,ru;q=0.9")
            .header("Origin", origin)
            .header("Referer", GuestReadingsConfig.formUrl.toString())
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Sec-Fetch-Site", "same-origin")
            .header("Sec-Fetch-Mode", "cors")
            .header("Sec-Fetch-Dest", "empty")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { response ->
            ensureNoRedirect(response.code)
            val body = response.body.string()
            if (ChallengeDetector.isDdosGuardPage(body)) {
                throw BackendCompatibilityException("Public readings service requested anti-bot challenge")
            }
            if (!response.isSuccessful) throw BackendHttpException(response.code)
            if (body.isBlank()) throw BackendCompatibilityException("Guest readings response is empty")
            runCatching { json.parseToJsonElement(body) }.getOrElse {
                throw BackendCompatibilityException("Guest readings response is not JSON")
            }
        }
    }

    /**
     * GET redirects are safe to follow only while they remain inside the CHMNG HTTPS allowlist.
     * The public site may canonicalize www/trailing-slash/captcha URLs. Mutating POST requests
     * remain redirect-blocked to avoid replaying a reading against an unexpected endpoint.
     */
    private fun executeSafeGet(initialRequest: Request, maxRedirects: Int = 3): Response {
        var request = initialRequest
        repeat(maxRedirects + 1) { attempt ->
            val response = client.newCall(request).execute()
            if (response.code !in 300..399) return response

            val location = response.header("Location")
            val previousUrl = response.request.url
            if (location.isNullOrBlank()) {
                response.close()
                throw BackendCompatibilityException("Guest readings GET redirect has no Location")
            }
            val nextUrl = previousUrl.resolve(location)
            if (nextUrl == null) {
                response.close()
                throw BackendCompatibilityException("Guest readings GET redirect URL is invalid")
            }
            GuestReadingsEndpointPolicy.requireAllowed(nextUrl)
            response.close()

            if (attempt >= maxRedirects) {
                throw BackendCompatibilityException("Too many redirects in guest readings flow")
            }
            request = request.newBuilder()
                .url(nextUrl)
                .header("Referer", previousUrl.toString())
                .build()
        }
        throw BackendCompatibilityException("Guest readings GET redirect loop")
    }

    private fun ensureNoRedirect(code: Int) {
        if (code in 300..399) {
            throw BackendCompatibilityException("Unexpected redirect in guest readings mutation flow")
        }
    }

    private fun normalizeAccount(value: String): String {
        val digits = value.filter(Char::isDigit)
        require(digits.length == 12) { "Guest account number must contain 12 digits" }
        return digits
    }

    private fun normalizeReading(value: String): String {
        val normalized = value.trim().replace(',', '.')
        require(normalized.matches(Regex("\\d{1,12}(?:\\.\\d{1,3})?"))) { "Invalid guest meter reading" }
        return normalized
    }
}
