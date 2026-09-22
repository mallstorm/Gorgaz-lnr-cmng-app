package app.gaslk.core.network

import app.gaslk.core.model.AccountOperationResult
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

class ElectronicReceiptGateway(
    private val responseClient: ResponsePhpClient,
    private val operationContextStore: OperationContextStore,
) {
    suspend fun setEnabled(enabled: Boolean, accountNumber: String? = null): AccountOperationResult {
        val context = operationContextStore.electronicReceipt(accountNumber)
            ?: throw MissingOperationContextException("Electronic receipt operation context is unavailable")
        val response = responseClient.postCurrentForm("/lk/backend_functions.php", mapOf(
            "action" to "update_profile",
            "notify_enable" to if (enabled) "1" else "0",
            "notify_email" to if (enabled) context.email else "",
        ), refererPath = "/lk/kvitanci.php")
        responseClient.requireExplicitSuccess(response)
        val notification = responseClient.postCurrentForm("/lk/backend_functions.php", mapOf(
            "action" to "update_notifications",
            "account" to context.accountNumber,
            "abonent_uuid" to context.abonentUuid,
            "email" to context.email,
            "enable" to if (enabled) "1" else "0",
        ), refererPath = "/lk/kvitanci.php")
        responseClient.requireExplicitSuccess(notification)
        return AccountOperationResult(
            success = true,
            message = responseClient.successMessage(
                response,
                if (enabled) "Электронные квитанции включены" else "Электронные квитанции отключены",
            ),
        )
    }
}
