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

class ReadingReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : Worker(appContext, params) {

    override fun doWork(): Result {
        val store = ReminderSettingsStore(applicationContext)
        val settings = store.get()
        if (!settings.enabled) return Result.success()

        val today = LocalDate.now()
        if (today.dayOfMonth !in 15..25) return Result.success()
        if (store.submittedCurrentThisMonth()) return Result.success()

        val shouldNotify = today.dayOfMonth == settings.firstDay || today.dayOfMonth == settings.followUpDay
        if (!shouldNotify) return Result.success()

        val stamp = today.toString()
        if (store.lastNotificationStamp() == stamp) return Result.success()

        ensureChannel()
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        val text = if (today.dayOfMonth <= settings.firstDay) {
            "Начался период передачи показаний газа: с 15 по 25 число."
        } else {
            "Проверьте показания газа. До окончания рекомендуемого периода осталось несколько дней."
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Показания газа")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
        store.setLastNotificationStamp(stamp)
        return Result.success()
    }

    private fun ensureChannel() {
        if (android.os.Build.VERSION.SDK_INT < 26) return
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Напоминания о показаниях",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = "Напоминания о периоде передачи показаний газа" },
        )
    }

    companion object {
        const val CHANNEL_ID = "gaslk_reading_reminders"
        const val NOTIFICATION_ID = 15025
    }
}
