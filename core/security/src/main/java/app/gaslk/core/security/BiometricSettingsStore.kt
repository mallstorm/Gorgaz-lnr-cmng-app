package app.gaslk.core.security

import android.content.Context

/**
 * Stores only the user's app-lock preference. No biometric template or credential is ever stored.
 * The actual authentication is performed by Android's BiometricPrompt in the app layer.
 */
class BiometricSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("gaslk_security_settings_v1", Context.MODE_PRIVATE)

    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, false)
    fun setEnabled(enabled: Boolean) { prefs.edit().putBoolean(KEY_ENABLED, enabled).apply() }

    private companion object { const val KEY_ENABLED = "biometric_app_lock" }
}
