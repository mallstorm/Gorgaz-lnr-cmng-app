package app.gaslk

import android.app.Application
import app.gaslk.core.reminders.ReminderScheduler
import app.gaslk.core.reminders.VerificationReminderScheduler
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class GasLkApplication : Application() {
    @Inject lateinit var reminderScheduler: ReminderScheduler
    @Inject lateinit var verificationReminderScheduler: VerificationReminderScheduler

    override fun onCreate() {
        super.onCreate()
        reminderScheduler.syncSchedule()
        verificationReminderScheduler.syncSchedule()
    }
}
