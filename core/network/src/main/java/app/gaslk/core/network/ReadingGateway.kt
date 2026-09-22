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
        val context = operationContextStore.meter(request.meterOperationKey, request.accountNumber)
            ?: throw MissingOperationContextException("Meter operation context is unavailable")
        val payload = buildJsonObject {
            put("action", JsonPrimitive("submit_meter_reading"))
            put("abonent_uuid", JsonPrimitive(context.abonentUuid))
            put("equipment_uuid", JsonPrimitive(context.equipmentUuid))
            put("meter_value", JsonPrimitive(formatNumber(request.newValue)))
        }
        val response = responseClient.postCurrentJson("/lk/backend_functions.php", payload)
        responseClient.requireExplicitSuccess(response)
        return ReadingSubmitResult(
            accepted = true,
            message = responseClient.successMessage(response, "Показания приняты сервером"),
        )
    }

    private fun formatNumber(value: Double): String = BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
}
