package app.gaslk.core.reminders

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

class PaymentReminderScheduler(
    private val context: Context,
    private val store: PaymentReminderSettingsStore,
) {
    fun syncSchedule() {
        val manager = WorkManager.getInstance(context)
        val settings = store.get()
        if (!settings.enabled) {
            manager.cancelUniqueWork(WORK_NAME)
            return
        }

        val now = ZonedDateTime.now()
        var next = now
            .withHour(settings.notificationTime.hour)
            .withMinute(settings.notificationTime.minute)
            .withSecond(0)
            .withNano(0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val delayMinutes = Duration.between(now, next).toMinutes().coerceAtLeast(1)

        val request = PeriodicWorkRequestBuilder<PaymentReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
            .build()
        manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    companion object { const val WORK_NAME = "gaslk_payment_reminders" }
}
