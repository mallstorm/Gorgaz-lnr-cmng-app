package app.gaslk.core.reminders

import android.content.Context
import java.time.LocalDate
import java.time.LocalTime
import java.time.MonthDay

enum class PaymentReminderMode { SINGLE_DATE, PERIOD }

data class PaymentReminderSettings(
    val enabled: Boolean = false,
    val mode: PaymentReminderMode = PaymentReminderMode.PERIOD,
    val singleDate: LocalDate? = null,
    val periodStart: MonthDay? = null,
    val periodEnd: MonthDay? = null,
    val notificationTime: LocalTime = LocalTime.of(10, 0),
    val repeatDailyInPeriod: Boolean = false,
)

class PaymentReminderSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun get(): PaymentReminderSettings = PaymentReminderSettings(
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        mode = runCatching {
            PaymentReminderMode.valueOf(prefs.getString(KEY_MODE, PaymentReminderMode.PERIOD.name).orEmpty())
        }.getOrDefault(PaymentReminderMode.PERIOD),
        singleDate = prefs.getString(KEY_SINGLE_DATE, null)?.let(::parseDate),
        periodStart = prefs.getString(KEY_PERIOD_START, null)?.let(::parseMonthDay),
        periodEnd = prefs.getString(KEY_PERIOD_END, null)?.let(::parseMonthDay),
        notificationTime = prefs.getString(KEY_TIME, null)?.let(::parseTime) ?: LocalTime.of(10, 0),
        repeatDailyInPeriod = prefs.getBoolean(KEY_DAILY, false),
    )

    fun set(value: PaymentReminderSettings) {
        prefs.edit()
            .putBoolean(KEY_ENABLED, value.enabled)
            .putString(KEY_MODE, value.mode.name)
            .putString(KEY_SINGLE_DATE, value.singleDate?.toString())
            .putString(KEY_PERIOD_START, value.periodStart?.toString())
            .putString(KEY_PERIOD_END, value.periodEnd?.toString())
            .putString(KEY_TIME, value.notificationTime.toString())
            .putBoolean(KEY_DAILY, value.repeatDailyInPeriod)
            .apply()
    }

    fun wasSent(date: LocalDate, settings: PaymentReminderSettings): Boolean =
        prefs.getString(KEY_LAST_SENT, null) == marker(date, settings)

    fun markSent(date: LocalDate, settings: PaymentReminderSettings) {
        prefs.edit().putString(KEY_LAST_SENT, marker(date, settings)).apply()
    }

    private fun marker(date: LocalDate, settings: PaymentReminderSettings): String = buildString {
        append(date).append('|')
        append(settings.mode.name).append('|')
        append(settings.singleDate ?: "-").append('|')
        append(settings.periodStart ?: "-").append('|')
        append(settings.periodEnd ?: "-").append('|')
        append(settings.notificationTime).append('|')
        append(settings.repeatDailyInPeriod)
    }

    private fun parseDate(raw: String): LocalDate? = runCatching { LocalDate.parse(raw) }.getOrNull()
    private fun parseMonthDay(raw: String): MonthDay? = runCatching { MonthDay.parse(raw) }.getOrNull()
    private fun parseTime(raw: String): LocalTime? = runCatching { LocalTime.parse(raw) }.getOrNull()

    private companion object {
        const val PREFS = "gaslk_payment_reminders_v1"
        const val KEY_ENABLED = "enabled"
        const val KEY_MODE = "mode"
        const val KEY_SINGLE_DATE = "single_date"
        const val KEY_PERIOD_START = "period_start"
        const val KEY_PERIOD_END = "period_end"
        const val KEY_TIME = "notification_time"
        const val KEY_DAILY = "repeat_daily"
        const val KEY_LAST_SENT = "last_sent_payment_reminder"
    }
}

object PaymentReminderDecision {
    fun shouldNotify(date: LocalDate, settings: PaymentReminderSettings): Boolean {
        if (!settings.enabled) return false
        return when (settings.mode) {
            PaymentReminderMode.SINGLE_DATE -> settings.singleDate == date
            PaymentReminderMode.PERIOD -> {
                val start = settings.periodStart ?: return false
                val end = settings.periodEnd ?: return false
                val current = MonthDay.from(date)
                val inPeriod = if (start <= end) {
                    current >= start && current <= end
                } else {
                    // Period crosses New Year, e.g. 27.12 -> 05.01.
                    current >= start || current <= end
                }
                if (!inPeriod) false
                else settings.repeatDailyInPeriod || current == start || current == end
            }
        }
    }
}
