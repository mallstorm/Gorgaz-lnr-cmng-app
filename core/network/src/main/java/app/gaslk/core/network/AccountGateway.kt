package app.gaslk.core.network

import app.gaslk.core.model.AccountAttachRequest
import app.gaslk.core.model.AccountOperationResult
import app.gaslk.core.model.AccountVerificationType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

class AccountGateway(
    private val client: OkHttpClient,
    private val responseClient: ResponsePhpClient,
    private val operationContextStore: OperationContextStore,
) {
    suspend fun makePrimary(accountNumber: String): AccountOperationResult {
        val accountId = operationContextStore.accountTarget(accountNumber)
            ?: throw MissingOperationContextException("Account id is unavailable")
        val response = responseClient.postCurrentForm("/lk/backend_functions.php",
            mapOf("action" to "set_primary_account", "account_id" to accountId))
        responseClient.requireExplicitSuccess(response)
        return AccountOperationResult(true, responseClient.successMessage(response, "Основной лицевой счёт изменён"))
    }

    /** Captured form contract. Final success is verified by reloading the account list. */
    suspend fun attach(request: AccountAttachRequest): AccountOperationResult = withContext(Dispatchers.IO) {
        // The site distinguishes checking by a previous payment amount and by the meter serial
        // number. Meter serials are often purely numeric, so the type is chosen explicitly by the
        // user instead of being guessed from the value.
        val verification = request.verificationValue.trim().let { value ->
            if (request.verificationType == AccountVerificationType.AMOUNT) value.replace(',', '.') else value
        }
        val response = responseClient.postCurrentForm("/lk/backend_functions.php", mapOf(
            "action" to "add_account",
            "account_number" to request.accountNumber,
            "account_name" to request.address,
            "validation_type" to request.verificationType.backendValue,
            "validation_value" to verification,
            "is_primary" to "0",
        ))
        responseClient.requireExplicitSuccess(response)
        AccountOperationResult(true, responseClient.successMessage(response, "Лицевой счёт добавлен"))
    }

    /** Captured form contract. Final success is verified by reloading the account list. */
    suspend fun delete(accountNumber: String): AccountOperationResult = withContext(Dispatchers.IO) {
        val accountId = operationContextStore.accountTarget(accountNumber)
            ?: throw MissingOperationContextException("Account id is unavailable")
        val response = responseClient.postCurrentForm("/lk/backend_functions.php",
            mapOf("action" to "delete_account", "account_id" to accountId))
        responseClient.requireExplicitSuccess(response)
        AccountOperationResult(true, responseClient.successMessage(response, "Лицевой счёт удалён"))
    }
}
