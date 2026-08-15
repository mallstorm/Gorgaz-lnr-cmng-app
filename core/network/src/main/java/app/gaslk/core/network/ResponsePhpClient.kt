package app.gaslk.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class ResponsePhpClient(
    private val client: OkHttpClient,
    private val json: Json,
) {
    private val mediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun post(payload: JsonObject): JsonElement = withContext(Dispatchers.IO) {
        val url = BackendConfig.baseUrl.resolve("/lk/response.php")!!
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/plain, */*")
            .header("Referer", BackendConfig.baseUrl.resolve("/lk/profile.php").toString())
            .header("X-Requested-With", "XMLHttpRequest")
            .post(payload.toString().toRequestBody(mediaType))
            .build()

        client.newCall(request).execute().use { response ->
            if (response.code in 300..399) {
                val location = response.header("Location").orEmpty().lowercase()
                if ("/lk" in location || "login" in location) throw SessionExpiredException()
            }
            val body = response.body.string()
            if (ChallengeDetector.isDdosGuardPage(body)) {
                throw BackendCompatibilityException("DDoS-Guard challenge requires compatibility update")
            }
            if (!response.isSuccessful) throw BackendHttpException(response.code)
            if (body.contains("USER_PASSWORD", true) && body.contains("AUTH_FORM", true)) {
                throw SessionExpiredException()
            }
            if (body.isBlank()) {
                throw BackendCompatibilityException("response.php returned an empty payload")
            }
            runCatching { json.parseToJsonElement(body) }.getOrElse {
                throw BackendCompatibilityException("response.php returned non-JSON payload")
            }
        }
    }

    /**
     * Mutating operations must receive a positive acknowledgement from the backend.
     * HTTP 2xx or the absence of an `error` field is not enough.
     */
    fun requireExplicitSuccess(element: JsonElement): MutationResponseSummary {
        val summary = MutationResponseClassifier.classify(element)
        when (summary.ack) {
            MutationAck.SUCCESS -> return summary
            MutationAck.REJECTED -> throw BackendOperationException(
                summary.message?.takeIf { it.isNotBlank() } ?: "Операция отклонена сервером",
            )
            MutationAck.UNKNOWN -> throw BackendCompatibilityException(
                "response.php mutation acknowledgement is missing",
            )
        }
    }

    fun successMessage(element: JsonElement, fallback: String): String {
        val obj = element as? JsonObject ?: return fallback
        return obj.string("message")
            ?: obj.string("result")?.takeUnless { it.equals("success", true) }
            ?: fallback
    }

    /** Kept for payment-link replies where the link itself is the positive acknowledgement. */
    fun throwIfError(element: JsonElement) {
        val summary = MutationResponseClassifier.classify(element)
        if (summary.ack == MutationAck.REJECTED) {
            throw BackendOperationException(summary.message ?: "Операция отклонена сервером")
        }
    }

    private fun JsonObject.string(name: String): String? = this[name]?.let { value ->
        when (value) {
            is JsonPrimitive -> value.contentOrNull
            else -> value.toString()
        }
    }
}
