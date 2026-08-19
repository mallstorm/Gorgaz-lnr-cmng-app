package app.gaslk.core.reminders

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.MonthDay

class PaymentReminderDecisionTest {
    @Test
    fun singleDateMatchesOnlyExactDate() {
        val settings = PaymentReminderSettings(
            enabled = true,
            mode = PaymentReminderMode.SINGLE_DATE,
            singleDate = LocalDate.of(2026, 8, 25),
            notificationTime = LocalTime.of(10, 0),
        )
        assertTrue(PaymentReminderDecision.shouldNotify(LocalDate.of(2026, 8, 25), settings))
        assertFalse(PaymentReminderDecision.shouldNotify(LocalDate.of(2026, 8, 24), settings))
    }

    @Test
    fun periodWithoutDailyNotifiesAtStartAndEndOnly() {
        val settings = PaymentReminderSettings(
            enabled = true,
            mode = PaymentReminderMode.PERIOD,
            periodStart = MonthDay.of(8, 17),
            periodEnd = MonthDay.of(8, 26),
            repeatDailyInPeriod = false,
        )
        assertTrue(PaymentReminderDecision.shouldNotify(LocalDate.of(2026, 8, 17), settings))
        assertFalse(PaymentReminderDecision.shouldNotify(LocalDate.of(2026, 8, 20), settings))
        assertTrue(PaymentReminderDecision.shouldNotify(LocalDate.of(2026, 8, 26), settings))
    }

    @Test
    fun dailyPeriodNotifiesEveryDayInsideRange() {
        val settings = PaymentReminderSettings(
            enabled = true,
            mode = PaymentReminderMode.PERIOD,
            periodStart = MonthDay.of(8, 17),
            periodEnd = MonthDay.of(8, 26),
            repeatDailyInPeriod = true,
        )
        assertTrue(PaymentReminderDecision.shouldNotify(LocalDate.of(2026, 8, 20), settings))
        assertFalse(PaymentReminderDecision.shouldNotify(LocalDate.of(2026, 8, 27), settings))
    }

    @Test
    fun periodCanWrapAcrossNewYear() {
        val settings = PaymentReminderSettings(
            enabled = true,
            mode = PaymentReminderMode.PERIOD,
            periodStart = MonthDay.of(12, 27),
            periodEnd = MonthDay.of(1, 5),
            repeatDailyInPeriod = true,
        )
        assertTrue(PaymentReminderDecision.shouldNotify(LocalDate.of(2026, 12, 30), settings))
        assertTrue(PaymentReminderDecision.shouldNotify(LocalDate.of(2027, 1, 3), settings))
        assertFalse(PaymentReminderDecision.shouldNotify(LocalDate.of(2027, 1, 6), settings))
    }

    @Test
    fun disabledNeverNotifies() {
        val settings = PaymentReminderSettings(
            enabled = false,
            mode = PaymentReminderMode.SINGLE_DATE,
            singleDate = LocalDate.of(2026, 8, 25),
        )
        assertFalse(PaymentReminderDecision.shouldNotify(LocalDate.of(2026, 8, 25), settings))
    }
}
