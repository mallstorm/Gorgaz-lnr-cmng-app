package app.gaslk.core.reminders

import android.content.Context
import java.security.MessageDigest
import java.time.YearMonth

class ReminderSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("gaslk_reminders_v1", Context.MODE_PRIVATE)

    data class Settings(
        val enabled: Boolean = true,
        val hour: Int = 10,
        val firstDay: Int = 15,
        val followUpDay: Int = 23,
    )

    fun get(): Settings = Settings(
        enabled = prefs.getBoolean(KEY_ENABLED, true),
        hour = prefs.getInt(KEY_HOUR, 10).coerceIn(6, 22),
        firstDay = 15,
        followUpDay = 23,
    )

    fun setEnabled(value: Boolean) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()
    fun setHour(value: Int) = prefs.edit().putInt(KEY_HOUR, value.coerceIn(6, 22)).apply()

    /** Stores only a one-way fingerprint, never a raw account number. */
    fun markSubmitted(accountKey: String?) {
        prefs.edit().putString(submittedKey(fingerprint(accountKey)), YearMonth.now().toString()).apply()
    }

    fun submittedCurrentThisMonth(month: YearMonth = YearMonth.now()): Boolean {
        val fp = currentAccountFingerprint()
        return prefs.getString(submittedKey(fp), null) == month.toString()
    }

    /** Stores only a one-way fingerprint, never a raw account number. */
    fun setCurrentAccount(accountKey: String?) {
        prefs.edit().putString(KEY_CURRENT_ACCOUNT_FP, fingerprint(accountKey)).apply()
    }

    fun reminderSentCurrent(kind: ReminderKind, month: YearMonth = YearMonth.now()): Boolean {
        if (kind == ReminderKind.NONE) return false
        return prefs.getString(reminderKey(currentAccountFingerprint(), kind), null) == month.toString()
    }

    /** De-duplication is per linked account and per reminder kind. */
    fun markReminderSentCurrent(kind: ReminderKind, month: YearMonth = YearMonth.now()) {
        if (kind == ReminderKind.NONE) return
        prefs.edit()
            .putString(reminderKey(currentAccountFingerprint(), kind), month.toString())
            .apply()
    }

    private fun currentAccountFingerprint(): String =
        prefs.getString(KEY_CURRENT_ACCOUNT_FP, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_FP

    private fun submittedKey(fingerprint: String): String = "submitted_$fingerprint"
    private fun reminderKey(fingerprint: String, kind: ReminderKind): String =
        "reminder_${kind.name.lowercase()}_$fingerprint"

    private fun fingerprint(value: String?): String {
        if (value.isNullOrBlank()) return DEFAULT_FP
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private companion object {
        const val KEY_ENABLED = "enabled"
        const val KEY_HOUR = "hour"
        const val KEY_CURRENT_ACCOUNT_FP = "current_account_fp"
        const val DEFAULT_FP = "default"
    }
}
