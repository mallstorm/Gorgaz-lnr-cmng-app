package app.gaslk.core.security

import android.content.Context

/**
 * Stores only local app-lock preferences. No biometric template or credential is ever stored.
 * The actual authentication is performed by Android's BiometricPrompt in the app layer.
 */
class BiometricSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("gaslk_security_settings_v1", Context.MODE_PRIVATE)

    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, false)

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    /**
     * Delay after which returning from background requires device authentication again.
     * Supported values are deliberately bounded so a corrupted preference cannot disable locking forever.
     */
    fun relockTimeoutSeconds(): Int = prefs
        .getInt(KEY_RELOCK_TIMEOUT_SECONDS, DEFAULT_RELOCK_TIMEOUT_SECONDS)
        .takeIf { it in SUPPORTED_RELOCK_TIMEOUT_SECONDS }
        ?: DEFAULT_RELOCK_TIMEOUT_SECONDS

    fun setRelockTimeoutSeconds(seconds: Int) {
        require(seconds in SUPPORTED_RELOCK_TIMEOUT_SECONDS) { "Unsupported relock timeout: $seconds" }
        prefs.edit().putInt(KEY_RELOCK_TIMEOUT_SECONDS, seconds).apply()
    }

    companion object {
        val SUPPORTED_RELOCK_TIMEOUT_SECONDS = setOf(0, 30, 120, 300)
        const val DEFAULT_RELOCK_TIMEOUT_SECONDS = 120

        private const val KEY_ENABLED = "biometric_app_lock"
        private const val KEY_RELOCK_TIMEOUT_SECONDS = "biometric_relock_timeout_seconds"
    }
}
