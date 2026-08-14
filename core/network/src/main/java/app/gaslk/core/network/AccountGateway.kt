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
        val userId = context.userId ?: throw MissingOperationContextException("User id is unavailable")
        val token = context.payToken ?: throw MissingOperationContextException("Account token is unavailable")
        val response = responseClient.post(buildJsonObject {
            put("numLK", JsonPrimitive(accountNumber))
            put("userId", JsonPrimitive(userId))
            put("payToken", JsonPrimitive(token))
            put("updateChiefLK", JsonPrimitive("1"))
        })
        responseClient.throwIfError(response)
        return AccountOperationResult(true, responseClient.successMessage(response, "Основной лицевой счёт изменён"))
    }

    /** Captured form contract. Requires a device smoke-test against the live backend before release. */
    suspend fun attach(request: AccountAttachRequest): AccountOperationResult = withContext(Dispatchers.IO) {
        val context = operationContextStore.accounts()
        val userId = context?.userId ?: throw MissingOperationContextException("User id is unavailable")
        val primary = context.primaryAccountNumber ?: throw MissingOperationContextException("Primary account is unavailable")
        val body = FormBody.Builder()
            .add("iduser", userId)
            .add("osnovNum", primary)
            .add("numLK", request.accountNumber)
            .add("address", request.address)
            .add("numPU", request.verificationValue)
            .build()
        postAccountForm(body, "Лицевой счёт добавлен")
    }

    /** Captured form contract. Requires a device smoke-test against the live backend before release. */
    suspend fun delete(accountNumber: String): AccountOperationResult = withContext(Dispatchers.IO) {
        val context = operationContextStore.accounts()
            ?: throw MissingOperationContextException("Account operation context is unavailable")
        val deleteTarget = context.deleteTargets[accountNumber]
            ?: throw MissingOperationContextException("Delete target for the selected account is unavailable")
        val body = FormBody.Builder()
            .add("idLKforDelete", deleteTarget)
            .add("deleteAccount", "1")
            .build()
        postAccountForm(body, "Лицевой счёт удалён")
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
            val lower = html.lowercase()
            val error = when {
                "ошиб" in lower -> Regex("(?i)(?:ошибка|ошибки)[:\\s]+([^<]{3,160})").find(html)?.groupValues?.getOrNull(1)
                "не найден" in lower -> "Лицевой счёт не найден или данные подтверждения не совпали"
                else -> null
            }
            if (!error.isNullOrBlank()) throw BackendOperationException(error)
            return AccountOperationResult(true, successMessage)
        }
    }
}
