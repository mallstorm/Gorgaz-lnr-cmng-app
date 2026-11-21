package app.gaslk.core.network

/**
 * Runtime-only backend identifiers parsed from authenticated pages.
 * These values are deliberately kept out of domain models and must never be persisted/logged.
 */
data class MeterOperationContext(
    val equipmentUuid: String,
    val abonentUuid: String,
    val payToken: String = "",
)

data class PaymentOperationContext(
    val userId: String,
    val accountUuid: String,
    val accountNumber: String,
    val payToken: String = "",
)

data class AccountOperationContext(
    val userId: String?,
    val primaryAccountNumber: String?,
    val payToken: String?,
    val deleteTargets: Map<String, String> = emptyMap(),
)

data class ElectronicReceiptOperationContext(
    val userId: String,
    val payToken: String,
    val abonentUuid: String,
    val accountNumber: String,
    val email: String,
)

data class BackendOperationContext(
    val accountNumber: String? = null,
    val meters: Map<String, MeterOperationContext> = emptyMap(),
    val payment: PaymentOperationContext? = null,
    val accounts: AccountOperationContext? = null,
    val electronicReceipt: ElectronicReceiptOperationContext? = null,
)

class OperationContextStore {
    @Volatile private var current: BackendOperationContext = BackendOperationContext()
    private val byAccount = linkedMapOf<String, BackendOperationContext>()

    @Synchronized
    fun replace(value: BackendOperationContext) {
        val account = value.accountNumber?.takeIf { it.isNotBlank() }
        if (account == null) {
            current = value
            return
        }
        val previous = byAccount[account]
        val merged = if (previous == null) value else BackendOperationContext(
            accountNumber = account,
            meters = value.meters.ifEmpty { previous.meters },
            payment = value.payment ?: previous.payment,
            accounts = value.accounts ?: previous.accounts,
            electronicReceipt = value.electronicReceipt ?: previous.electronicReceipt,
        )
        byAccount.remove(account)
        byAccount[account] = merged
        current = merged
    }

    @Synchronized
    fun meter(operationKey: String, expectedAccount: String? = null): MeterOperationContext? {
        val context = forAccount(expectedAccount) ?: return null
        return context.meters[operationKey]
    }
    @Synchronized fun payment(expectedAccount: String? = null): PaymentOperationContext? =
        forAccount(expectedAccount)?.payment
    @Synchronized fun accounts(expectedAccount: String? = null): AccountOperationContext? =
        forAccount(expectedAccount)?.accounts
    /**
     * Account-management targets are user-level: any authenticated page of the same cabinet may
     * carry them. Prefer the current page and fall back to the newest page that exposed one.
     */
    @Synchronized fun accountTarget(accountNumber: String): String? =
        current.accounts?.deleteTargets?.get(accountNumber)
            ?: byAccount.values.reversed().firstNotNullOfOrNull { it.accounts?.deleteTargets?.get(accountNumber) }
    @Synchronized fun electronicReceipt(expectedAccount: String? = null): ElectronicReceiptOperationContext? =
        forAccount(expectedAccount)?.electronicReceipt

    @Synchronized
    fun clear() {
        byAccount.clear()
        current = BackendOperationContext()
    }

    private fun forAccount(expectedAccount: String?): BackendOperationContext? {
        if (expectedAccount.isNullOrBlank()) return current
        return byAccount[expectedAccount]
    }
}
