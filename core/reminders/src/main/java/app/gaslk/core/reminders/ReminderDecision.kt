package app.gaslk.core.reminders

import java.time.LocalDate

enum class ReminderKind { NONE, PERIOD_START, FOLLOW_UP }

object ReminderDecision {
    /**
     * A daily WorkManager run may be delayed by Android, so reminders are window based rather
     * than requiring an exact calendar day. This prevents missing the 15th/23rd reminder after
     * Doze, device shutdown or a late app install.
     */
    fun decide(
        date: LocalDate,
        enabled: Boolean,
        submittedThisMonth: Boolean,
        firstDay: Int,
        followUpDay: Int,
        periodStartSentThisMonth: Boolean,
        followUpSentThisMonth: Boolean,
    ): ReminderKind {
        if (!enabled || submittedThisMonth) return ReminderKind.NONE
        if (date.dayOfMonth !in firstDay..25) return ReminderKind.NONE

        return when {
            date.dayOfMonth >= followUpDay && !followUpSentThisMonth -> ReminderKind.FOLLOW_UP
            date.dayOfMonth < followUpDay && !periodStartSentThisMonth -> ReminderKind.PERIOD_START
            else -> ReminderKind.NONE
        }
    }
}
