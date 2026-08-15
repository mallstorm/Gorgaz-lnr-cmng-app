package app.gaslk.core.network

import kotlinx.serialization.json.JsonElement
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
 * Conservative classifier for `/lk/response.php` mutation replies.
 * A mutation is successful only when the backend returns an explicit success marker.
 * Absence of an error is deliberately not treated as success.
 */
object MutationResponseClassifier {
    fun classify(element: JsonElement): MutationResponseSummary {
        val obj = element as? JsonObject ?: return MutationResponseSummary(MutationAck.UNKNOWN)

        val error = obj.string("error") ?: obj.string("ERROR")
        if (!error.isNullOrBlank()) return MutationResponseSummary(MutationAck.REJECTED, error)

        val successPrimitive = obj["success"] as? JsonPrimitive
        successPrimitive?.booleanOrNull?.let { success ->
            return MutationResponseSummary(
                if (success) MutationAck.SUCCESS else MutationAck.REJECTED,
                obj.string("message"),
            )
        }

        val resultPrimitive = obj["result"] as? JsonPrimitive
        resultPrimitive?.booleanOrNull?.let { success ->
            return MutationResponseSummary(
                if (success) MutationAck.SUCCESS else MutationAck.REJECTED,
                obj.string("message"),
            )
        }

        val marker = obj.string("result")?.trim()
            ?: obj.string("status")?.trim()
        if (!marker.isNullOrBlank()) {
            when (marker.lowercase()) {
                "success", "ok", "done", "true", "1" -> return MutationResponseSummary(MutationAck.SUCCESS, obj.string("message"))
                "error", "fail", "failed", "false", "0" -> return MutationResponseSummary(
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
