package app.gaslk.core.network

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

enum class MutationAck { SUCCESS, REJECTED, UNKNOWN }

data class MutationResponseSummary(
    val ack: MutationAck,
    val message: String? = null,
)

/**
 * Conservative classifier for `/lk/response.php` and `/lk/backend_functions.php` replies.
 *
 * A mutation is successful only when the backend returns an explicit success marker; absence of
 * an error is deliberately not treated as success. PHP backends commonly serialise "no error" as
 * `"error": false`, `0`, `""`, `null` or an empty array, so an `error` field rejects the operation
 * only when it carries a real, truthy value.
 */
object MutationResponseClassifier {
    private val successMarkers = setOf("success", "ok", "done", "true", "1", "y", "yes")
    private val failureMarkers = setOf("error", "fail", "failed", "false", "0", "n", "no")

    fun classify(element: JsonElement): MutationResponseSummary {
        val obj = element as? JsonObject ?: return MutationResponseSummary(MutationAck.UNKNOWN)

        errorText(obj["error"] ?: obj["ERROR"] ?: obj["errors"])?.let { error ->
            return MutationResponseSummary(MutationAck.REJECTED, obj.string("message") ?: error)
        }

        marker(obj["success"])?.let { success ->
            return summary(success, obj)
        }
        marker(obj["result"])?.let { success ->
            return summary(success, obj)
        }
        marker(obj["status"])?.let { success ->
            return summary(success, obj)
        }

        return MutationResponseSummary(MutationAck.UNKNOWN, obj.string("message"))
    }

    /** True when an `error`-like field signals a real failure rather than PHP's "no error" value. */
    fun hasError(element: JsonElement?): Boolean = errorText(element) != null

    private fun summary(success: Boolean, obj: JsonObject): MutationResponseSummary =
        if (success) {
            MutationResponseSummary(MutationAck.SUCCESS, obj.string("message"))
        } else {
            MutationResponseSummary(
                MutationAck.REJECTED,
                obj.string("message") ?: "Операция отклонена сервером",
            )
        }

    private fun marker(value: JsonElement?): Boolean? {
        val primitive = value as? JsonPrimitive ?: return null
        if (primitive is JsonNull) return null
        primitive.booleanOrNull?.let { return it }
        val text = primitive.contentOrNull?.trim()?.lowercase() ?: return null
        return when (text) {
            in successMarkers -> true
            in failureMarkers -> false
            else -> null
        }
    }

    private fun errorText(value: JsonElement?): String? = when (value) {
        null, JsonNull -> null
        is JsonArray -> value.takeIf { it.isNotEmpty() }?.let { array ->
            array.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
                .joinToString("; ")
                .ifBlank { "Операция отклонена сервером" }
        }
        is JsonObject -> value.takeIf { it.isNotEmpty() }?.let { "Операция отклонена сервером" }
        is JsonPrimitive -> {
            val bool = value.booleanOrNull
            when {
                bool == true -> "Операция отклонена сервером"
                bool == false -> null
                else -> value.contentOrNull?.trim()?.takeUnless { text ->
                    text.isEmpty() || text == "0" || text.equals("false", true) || text.equals("null", true)
                }
            }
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
