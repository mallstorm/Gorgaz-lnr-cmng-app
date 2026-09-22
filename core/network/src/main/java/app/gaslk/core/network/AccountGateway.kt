package app.gaslk.core.network

import app.gaslk.core.model.AccountAttachRequest
import app.gaslk.core.model.AccountOperationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

class AccountGateway(
    private val client: OkHttpClient,
    private val responseClient: ResponsePhpClient,
    private val operationContextStore: OperationContextStore,
) {
    suspend fun makePrimary(accountNumber: String): AccountOperationResult {
        val context = operationContextStore.accounts()
            ?: throw MissingOperationContextException("Account operation context is unavailable")
        val accountId = context.deleteTargets[accountNumber]
            ?: throw MissingOperationContextException("Account id is unavailable")
        val response = responseClient.postCurrentForm("/lk/backend_functions.php",
            mapOf("action" to "set_primary_account", "account_id" to accountId))
        responseClient.requireExplicitSuccess(response)
        return AccountOperationResult(true, responseClient.successMessage(response, "Основной лицевой счёт изменён"))
    }

    /** Captured form contract. Final success is verified by reloading the account list. */
    suspend fun attach(request: AccountAttachRequest): AccountOperationResult = withContext(Dispatchers.IO) {
        // The new site distinguishes checking by payment amount and meter serial number.
        // The current UI supplies one field. Treat a numeric decimal as amount, otherwise meter.
        val verification = request.verificationValue.trim()
        val amount = verification.matches(Regex("\\d+(?:[.,]\\d{1,2})?"))
        val response = responseClient.postCurrentForm("/lk/backend_functions.php", mapOf(
            "action" to "add_account",
            "account_number" to request.accountNumber,
            "account_name" to request.address,
            "validation_type" to if (amount) "amount" else "meter",
            "validation_value" to verification,
            "is_primary" to "0",
        ))
        responseClient.requireExplicitSuccess(response)
        AccountOperationResult(true, responseClient.successMessage(response, "Лицевой счёт добавлен"))
    }

    /** Captured form contract. Final success is verified by reloading the account list. */
    suspend fun delete(accountNumber: String): AccountOperationResult = withContext(Dispatchers.IO) {
        val context = operationContextStore.accounts()
            ?: throw MissingOperationContextException("Account operation context is unavailable")
        val accountId = context.deleteTargets[accountNumber]
            ?: throw MissingOperationContextException("Account id is unavailable")
        val response = responseClient.postCurrentForm("/lk/backend_functions.php",
            mapOf("action" to "delete_account", "account_id" to accountId))
        responseClient.requireExplicitSuccess(response)
        AccountOperationResult(true, responseClient.successMessage(response, "Лицевой счёт удалён"))
    }

    private fun postAccountForm(body: FormBody, successMessage: String): AccountOperationResult {
        val url = BackendConfig.baseUrl.resolve("/lk/profile.php?open=addaccount")!!
        val request = Request.Builder().url(url)
            .header("Referer", url.toString())
            .post(body)
            .build()
        client.newCall(request).execute().use { response ->
            if (response.code in 300..399) {
                val location = response.header("Location").orEmpty().lowercase()
                if ("login" in location || location.endsWith("/lk/")) throw SessionExpiredException()
            }
            val html = response.body.string()
            if (ChallengeDetector.isDdosGuardPage(html)) throw BackendCompatibilityException("DDoS-Guard challenge requires compatibility update")
            if (!response.isSuccessful && response.code !in 300..399) throw BackendHttpException(response.code)
            if (html.contains("USER_PASSWORD", true) && html.contains("AUTH_FORM", true)) throw SessionExpiredException()

            val summary = AccountFormResponseClassifier.classify(html)
            return when (summary.ack) {
                AccountFormAck.REJECTED -> throw BackendOperationException(summary.message ?: "Операция отклонена сервером")
                AccountFormAck.SUCCESS -> AccountOperationResult(true, summary.message ?: successMessage)
                AccountFormAck.UNKNOWN -> AccountOperationResult(false, "Запрос отправлен; проверяем состояние лицевых счетов")
            }
        }
    }
}
