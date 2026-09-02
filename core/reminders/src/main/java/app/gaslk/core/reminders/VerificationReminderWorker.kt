package app.gaslk.core.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Verification notifications are informational. A past date is never described as a service
 * violation: it only means that the date currently known to the application is in the past.
 */
class VerificationReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : Worker(appContext, params) {
    override fun doWork(): Result {
        val store = VerificationPreferencesStore(applicationContext)
        if (!store.notificationsEnabled()) return Result.success()
        if (
            android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        val today = LocalDate.now()
        val candidate = store.currentEntries()
            .mapNotNull { entry ->
                if (!entry.verificationEnabled) return@mapNotNull null
                val date = entry.effectiveDate ?: return@mapNotNull null
                val days = ChronoUnit.DAYS.between(today, date)
                val bucket = when {
                    days < 0 -> "past"
                    days <= 30 -> "30"
                    days <= 90 -> "90"
                    else -> return@mapNotNull null
                }
                Triple(entry, date, bucket)
            }
            .firstOrNull { (entry, date, bucket) ->
                !store.wasVerificationNoticeSent(entry.id, date, bucket)
            } ?: return Result.success()

        ensureChannel()
        val (entry, date, bucket) = candidate
        val formatted = "%02d.%02d.%04d".format(date.dayOfMonth, date.monthValue, date.year)
        val text = when (bucket) {
            "past" -> "По сохранённым данным дата поверки для «${entry.name}» — $formatted. Проверьте актуальность сведений в личном кабинете."
            "30" -> "Дата поверки для «${entry.name}» — $formatted. До указанной даты осталось не более 30 дней."
            else -> "Дата поверки для «${entry.name}» — $formatted. До указанной даты осталось не более 90 дней."
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Поверка оборудования")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(notificationId(entry.id), notification)
        store.markVerificationNoticeSent(entry.id, date, bucket)
        return Result.success()
    }

    private fun ensureChannel() {
        if (android.os.Build.VERSION.SDK_INT < 26) return
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Поверка оборудования",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Информационные напоминания о сохранённых датах поверки оборудования"
            },
        )
    }

    private fun notificationId(id: String): Int = 26000 + (id.hashCode() and 0x0fff)

    companion object { const val CHANNEL_ID = "gaslk_verification_reminders" }
}