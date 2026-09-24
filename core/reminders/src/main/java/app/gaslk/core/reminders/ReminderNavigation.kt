package app.gaslk.core.reminders

/** Shared contract between background reminders and the app shell. */
object ReminderNavigation {
    const val EXTRA_TARGET = "app.gaslk.extra.REMINDER_TARGET"
    const val TARGET_READINGS = "readings"
    const val TARGET_PAYMENTS = "payments"
    const val TARGET_RECEIPTS = "receipts"
}
