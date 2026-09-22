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

    fun replace(value: BackendOperationContext) {
        current = value
    }

    fun meter(operationKey: String, expectedAccount: String? = null): MeterOperationContext? {
        if (expectedAccount.isNullOrBlank() || expectedAccount != current.accountNumber) return null
        return current.meters[operationKey]
    }
    fun payment(): PaymentOperationContext? = current.payment
    fun accounts(): AccountOperationContext? = current.accounts
    fun electronicReceipt(): ElectronicReceiptOperationContext? = current.electronicReceipt

    fun clear() {
        current = BackendOperationContext()
    }
}
