package app.gaslk.core.network.parsers

import app.gaslk.core.network.BackendCompatibilityException
import app.gaslk.core.network.BackendOperationException
import app.gaslk.core.network.GuestMeter
import app.gaslk.core.network.GuestReadingSubmissionResult
import app.gaslk.core.network.GuestReadingVerification
import app.gaslk.core.network.MutationAck
import app.gaslk.core.network.MutationResponseClassifier
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

class GuestReadingsResponseParser {
    fun parseMeters(element: JsonElement): List<GuestMeter> {
        rejectExplicitError(element)
        val array = when (element) {
            is JsonArray -> element
            is JsonObject -> element["meters"] as? JsonArray
            else -> null
        } ?: throw BackendCompatibilityException("Guest meter list is missing")

        val meters = array.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val uuid = obj.string("uuid", "equipmUuid", "equipm_uuid") ?: return@mapNotNull null
            val name = obj.string("name", "model", "title").orEmpty()
            val serial = obj.string("serial", "number", "numPU", "factoryNumber").orEmpty()
            GuestMeter(uuid = uuid, name = name, serial = serial)
        }.distinctBy { it.uuid }

        if (meters.isEmpty()) {
            throw BackendOperationException("Для указанного лицевого счёта приборы учёта не найдены")
        }
        return meters
    }

    fun parseVerification(
        element: JsonElement,
        branchLabel: String,
        managementLabel: String,
        accountNumber: String,
        newValue: String,
        dateFallback: String,
        base: String,
    ): GuestReadingVerification {
        rejectExplicitError(element)
        val obj = element as? JsonObject
            ?: throw BackendCompatibilityException("Guest verification response is not an object")

        val abonentUuid = obj.string("abonentUuid", "abonent_uuid")
            ?: throw BackendCompatibilityException("Guest verification abonentUuid is missing")
        val equipmUuid = obj.string("equipmUuid", "equipm_uuid")
            ?: throw BackendCompatibilityException("Guest verification equipmUuid is missing")
        val beforeValue = obj.string("beforeValue", "before", "meter-before", "meterBefore")
            ?: throw BackendCompatibilityException("Guest verification previous reading is missing")
        val pay = obj.string("pay", "payToken")
            ?: throw BackendCompatibilityException("Guest verification pay value is missing")
        val date = obj.string("date", "readingDate", "dateValue") ?: dateFallback

        return GuestReadingVerification(
            branchLabel = branchLabel,
            managementLabel = managementLabel,
            accountNumber = accountNumber,
            beforeValue = beforeValue,
            newValue = newValue,
            date = date,
            abonentUuid = abonentUuid,
            equipmUuid = equipmUuid,
            pay = pay,
            base = base,
        )
    }

    fun parseSubmission(element: JsonElement): GuestReadingSubmissionResult {
        val summary = MutationResponseClassifier.classify(element)
        return when (summary.ack) {
            MutationAck.SUCCESS -> GuestReadingSubmissionResult(
                message = "Ваши показания приняты!",
            )
            MutationAck.REJECTED -> throw BackendOperationException(
                summary.message?.takeIf { it.isNotBlank() } ?: "Сервис не принял показания",
            )
            MutationAck.UNKNOWN -> throw BackendCompatibilityException(
                "Guest readings final acknowledgement is missing",
            )
        }
    }

    private fun rejectExplicitError(element: JsonElement) {
        val summary = MutationResponseClassifier.classify(element)
        if (summary.ack == MutationAck.REJECTED) {
            throw BackendOperationException(
                summary.message?.takeIf { it.isNotBlank() } ?: "Сервис отклонил запрос",
            )
        }
    }

    private fun JsonObject.string(vararg names: String): String? = names.firstNotNullOfOrNull { name ->
        (this[name] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
    }
}
