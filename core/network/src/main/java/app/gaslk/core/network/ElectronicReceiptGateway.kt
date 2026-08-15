package app.gaslk.core.network

import app.gaslk.core.model.AccountOperationResult
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

class ElectronicReceiptGateway(
    private val responseClient: ResponsePhpClient,
    private val operationContextStore: OperationContextStore,
) {
    suspend fun setEnabled(enabled: Boolean): AccountOperationResult {
        val context = operationContextStore.electronicReceipt()
            ?: throw MissingOperationContextException("Electronic receipt operation context is unavailable")
        val response = responseClient.post(buildJsonObject {
            put("setEmailNotify", JsonPrimitive("1"))
            put("isNotify", JsonPrimitive(if (enabled) "1" else "0"))
            put("userID", JsonPrimitive(context.userId))
            put("payToken", JsonPrimitive(context.payToken))
            put("abonent_uuid", JsonPrimitive(context.abonentUuid))
            put("numLK", JsonPrimitive(context.accountNumber))
            put("email", JsonPrimitive(context.email))
        })
        responseClient.requireExplicitSuccess(response)
        return AccountOperationResult(
            success = true,
            message = responseClient.successMessage(
                response,
                if (enabled) "Электронные квитанции включены" else "Электронные квитанции отключены",
            ),
        )
    }
}
