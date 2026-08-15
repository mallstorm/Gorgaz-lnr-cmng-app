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
        responseClient.requireExplicitSuccess(response)
        return ReadingSubmitResult(
            accepted = true,
            message = responseClient.successMessage(response, "Показания приняты сервером"),
        )
    }

    private fun formatNumber(value: Double): String = BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
}
