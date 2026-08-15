package app.gaslk.core.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.time.LocalDate
import java.time.YearMonth

class ReadingReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : Worker(appContext, params) {

    override fun doWork(): Result {
        val store = ReminderSettingsStore(applicationContext)
        val settings = store.get()
        val today = LocalDate.now()
        val month = YearMonth.from(today)
        val kind = ReminderDecision.decide(
            date = today,
            enabled = settings.enabled,
            submittedThisMonth = store.submittedCurrentThisMonth(month),
            firstDay = settings.firstDay,
            followUpDay = settings.followUpDay,
            periodStartSentThisMonth = store.reminderSentCurrent(ReminderKind.PERIOD_START, month),
            followUpSentThisMonth = store.reminderSentCurrent(ReminderKind.FOLLOW_UP, month),
        )
        if (kind == ReminderKind.NONE) return Result.success()

        ensureChannel()
        if (
            android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return Result.success()
        }

        val text = when (kind) {
            ReminderKind.PERIOD_START -> "Идёт период передачи показаний газа: с 15 по 25 число."
            ReminderKind.FOLLOW_UP -> "Проверьте показания газа. До окончания рекомендуемого периода осталось несколько дней."
            ReminderKind.NONE -> return Result.success()
        }

        val builder = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Показания газа")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)

        readingContentIntent()?.let(builder::setContentIntent)
        NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, builder.build())
        store.markReminderSentCurrent(kind, month)
        return Result.success()
    }

    private fun readingContentIntent(): PendingIntent? {
        val intent = applicationContext.packageManager
            .getLaunchIntentForPackage(applicationContext.packageName)
            ?: return null
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        intent.putExtra(ReminderNavigation.EXTRA_TARGET, ReminderNavigation.TARGET_READINGS)
        return PendingIntent.getActivity(
            applicationContext,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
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
