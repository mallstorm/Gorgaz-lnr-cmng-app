package app.gaslk.core.network

import app.gaslk.core.model.Receipt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import android.util.Base64
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

class ReceiptGateway(
    private val client: OkHttpClient,
    private val responseClient: ResponsePhpClient,
) {
    suspend fun download(receipt: Receipt, target: File): File = withContext(Dispatchers.IO) {
        if (receipt.url.startsWith("gaslk-receipt://month/")) {
            val date = receipt.url.substringAfter("gaslk-receipt://month/").substringBefore("?")
            if (!date.matches(Regex("20\\d{2}-(0[1-9]|1[0-2])"))) {
                throw BackendCompatibilityException("Invalid receipt period")
            }
            val account = receipt.url.substringAfter("?account=", "")
            if (!account.matches(Regex("""\d{12}"""))) {
                throw BackendCompatibilityException("Receipt account is missing")
            }
            // Resolve the identifier from a fresh page belonging to the selected account.
            // This prevents another screen's background refresh from changing the PDF owner.
            val pageUrl = BackendConfig.baseUrl.resolve("/lk/kvitanci.php")!!.newBuilder()
                .addQueryParameter("account", account).build()
            val uuid = SessionPageClient(client).get(
                Request.Builder().url(pageUrl).get().build(),
            ).use { response ->
                if (!response.isSuccessful) throw BackendHttpException(response.code)
                val html = response.body.string()
                if (ChallengeDetector.isDdosGuardPage(html)) {
                    throw BackendCompatibilityException("Receipt page requires verification")
                }
                if (BackendPageClassifier.classify(html) == BackendPageKind.LOGIN) {
                    throw SessionExpiredException()
                }
                CurrentReceiptPageParser.accountUuid(html, account)
            }
            val result = responseClient.postCurrentForm("/lk/backend_functions.php", mapOf(
                "action" to "get_receipt", "uuid" to uuid, "date" to date,
            ), refererPath = "/lk/kvitanci.php").jsonObject
            if (result["error"] != null) throw BackendOperationException("Сервис не предоставил квитанцию")
            val encoded = result["receipt"]?.jsonPrimitive?.content
                ?: throw BackendCompatibilityException("Receipt field missing")
            // Base64 JSON is held as a String and then decoded into a ByteArray. Keep one
            // cabinet response from exhausting a mid-range Android device.
            if (encoded.length > MAX_RECEIPT_BASE64_CHARS) throw BackendCompatibilityException("Receipt exceeds safe size")
            val decoded = try { Base64.decode(encoded, Base64.DEFAULT) } catch (e: IllegalArgumentException) {
                throw BackendCompatibilityException("Invalid receipt encoding")
            }
            if (decoded.size < 4 || decoded.copyOfRange(0, 4).decodeToString() != "%PDF") {
                throw BackendCompatibilityException("Receipt is not a PDF")
            }
            target.parentFile?.mkdirs()
            target.writeBytes(decoded)
            return@withContext target
        }
        val url = receipt.url.toHttpUrlOrNull() ?: throw BackendCompatibilityException("Invalid receipt URL")
        if (!url.host.equals(BackendConfig.baseUrl.host, ignoreCase = true)) {
            throw BackendCompatibilityException("Receipt URL points to an unexpected host")
        }
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/pdf,*/*")
            .header("Referer", BackendConfig.baseUrl.resolve("/lk/profile.php?open=kvitanciya").toString())
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (response.code in 300..399) {
                val location = response.header("Location").orEmpty().lowercase()
                if ("/lk" in location || "login" in location) throw SessionExpiredException()
            }
            if (!response.isSuccessful) throw BackendHttpException(response.code)
            val contentType = response.header("Content-Type").orEmpty()
            val bytes = response.body.bytes()
            val looksPdf = contentType.contains("pdf", true) || (bytes.size >= 4 && bytes.copyOfRange(0, 4).decodeToString() == "%PDF")
            if (!looksPdf) {
                val body = bytes.decodeToString()
                if (body.contains("USER_PASSWORD", true) && body.contains("AUTH_FORM", true)) throw SessionExpiredException()
                throw BackendCompatibilityException("Receipt response is not a PDF")
            }
            target.parentFile?.mkdirs()
            target.writeBytes(bytes)
            target
        }
    }

    private companion object {
        const val MAX_RECEIPT_BASE64_CHARS = 24_000_000
    }
}
