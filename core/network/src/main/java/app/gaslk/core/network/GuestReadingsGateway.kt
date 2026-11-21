package app.gaslk.core.network

import app.gaslk.core.network.parsers.GuestReadingsPageParser
import app.gaslk.core.network.parsers.GuestReadingsResponseParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Native client of the public reading form. Uses its own in-memory cookie jar (PHP session and
 * DDoS-Guard cookies), never the cabinet session, and keeps nothing on disk.
 */
class GuestReadingsGateway(
    private val client: OkHttpClient,
    private val cookieJar: GuestReadingsCookieJar,
    private val json: Json,
    private val pageParser: GuestReadingsPageParser = GuestReadingsPageParser(),
    private val responseParser: GuestReadingsResponseParser = GuestReadingsResponseParser(),
    private val payloadFactory: GuestReadingsPayloadFactory = GuestReadingsPayloadFactory(),
) {
    private val jsonMediaType = "application/json".toMediaType()
    private val dateFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    private val userAgent =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36"

    /** Loads the branch/management lists and a CAPTCHA bound to a fresh PHP session. */
    suspend fun loadForm(): GuestForm = withContext(Dispatchers.IO) {
        val page = loadPage()
        GuestForm(page.branches, page.managements, loadCaptcha(page.captcha))
    }

    /** New CAPTCHA: the code issued by a rejection, otherwise a reloaded page. */
    suspend fun refreshCaptcha(issued: GuestCaptcha? = null): GuestCaptchaImage = withContext(Dispatchers.IO) {
        loadCaptcha(issued ?: loadPage().captcha)
    }

    suspend fun loadMeters(accountNumber: String, branch: GuestBranch): List<GuestMeter> {
        val (_, body) = postJson(payloadFactory.meters(normalizeAccount(accountNumber, branch), branch))
        return responseParser.parseMeters(body)
    }

    suspend fun verify(request: GuestReadingRequest): GuestVerification {
        val normalized = request.copy(
            accountNumber = normalizeAccount(request.accountNumber, request.branch),
            reading = normalizeReading(request.reading),
            captchaWord = request.captchaWord.trim(),
        )
        require(normalized.captchaWord.isNotEmpty()) { "CAPTCHA is required" }
        require(!normalized.branch.requiresManagement || normalized.management != null) { "Management is required" }
        val (code, body) = postJson(payloadFactory.verify(normalized))
        return responseParser.parseVerification(code, body, normalized, LocalDate.now().format(dateFormatter))
    }

    suspend fun submit(verification: GuestVerification): GuestSubmissionResult {
        val (code, body) = postJson(payloadFactory.submit(verification))
        return responseParser.parseSubmission(code, body, verification.pay)
    }

    fun resetSession() = cookieJar.clear()

    private suspend fun loadPage(): GuestReadingsPageParser.ParsedPage {
        val request = Request.Builder()
            .url(GuestReadingsEndpointPolicy.requireAllowed(GuestReadingsConfig.formUrl))
            .header("User-Agent", userAgent)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "ru-RU,ru;q=0.9")
            .header("Cache-Control", "no-cache")
            .get()
            .build()
        return safeGet(request).use { response ->
            val html = response.body.string()
            if (ChallengeDetector.isDdosGuardPage(html)) {
                throw BackendCompatibilityException("Public readings service requested anti-bot challenge")
            }
            if (!response.isSuccessful) throw BackendHttpException(response.code)
            pageParser.parse(html, response.request.url)
        }
    }

    private suspend fun loadCaptcha(captcha: GuestCaptcha): GuestCaptchaImage {
        val request = Request.Builder()
            .url(GuestReadingsEndpointPolicy.requireAllowed(captcha.imageUrl))
            .header("User-Agent", userAgent)
            .header("Accept", "image/avif,image/webp,image/*,*/*;q=0.8")
            .header("Referer", GuestReadingsConfig.formUrl.toString())
            .get()
            .build()
        return safeGet(request).use { response ->
            if (!response.isSuccessful) throw BackendHttpException(response.code)
            val bytes = response.body.bytes()
            val mime = response.header("Content-Type").orEmpty().substringBefore(';').ifBlank { "image/jpeg" }
            if (bytes.isEmpty() || !mime.startsWith("image/", true)) {
                throw BackendCompatibilityException("Guest CAPTCHA response is not an image")
            }
            GuestCaptchaImage(captcha.code, bytes, mime)
        }
    }

    /** POSTs JSON; 4xx bodies are returned too because they carry the error and a new CAPTCHA. */
    private suspend fun postJson(payload: JsonObject): Pair<Int, JsonElement?> {
        val request = Request.Builder()
            .url(GuestReadingsEndpointPolicy.requireAllowed(GuestReadingsConfig.responseUrl))
            .header("User-Agent", userAgent)
            .header("Accept", "application/json, text/plain, */*")
            .header("Accept-Language", "ru-RU,ru;q=0.9")
            .header("Origin", "https://www.chmng.ru")
            .header("Referer", GuestReadingsConfig.formUrl.toString())
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        return client.newCall(request).await().use { response ->
            if (response.code in 300..399) {
                throw BackendCompatibilityException("Unexpected redirect in guest readings flow")
            }
            val body = response.body.string()
            if (ChallengeDetector.isDdosGuardPage(body)) {
                throw BackendCompatibilityException("Public readings service requested anti-bot challenge")
            }
            val element = body.trim().removePrefix("﻿").takeIf { it.isNotEmpty() }
                ?.let { runCatching { json.parseToJsonElement(it) }.getOrNull() }
            if (element == null && response.code >= 500) throw BackendHttpException(response.code)
            if (element == null && response.isSuccessful.not()) throw BackendHttpException(response.code)
            response.code to element
        }
    }

    /** GET redirects are followed only inside the CHMNG HTTPS allowlist. */
    private suspend fun safeGet(initial: Request, maxRedirects: Int = 3): Response {
        var request = initial
        repeat(maxRedirects + 1) {
            val response = client.newCall(request).await()
            if (response.code !in 300..399) return response
            val next = response.header("Location")?.let(response.request.url::resolve)
            response.close()
            if (next == null) throw BackendCompatibilityException("Guest readings redirect is invalid")
            request = request.newBuilder().url(GuestReadingsEndpointPolicy.requireAllowed(next)).build()
        }
        throw BackendCompatibilityException("Too many redirects in guest readings flow")
    }

    private fun normalizeAccount(value: String, branch: GuestBranch): String {
        val digits = value.filter(Char::isDigit)
        val length = branch.accountLength
        require(digits.isNotEmpty() && (length == null || digits.length == length)) { "Invalid account number" }
        return digits
    }

    private fun normalizeReading(value: String): String {
        val normalized = value.trim().replace(',', '.').trimEnd('.')
        require(normalized.matches(Regex("\\d{1,9}(?:\\.\\d{1,3})?"))) { "Invalid meter reading" }
        return normalized
    }
}
