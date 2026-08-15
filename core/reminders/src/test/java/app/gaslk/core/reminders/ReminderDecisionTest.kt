package app.gaslk.core.reminders

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ReminderDecisionTest {
    @Test
    fun firstWindowCreatesStartReminder() {
        val date = LocalDate.of(2026, 8, 15)
        assertEquals(
            ReminderKind.PERIOD_START,
            decide(date),
        )
    }

    @Test
    fun delayedWorkerStillCreatesStartReminderBeforeFollowUpWindow() {
        val date = LocalDate.of(2026, 8, 18)
        assertEquals(
            ReminderKind.PERIOD_START,
            decide(date),
        )
    }

    @Test
    fun followUpWindowCreatesSecondReminder() {
        val date = LocalDate.of(2026, 8, 23)
        assertEquals(
            ReminderKind.FOLLOW_UP,
            decide(date, periodStartSent = true),
        )
    }

    @Test
    fun lateWorkerOn25StillCreatesFollowUpReminder() {
        val date = LocalDate.of(2026, 8, 25)
        assertEquals(
            ReminderKind.FOLLOW_UP,
            decide(date, periodStartSent = true),
        )
    }

    @Test
    fun submittedAccountIsSuppressed() {
        val date = LocalDate.of(2026, 8, 23)
        assertEquals(
            ReminderKind.NONE,
            decide(date, submitted = true),
        )
    }

    @Test
    fun alreadyDeliveredKindIsSuppressed() {
        val date = LocalDate.of(2026, 8, 23)
        assertEquals(
            ReminderKind.NONE,
            decide(date, periodStartSent = true, followUpSent = true),
        )
    }

    @Test
    fun dateOutsideWindowIsSuppressed() {
        val date = LocalDate.of(2026, 8, 26)
        assertEquals(
            ReminderKind.NONE,
            decide(date),
        )
    }

    private fun decide(
        date: LocalDate,
        submitted: Boolean = false,
        periodStartSent: Boolean = false,
        followUpSent: Boolean = false,
    ) = ReminderDecision.decide(
        date = date,
        enabled = true,
        submittedThisMonth = submitted,
        firstDay = 15,
        followUpDay = 23,
        periodStartSentThisMonth = periodStartSent,
        followUpSentThisMonth = followUpSent,
    )
}
