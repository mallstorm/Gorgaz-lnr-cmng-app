package app.gaslk.core.network

import kotlinx.serialization.json.*
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class ResponsePhpClient(
    private val client: OkHttpClient,
    private val json: Json,
) {
    private val mediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun post(payload: JsonObject): JsonElement {
        val url = BackendConfig.baseUrl.resolve("/lk/response.php")
            ?: throw BackendCompatibilityException("Invalid backend path")
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/plain, */*")
            .header("Referer", BackendConfig.baseUrl.resolve("/lk/profile.php").toString())
            .header("X-Requested-With", "XMLHttpRequest")
            .post(payload.toString().toRequestBody(mediaType))
            .build()
        return executeJson(request)
    }

    /** Current cabinet uses backend_functions.php (form or JSON), with explicit JSON acknowledgements. */
    suspend fun postCurrentForm(
        path: String,
        fields: Map<String, String>,
        refererPath: String = "/lk/profile.php",
    ): JsonElement {
        val url = sameOriginUrl(path)
        val form = FormBody.Builder().apply { fields.forEach { (k, v) -> add(k, v) } }.build()
        return executeJson(
            Request.Builder().url(url)
                .header("Accept", "application/json")
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Referer", BackendConfig.baseUrl.resolve(refererPath).toString())
                .post(form)
                .build(),
        )
    }

    suspend fun postCurrentJson(
        path: String,
        payload: JsonObject,
        refererPath: String = "/lk/pokazania.php",
    ): JsonElement {
        val url = sameOriginUrl(path)
        return executeJson(
            Request.Builder().url(url)
                .header("Accept", "application/json")
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Referer", BackendConfig.baseUrl.resolve(refererPath).toString())
                .post(payload.toString().toRequestBody(mediaType))
                .build(),
        )
    }

    private fun sameOriginUrl(path: String) = BackendConfig.baseUrl.resolve(path)
        ?.takeIf { SessionPageClient.sameOrigin(BackendConfig.baseUrl, it) }
        ?: throw BackendCompatibilityException("Cross-origin or invalid backend operation")

    /**
     * Mutations are never retried here. The call is cancellable: leaving a screen aborts the
     * socket instead of keeping a hidden request alive until the 25-second call timeout.
     */
    private suspend fun executeJson(request: Request): JsonElement = client.newCall(request).await().use { response ->
        if (response.code in 300..399) {
            // Bitrix answers an expired cookie with a redirect to the login landing page.
            throw SessionExpiredException()
        }
        val body = response.body.string()
        if (ChallengeDetector.isDdosGuardPage(body)) {
            throw BackendCompatibilityException("Backend verification required")
        }
        if (BackendPageClassifier.classify(body) == BackendPageKind.LOGIN) throw SessionExpiredException()
        if (!response.isSuccessful) throw BackendHttpException(response.code)
        if (body.isBlank()) throw BackendCompatibilityException("Backend returned an empty payload")
        runCatching { json.parseToJsonElement(body.trim().removePrefix("﻿")) }.getOrElse {
            throw BackendCompatibilityException("Backend returned non-JSON response")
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
                "Mutation acknowledgement is missing",
            )
        }
    }

    fun successMessage(element: JsonElement, fallback: String): String {
        val obj = element as? JsonObject ?: return fallback
        return obj.string("message")
            ?: obj.string("result")?.takeUnless { it.equals("success", true) || it.equals("ok", true) || it == "1" || it.equals("true", true) }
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
            is JsonNull -> null
            is JsonPrimitive -> value.contentOrNull?.takeIf { it.isNotBlank() }
            else -> null
        }
    }
}
