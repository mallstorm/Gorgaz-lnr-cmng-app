package app.gaslk.core.reminders

import java.time.LocalDate

enum class ReminderKind { NONE, PERIOD_START, FOLLOW_UP }

object ReminderDecision {
    fun decide(
        date: LocalDate,
        enabled: Boolean,
        submittedThisMonth: Boolean,
        firstDay: Int,
        followUpDay: Int,
        lastNotificationStamp: String?,
    ): ReminderKind {
        if (!enabled || submittedThisMonth) return ReminderKind.NONE
        if (date.dayOfMonth !in 15..25) return ReminderKind.NONE
        if (lastNotificationStamp == date.toString()) return ReminderKind.NONE
        return when (date.dayOfMonth) {
            firstDay -> ReminderKind.PERIOD_START
            followUpDay -> ReminderKind.FOLLOW_UP
            else -> ReminderKind.NONE
        }
    }
}
