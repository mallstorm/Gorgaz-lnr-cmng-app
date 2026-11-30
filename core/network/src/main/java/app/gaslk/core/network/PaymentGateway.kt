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
        val summary = MutationResponseClassifier.classify(response)
        if (summary.ack == MutationAck.REJECTED) {
            // Show what the cabinet actually said: a generic "rejected" hides fixable causes
            // (amount limits, missing phone, changed parameters).
            throw BackendOperationException(rejectionText(summary.message, response))
        }
        responseClient.requireExplicitSuccess(response)
        val obj = response as? JsonObject ?: throw BackendCompatibilityException("Payment response is not an object")
        val link = obj["link"]?.jsonPrimitive?.contentOrNull
            ?: throw BackendOperationException("Сервис не вернул ссылку для оплаты")
        if (!PaymentLinkPolicy.isAllowed(link)) {
            throw BackendCompatibilityException("Payment URL failed security policy")
        }
        return PaymentLink(link.trim(), request.method)
    }

    internal companion object {
        private const val GENERIC = "Операция отклонена сервером"

        fun rejectionText(message: String?, response: JsonElement): String {
            val text = message?.trim()?.takeIf { it.isNotEmpty() && it != GENERIC }
            if (text != null) return text.take(300)
            val compact = (response as? JsonObject)
                ?.filterKeys { it != "link" && !it.contains("token", ignoreCase = true) }
                ?.let { JsonObject(it).toString() }
                ?: response.toString()
            return "Ответ сервера: " + compact.take(300)
        }
    }
}
