package app.gaslk.core.network

import app.gaslk.core.model.PaymentLink
import app.gaslk.core.model.PaymentRequest
import kotlinx.serialization.json.*
import java.math.BigDecimal
import java.math.RoundingMode

class PaymentGateway(
    private val responseClient: ResponsePhpClient,
    private val operationContextStore: OperationContextStore,
) {
    suspend fun createPayment(request: PaymentRequest): PaymentLink {
        require(request.amountRubles > 0.0) { "Payment amount must be positive" }
        val context = operationContextStore.payment()
            ?: throw MissingOperationContextException("Payment operation context is unavailable")
        val payload = buildJsonObject {
            put("setPay", JsonPrimitive("1"))
            put("UserID", JsonPrimitive(context.userId))
            put("payToken", JsonPrimitive(context.payToken))
            put("UUID", JsonPrimitive(context.accountUuid))
            put("NUMLK", JsonPrimitive(context.accountNumber))
            put("amount", JsonPrimitive(BigDecimal.valueOf(request.amountRubles).setScale(2, RoundingMode.HALF_UP).toPlainString()))
            put("typePay", JsonPrimitive(request.method.backendValue))
        }
        val response = responseClient.post(payload)
        responseClient.throwIfError(response)
        val obj = response as? JsonObject ?: throw BackendCompatibilityException("Payment response is not an object")
        val link = obj["link"]?.jsonPrimitive?.contentOrNull
            ?: throw BackendOperationException("Сервис не вернул ссылку для оплаты")
        if (!(link.startsWith("https://", true) || link.startsWith("sbp:", true))) {
            throw BackendCompatibilityException("Unsupported payment URL scheme")
        }
        return PaymentLink(link, request.method)
    }
}
