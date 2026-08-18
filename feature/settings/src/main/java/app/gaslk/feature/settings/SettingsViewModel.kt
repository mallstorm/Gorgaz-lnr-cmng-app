package app.gaslk.feature.settings

import androidx.lifecycle.ViewModel
import app.gaslk.core.reminders.ReminderScheduler
import app.gaslk.core.reminders.ReminderSettingsStore
import app.gaslk.core.reminders.VerificationEquipmentEntry
import app.gaslk.core.reminders.VerificationPreferencesStore
import app.gaslk.core.reminders.VerificationReminderScheduler
import app.gaslk.core.security.BiometricSettingsStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import javax.inject.Inject

data class SettingsUiState(
    val remindersEnabled: Boolean = true,
    val reminderHour: Int = 10,
    val verificationNotificationsEnabled: Boolean = false,
    val verificationEquipment: List<VerificationEquipmentEntry> = emptyList(),
    val biometricLockEnabled: Boolean = false,
    val relockTimeoutSeconds: Int = BiometricSettingsStore.DEFAULT_RELOCK_TIMEOUT_SECONDS,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val store: ReminderSettingsStore,
    private val scheduler: ReminderScheduler,
    private val verificationStore: VerificationPreferencesStore,
    private val verificationScheduler: VerificationReminderScheduler,
    private val biometricSettings: BiometricSettingsStore,
) : ViewModel() {
    private val _state = MutableStateFlow(
        store.get().let {
            SettingsUiState(
                remindersEnabled = it.enabled,
                reminderHour = it.hour,
                verificationNotificationsEnabled = verificationStore.notificationsEnabled(),
                verificationEquipment = verificationStore.currentEntries(),
                biometricLockEnabled = biometricSettings.isEnabled(),
                relockTimeoutSeconds = biometricSettings.relockTimeoutSeconds(),
            )
        },
    )
    val state = _state.asStateFlow()

    fun setRemindersEnabled(enabled: Boolean) {
        store.setEnabled(enabled)
        _state.update { it.copy(remindersEnabled = enabled) }
        scheduler.syncSchedule()
    }

    fun setReminderHour(hour: Int) {
        store.setHour(hour)
        _state.update { it.copy(reminderHour = hour) }
        scheduler.syncSchedule()
    }

    fun setVerificationNotificationsEnabled(enabled: Boolean) {
        verificationStore.setNotificationsEnabled(enabled)
        _state.update { it.copy(verificationNotificationsEnabled = enabled) }
        verificationScheduler.syncSchedule()
    }

    fun setManualVerificationDate(equipmentId: String, date: LocalDate?) {
        verificationStore.setManualDate(equipmentId, date)
        refreshVerificationEquipment()
    }

    fun refreshVerificationEquipment() {
        _state.update { it.copy(verificationEquipment = verificationStore.currentEntries()) }
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        biometricSettings.setEnabled(enabled)
        _state.update { it.copy(biometricLockEnabled = enabled) }
    }

    fun setRelockTimeoutSeconds(seconds: Int) {
        biometricSettings.setRelockTimeoutSeconds(seconds)
        _state.update { it.copy(relockTimeoutSeconds = seconds) }
    }
}
