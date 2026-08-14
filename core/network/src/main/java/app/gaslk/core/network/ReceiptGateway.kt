package app.gaslk.core.network

import app.gaslk.core.model.Receipt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

class ReceiptGateway(
    private val client: OkHttpClient,
) {
    suspend fun download(receipt: Receipt, target: File): File = withContext(Dispatchers.IO) {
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
}
