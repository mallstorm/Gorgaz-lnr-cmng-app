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

class PaymentReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : Worker(appContext, params) {
    override fun doWork(): Result {
        val store = PaymentReminderSettingsStore(applicationContext)
        val settings = store.get()
        val today = LocalDate.now()
        if (!PaymentReminderDecision.shouldNotify(today, settings)) return Result.success()
        if (store.wasSent(today, settings)) return Result.success()

        if (
            android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        ensureChannel()
        val text = "Проверьте начисления и сумму к оплате по вашему лицевому счёту."
        val builder = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Напоминание об оплате")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
        paymentContentIntent()?.let(builder::setContentIntent)

        NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, builder.build())
        store.markSent(today, settings)
        return Result.success()
    }

    private fun paymentContentIntent(): PendingIntent? {
        val intent = applicationContext.packageManager
            .getLaunchIntentForPackage(applicationContext.packageName)
            ?: return null
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        intent.putExtra(ReminderNavigation.EXTRA_TARGET, ReminderNavigation.TARGET_PAYMENTS)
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
                "Напоминания об оплате",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Локальные напоминания о выбранной пользователем дате или периоде оплаты"
            },
        )
    }

    companion object {
        const val CHANNEL_ID = "gaslk_payment_reminders"
        const val NOTIFICATION_ID = 17026
    }
}
