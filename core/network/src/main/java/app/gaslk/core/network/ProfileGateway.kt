package app.gaslk.core.network

import app.gaslk.core.model.DashboardSnapshot
import app.gaslk.core.network.parsers.ProfilePageParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class ProfileGateway(
    private val client: OkHttpClient,
    private val parser: ProfilePageParser,
    private val sessionContext: SessionContext,
    private val operationContextStore: OperationContextStore,
    private val retry: IdempotentRetry = IdempotentRetry(),
    private val financialContractResolver: FinancialContractResolver = FinancialContractResolver(),
    private val serviceCenterContractResolver: ServiceCenterContractResolver = ServiceCenterContractResolver(),
    private val accountListResolver: AccountListResolver = AccountListResolver(),
) {
    suspend fun loadDashboard(accountSelector: String? = null, section: ProfileSection? = null): DashboardSnapshot =
        retry.run { loadOnce(accountSelector, section) }

    private suspend fun loadOnce(accountSelector: String?, section: ProfileSection?): DashboardSnapshot = withContext(Dispatchers.IO) {
        val builder = BackendConfig.baseUrl.newBuilder().addPathSegment("lk").addPathSegment("profile.php")
        if (!accountSelector.isNullOrBlank()) builder.addQueryParameter("account", accountSelector)
        if (section != null) builder.addQueryParameter("open", section.backendValue)
        val response = client.newCall(Request.Builder().url(builder.build()).get().build()).execute()
        response.use {
            if (it.code in 300..399) {
                val location = it.header("Location").orEmpty().lowercase()
                if ("/lk" in location || "login" in location) throw SessionExpiredException()
            }
            val html = it.body.string()
            when (BackendPageClassifier.classify(html)) {
                BackendPageKind.LOGIN -> throw SessionExpiredException()
                BackendPageKind.DDOS_GUARD -> throw BackendCompatibilityException(
                    "DDoS-Guard challenge requires compatibility update",
                )
                BackendPageKind.CONTENT -> Unit
            }
            if (!it.isSuccessful) throw BackendHttpException(it.code)
            val parsed = parser.parse(html, it.request.url)
            sessionContext.updateSessid(parsed.sessid)
            operationContextStore.replace(parsed.operationContext)

            val accountsComplete = accountListResolver.resolve(
                dashboard = parsed.dashboard,
                primaryAccountNumber = parsed.operationContext.accounts?.primaryAccountNumber,
            )
            val financial = financialContractResolver.resolve(html, accountsComplete)
            serviceCenterContractResolver.resolve(html, financial)
        }
    }
}
