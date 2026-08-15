package app.gaslk.core.network

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

enum class MutationAck { SUCCESS, REJECTED, UNKNOWN }

data class MutationResponseSummary(
    val ack: MutationAck,
    val message: String? = null,
)

/**
 * Conservative classifier for `/lk/response.php` mutation replies.
 * A mutation is successful only when the backend returns an explicit success marker.
 * Absence of an error is deliberately not treated as success.
 */
object MutationResponseClassifier {
    fun classify(element: JsonElement): MutationResponseSummary {
        val obj = element as? JsonObject ?: return MutationResponseSummary(MutationAck.UNKNOWN)

        val error = obj.string("error") ?: obj.string("ERROR")
        if (!error.isNullOrBlank()) return MutationResponseSummary(MutationAck.REJECTED, error)

        val success = obj["success"]?.jsonPrimitive?.booleanOrNull
        if (success == false) {
            return MutationResponseSummary(
                MutationAck.REJECTED,
                obj.string("message") ?: "Операция отклонена сервером",
            )
        }
        if (success == true) {
            return MutationResponseSummary(MutationAck.SUCCESS, obj.string("message"))
        }

        val result = obj.string("result")?.trim()
        if (!result.isNullOrBlank()) {
            when (result.lowercase()) {
                "success", "ok", "done" -> return MutationResponseSummary(MutationAck.SUCCESS, obj.string("message"))
                "error", "fail", "failed", "false" -> return MutationResponseSummary(
                    MutationAck.REJECTED,
                    obj.string("message") ?: "Операция отклонена сервером",
                )
            }
        }

        return MutationResponseSummary(MutationAck.UNKNOWN, obj.string("message"))
    }

    private fun JsonObject.string(name: String): String? = this[name]?.let { value ->
        when (value) {
            is JsonPrimitive -> value.contentOrNull
            else -> value.toString()
        }
    }
}
