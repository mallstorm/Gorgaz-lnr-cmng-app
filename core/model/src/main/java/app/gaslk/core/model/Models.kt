package app.gaslk.core.model

import java.time.LocalDate

data class UserProfile(
    val fullName: String? = null,
    val email: String? = null,
    val address: String? = null,
    val accountNumber: String? = null,
    val totalAreaM2: Double? = null,
    val residentsCount: Int? = null,
)

data class DebtPeriod(
    val month: Int,
    val year: Int,
)

data class Balance(
    val headline: MoneyAmount? = null,
    val headlineKind: BalanceKind = BalanceKind.UNKNOWN,
    val debtAtPeriodStart: MoneyAmount? = null,
    val accrued: MoneyAmount? = null,
    val paid: MoneyAmount? = null,
    val debtPeriod: DebtPeriod? = null,
)

/** One server-provided row from the cabinet's "История оплат" settlement table. */
data class BillingHistoryEntry(
    val period: String,
    val openingBalance: MoneyAmount? = null,
    val accrued: MoneyAmount? = null,
    val volumeM3: Double? = null,
    val paid: MoneyAmount? = null,
    val closingBalance: MoneyAmount? = null,
)

enum class BalanceKind { DEBT, OVERPAYMENT, ZERO, UNKNOWN }

data class MoneyAmount(val rubles: Double)

data class GasMeter(
    val operationKey: String,
    val name: String,
    val serialNumber: String? = null,
    val nextVerificationDate: LocalDate? = null,
    val lastReading: Double? = null,
    val verificationTrackingEnabled: Boolean = true,
)

data class GasEquipment(
    val name: String,
    val type: String? = null,
    val verificationDate: LocalDate? = null,
    /** Factory / meter serial number when the backend exposes it in the equipment table. */
    val serialNumber: String? = null,
    val verificationTrackingEnabled: Boolean = true,
)

data class MeterReading(
    val meterName: String,
    val date: LocalDate?,
    val value: Double?,
    val consumption: Double?,
    val status: String? = null,
    val source: String? = null,
)

data class Receipt(
    val monthLabel: String,
    val url: String,
    val suggestedFileName: String? = null,
)

data class ServiceCenter(
    val name: String,
    val phones: List<String>,
    val department: String? = null,
)

data class Appeal(
    val date: LocalDate? = null,
    val number: String? = null,
    val accountNumber: String? = null,
    val status: String? = null,
    val topic: String? = null,
)

data class ElectronicReceiptPreference(
    val enabled: Boolean? = null,
    val email: String? = null,
)

data class AccountRef(
    /** Backend selector taken from the existing account link/query. */
    val selector: String,
    val number: String,
    val label: String? = null,
    val isCurrent: Boolean = false,
    val isPrimary: Boolean = false,
)

data class DashboardSnapshot(
    val profile: UserProfile,
    val balance: Balance,
    val billingHistory: List<BillingHistoryEntry> = emptyList(),
    val meters: List<GasMeter>,
    val equipment: List<GasEquipment>,
    val readings: List<MeterReading>,
    val receipts: List<Receipt>,
    val serviceCenter: ServiceCenter?,
    val appeals: List<Appeal> = emptyList(),
    val accounts: List<AccountRef>,
    val electronicReceipt: ElectronicReceiptPreference? = null,
    val fetchedAtEpochMillis: Long = System.currentTimeMillis(),
)

data class ReadingSubmission(
    val meterOperationKey: String,
    val previousValue: Double?,
    val newValue: Double,
    val accountNumber: String? = null,
) {
    val consumption: Double? get() = previousValue?.let { newValue - it }
}

data class ReadingSubmitResult(
    val accepted: Boolean,
    val message: String,
)

enum class PaymentMethod(val backendValue: String) {
    CARD("card"),
    QR("qr"),
}

data class PaymentRequest(
    val amountRubles: Double,
    val method: PaymentMethod,
    val accountNumber: String? = null,
)

data class PaymentLink(
    val url: String,
    val method: PaymentMethod,
)

/** How the official cabinet confirms that the subscriber owns the account being attached. */
enum class AccountVerificationType(val backendValue: String) {
    METER("meter"),
    AMOUNT("amount"),
}

data class AccountAttachRequest(
    val accountNumber: String,
    val address: String,
    val verificationValue: String,
    val verificationType: AccountVerificationType = AccountVerificationType.METER,
)

data class AccountOperationResult(
    val success: Boolean,
    val message: String,
)
