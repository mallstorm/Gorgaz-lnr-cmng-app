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
        val context = operationContextStore.payment(request.accountNumber)
            ?: throw MissingOperationContextException("Payment operation context is unavailable")
        val response = responseClient.postCurrentForm("/lk/profile.php", mapOf(
            "action" to "create_payment",
            "payment_type" to request.method.backendValue,
            "amount" to BigDecimal.valueOf(request.amountRubles).setScale(2, RoundingMode.HALF_UP).toPlainString(),
            "uuid" to context.accountUuid,
            "num_lk" to context.accountNumber,
            "sber_phone" to "",
        ))
        responseClient.requireExplicitSuccess(response)
        val obj = response as? JsonObject ?: throw BackendCompatibilityException("Payment response is not an object")
        val link = obj["link"]?.jsonPrimitive?.contentOrNull
            ?: throw BackendOperationException("Сервис не вернул ссылку для оплаты")
        if (!PaymentLinkPolicy.isAllowed(link)) {
            throw BackendCompatibilityException("Payment URL failed security policy")
        }
        return PaymentLink(link.trim(), request.method)
    }
}
