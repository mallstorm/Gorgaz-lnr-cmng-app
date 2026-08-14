package app.gaslk.core.network

import app.gaslk.core.model.ReadingSubmitResult
import app.gaslk.core.model.ReadingSubmission
import kotlinx.serialization.json.*
import java.math.BigDecimal

class ReadingGateway(
    private val responseClient: ResponsePhpClient,
    private val operationContextStore: OperationContextStore,
) {
    suspend fun submit(request: ReadingSubmission): ReadingSubmitResult {
        val context = operationContextStore.meter(request.meterOperationKey)
            ?: throw MissingOperationContextException("Meter operation context is unavailable")
        val payload = buildJsonObject {
            put("meter-new", JsonPrimitive(formatNumber(request.newValue)))
            put("equipmUuid", JsonPrimitive(context.equipmentUuid))
            put("abonentUuid", JsonPrimitive(context.abonentUuid))
            put("sendEquipments", JsonPrimitive("1"))
            put("payToken", JsonPrimitive(context.payToken))
        }
        val response = responseClient.post(payload)
        responseClient.throwIfError(response)
        val obj = response as? JsonObject ?: throw BackendCompatibilityException("Reading response is not an object")
        val result = obj["result"]?.jsonPrimitive?.contentOrNull
        val accepted = result.equals("success", ignoreCase = true) || obj["success"]?.jsonPrimitive?.booleanOrNull == true
        return ReadingSubmitResult(
            accepted = accepted,
            message = responseClient.successMessage(response, if (accepted) "Показания переданы" else "Сервер не подтвердил передачу показаний"),
        )
    }

    private fun formatNumber(value: Double): String = BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
}
