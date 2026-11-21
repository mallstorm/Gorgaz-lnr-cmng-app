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
        val page = when (section) {
            ProfileSection.READINGS -> "pokazania.php"
            ProfileSection.RECEIPTS -> "kvitanci.php"
            ProfileSection.ACCOUNTS -> "edit_profile.php"
            else -> "profile.php"
        }
        val builder = BackendConfig.baseUrl.newBuilder().addPathSegment("lk").addPathSegment(page)
        if (!accountSelector.isNullOrBlank()) builder.addQueryParameter("account", accountSelector)
        if (section == ProfileSection.SERVICE_CENTER) builder.addQueryParameter("open", section.backendValue)
        val response = SessionPageClient(client).get(Request.Builder().url(builder.build()).get().build())
        response.use {
            val html = it.body.string()
            if (!it.isSuccessful) throw BackendHttpException(it.code)
            when (BackendPageClassifier.classify(html)) {
                BackendPageKind.LOGIN -> throw SessionExpiredException()
                BackendPageKind.DDOS_GUARD -> throw BackendCompatibilityException(
                    "DDoS-Guard challenge requires compatibility update",
                )
                BackendPageKind.CONTENT -> Unit
            }
            val parsed = parser.parse(html, it.request.url)
            val requested = accountSelector?.takeIf { it.isNotBlank() }
            if (requested != null) {
                // A selector is normally the 12-digit account number, but older layouts link
                // objects by an opaque id. Resolve it through the page's own account list.
                val expected = parsed.dashboard.accounts.firstOrNull { it.selector == requested }?.number
                    ?: requested.takeIf { it.matches(ACCOUNT_NUMBER) }
                val actual = parsed.dashboard.profile.accountNumber
                if (expected != null && actual != null && actual != expected) {
                    throw BackendCompatibilityException("Response belongs to a different account")
                }
            }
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

    private companion object {
        val ACCOUNT_NUMBER = Regex("\\d{12}")
    }
}
