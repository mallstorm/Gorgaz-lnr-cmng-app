package app.gaslk

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.database.WidgetSnapshotStore
import app.gaslk.core.network.PersistentCookieJar
import app.gaslk.core.network.SessionExpiredException
import app.gaslk.core.reminders.ReminderSettingsStore
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.io.IOException
import java.time.YearMonth
import java.util.concurrent.TimeUnit

/**
 * Keeps the home-screen widget current without opening the app: every few hours, on any
 * network, the selected account is reloaded from the cabinet. It never logs in by itself and
 * never clears the session; an expired session simply leaves the last verified snapshot.
 */
class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun repository(): DashboardRepository
        fun widgetStore(): WidgetSnapshotStore
        fun cookieJar(): PersistentCookieJar
        fun reminders(): ReminderSettingsStore
    }

    override suspend fun doWork(): Result {
        if (!WidgetRefreshScheduler.hasWidgets(applicationContext)) return Result.success()
        val deps = EntryPointAccessors.fromApplication(applicationContext, Deps::class.java)
        if (!deps.cookieJar().hasCookiesFor()) return Result.success()
        return try {
            val snapshot = deps.repository().refreshNetwork(deps.widgetStore().get()?.accountSelector).snapshot
            if (snapshot.readings.any { it.date?.let(YearMonth::from) == YearMonth.now() }) {
                deps.reminders().markSubmitted(snapshot.profile.accountNumber)
            }
            Result.success()
        } catch (e: SessionExpiredException) {
            Result.success()
        } catch (e: IOException) {
            Result.retry()
        } catch (e: Exception) {
            Result.success()
        }
    }
}

object WidgetRefreshScheduler {
    private const val WORK_NAME = "gaslk_widget_refresh"

    fun hasWidgets(context: Context): Boolean = runCatching {
        AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, GasAccountWidgetProvider::class.java))
            .isNotEmpty()
    }.getOrDefault(false)

    fun sync(context: Context) {
        val manager = WorkManager.getInstance(context)
        if (!hasWidgets(context)) {
            manager.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(4, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
