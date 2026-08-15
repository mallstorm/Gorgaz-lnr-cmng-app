package app.gaslk.core.reminders

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ReminderDecisionTest {
    @Test
    fun firstDayCreatesStartReminder() {
        val date = LocalDate.of(2026, 8, 15)
        assertEquals(
            ReminderKind.PERIOD_START,
            ReminderDecision.decide(date, true, false, 15, 23, null),
        )
    }

    @Test
    fun followUpCreatesSecondReminder() {
        val date = LocalDate.of(2026, 8, 23)
        assertEquals(
            ReminderKind.FOLLOW_UP,
            ReminderDecision.decide(date, true, false, 15, 23, null),
        )
    }

    @Test
    fun submittedAccountIsSuppressed() {
        val date = LocalDate.of(2026, 8, 23)
        assertEquals(
            ReminderKind.NONE,
            ReminderDecision.decide(date, true, true, 15, 23, null),
        )
    }

    @Test
    fun duplicateSameDayIsSuppressed() {
        val date = LocalDate.of(2026, 8, 15)
        assertEquals(
            ReminderKind.NONE,
            ReminderDecision.decide(date, true, false, 15, 23, date.toString()),
        )
    }

    @Test
    fun dateOutsideWindowIsSuppressed() {
        val date = LocalDate.of(2026, 8, 26)
        assertEquals(
            ReminderKind.NONE,
            ReminderDecision.decide(date, true, false, 15, 23, null),
        )
    }
}
