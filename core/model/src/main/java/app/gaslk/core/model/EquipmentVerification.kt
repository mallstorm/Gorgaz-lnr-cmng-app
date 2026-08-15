package app.gaslk.core.model

import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class VerificationStatus { UNKNOWN, OVERDUE, DUE_SOON, VALID }

data class EquipmentVerificationSummary(
    val total: Int,
    val overdue: Int,
    val dueSoon: Int,
    val valid: Int,
    val unknown: Int,
    val nextVerification: LocalDate?,
)

object EquipmentVerificationCalculator {
    const val DEFAULT_DUE_SOON_DAYS = 90L

    fun status(
        verificationDate: LocalDate?,
        today: LocalDate = LocalDate.now(),
        dueSoonDays: Long = DEFAULT_DUE_SOON_DAYS,
    ): VerificationStatus {
        if (verificationDate == null) return VerificationStatus.UNKNOWN
        if (verificationDate.isBefore(today)) return VerificationStatus.OVERDUE
        val days = ChronoUnit.DAYS.between(today, verificationDate)
        return if (days <= dueSoonDays) VerificationStatus.DUE_SOON else VerificationStatus.VALID
    }

    fun summarize(
        items: List<GasEquipment>,
        today: LocalDate = LocalDate.now(),
        dueSoonDays: Long = DEFAULT_DUE_SOON_DAYS,
    ): EquipmentVerificationSummary {
        val statuses = items.map { status(it.verificationDate, today, dueSoonDays) }
        return EquipmentVerificationSummary(
            total = items.size,
            overdue = statuses.count { it == VerificationStatus.OVERDUE },
            dueSoon = statuses.count { it == VerificationStatus.DUE_SOON },
            valid = statuses.count { it == VerificationStatus.VALID },
            unknown = statuses.count { it == VerificationStatus.UNKNOWN },
            nextVerification = items.mapNotNull { it.verificationDate }.filter { !it.isBefore(today) }.minOrNull(),
        )
    }
}
