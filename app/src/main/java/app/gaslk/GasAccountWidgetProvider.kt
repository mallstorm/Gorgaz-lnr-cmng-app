package app.gaslk

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.database.WidgetSnapshotStore
import app.gaslk.core.model.BalanceKind
import app.gaslk.core.reminders.ReminderNavigation
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import javax.inject.Inject

/** Home-screen account widget. It always represents one explicitly selected personal account. */
@AndroidEntryPoint
class GasAccountWidgetProvider : AppWidgetProvider() {
    @Inject lateinit var snapshotStore: WidgetSnapshotStore
    @Inject lateinit var repository: DashboardRepository

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        render(context, manager, ids)
        WidgetRefreshScheduler.sync(context)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetRefreshScheduler.sync(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetRefreshScheduler.sync(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, GasAccountWidgetProvider::class.java))
        when (intent.action) {
            WidgetSnapshotStore.ACTION_DATA_CHANGED -> render(context, manager, ids)
            ACTION_REFRESH -> refresh(context, manager, ids)
        }
    }

    private fun refresh(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        ids.forEach { manager.updateAppWidget(it, remoteViews(context, snapshotStore.get(), refreshing = true)) }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                repository.refreshNetwork(snapshotStore.get()?.accountSelector)
            } catch (_: Throwable) {
                // The last verified snapshot remains visible when offline or after server expiry.
            } finally {
                render(context, manager, ids)
                pending.finish()
            }
        }
    }

    private fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val data = snapshotStore.get()
        ids.forEach { manager.updateAppWidget(it, remoteViews(context, data, refreshing = false)) }
    }

    private fun remoteViews(
        context: Context,
        data: WidgetSnapshotStore.WidgetSnapshot?,
        refreshing: Boolean,
    ): RemoteViews = RemoteViews(context.packageName, R.layout.widget_gas_account).apply {
        val present = data != null
        setViewVisibility(R.id.widget_content, if (present) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.widget_empty, if (present) View.GONE else View.VISIBLE)
        if (present) {
            val amount = data.balanceRubles?.let { formatRubles(it, data.kind) } ?: "—"
            val (label, color) = when (data.kind) {
                BalanceKind.DEBT -> "Задолженность" to R.color.widget_debt
                BalanceKind.OVERPAYMENT -> "Переплата" to R.color.widget_overpayment
                BalanceKind.ZERO -> "Расчёты завершены" to R.color.widget_neutral
                BalanceKind.UNKNOWN -> "Расчёты" to R.color.widget_neutral
            }
            setTextViewText(R.id.widget_account, "ЛС " + maskAccount(data.accountNumber))
            setTextViewText(R.id.widget_balance_label, label)
            setTextViewText(R.id.widget_balance, amount)
            setTextColor(R.id.widget_balance, context.getColor(color))
            val receipt = data.latestReceiptMonth
            setViewVisibility(R.id.widget_receipt, if (receipt == null) View.GONE else View.VISIBLE)
            setTextViewText(R.id.widget_receipt, "Новая квитанция · $receipt")
            setTextViewText(R.id.widget_refresh, if (refreshing) "Обновление…" else "↻")
        }
        setOnClickPendingIntent(R.id.widget_pay, appIntent(context, ReminderNavigation.TARGET_PAYMENTS, 11))
        setOnClickPendingIntent(R.id.widget_receipt, appIntent(context, ReminderNavigation.TARGET_RECEIPTS, 12))
        setOnClickPendingIntent(R.id.widget_readings, appIntent(context, ReminderNavigation.TARGET_READINGS, 13))
        setOnClickPendingIntent(R.id.widget_refresh, refreshIntent(context))
        setOnClickPendingIntent(R.id.widget_empty, appIntent(context, null, 14))
    }

    private fun appIntent(context: Context, target: String?, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (target != null) putExtra(ReminderNavigation.EXTRA_TARGET, target)
        }
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun refreshIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        15,
        Intent(context, GasAccountWidgetProvider::class.java).setAction(ACTION_REFRESH),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun formatRubles(value: Double, kind: BalanceKind): String {
        val prefix = when (kind) {
            BalanceKind.OVERPAYMENT -> "+"
            BalanceKind.DEBT -> "−"
            else -> ""
        }
        return prefix + NumberFormat.getNumberInstance(Locale("ru", "RU")).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
        }.format(kotlin.math.abs(value)) + " ₽"
    }

    private fun maskAccount(value: String?): String = value?.takeLast(4)?.padStart(8, '•') ?: "не выбран"

    companion object { private const val ACTION_REFRESH = "app.gaslk.action.WIDGET_REFRESH" }
}
