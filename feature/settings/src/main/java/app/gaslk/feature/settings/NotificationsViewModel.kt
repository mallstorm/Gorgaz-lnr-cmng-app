package app.gaslk.feature.settings

import androidx.lifecycle.ViewModel
import app.gaslk.core.reminders.PaymentReminderMode
import app.gaslk.core.reminders.PaymentReminderScheduler
import app.gaslk.core.reminders.PaymentReminderSettings
import app.gaslk.core.reminders.PaymentReminderSettingsStore
import app.gaslk.core.reminders.ReminderScheduler
import app.gaslk.core.reminders.ReminderSettingsStore
import app.gaslk.core.reminders.VerificationEquipmentEntry
import app.gaslk.core.reminders.VerificationPreferencesStore
import app.gaslk.core.reminders.VerificationReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.LocalTime
import java.time.MonthDay
import javax.inject.Inject

data class NotificationsUiState(
    val readingsEnabled: Boolean = true,
    val readingsHour: Int = 10,
    val verificationEnabled: Boolean = false,
    val verificationEquipment: List<VerificationEquipmentEntry> = emptyList(),
    val payment: PaymentReminderSettings = PaymentReminderSettings(),
)

@HiltViewModel
class NotificationsViewModel @Inject constructor(
    private val readingsStore: ReminderSettingsStore,
    private val readingsScheduler: ReminderScheduler,
    private val verificationStore: VerificationPreferencesStore,
    private val verificationScheduler: VerificationReminderScheduler,
    private val paymentStore: PaymentReminderSettingsStore,
    private val paymentScheduler: PaymentReminderScheduler,
) : ViewModel() {
    private val _state = MutableStateFlow(load())
    val state = _state.asStateFlow()

    fun refresh() { _state.value = load() }

    fun setReadingsEnabled(enabled: Boolean) {
        readingsStore.setEnabled(enabled)
        readingsScheduler.syncSchedule()
        _state.update { it.copy(readingsEnabled = enabled) }
    }

    fun setReadingsHour(hour: Int) {
        readingsStore.setHour(hour)
        readingsScheduler.syncSchedule()
        _state.update { it.copy(readingsHour = hour) }
    }

    fun setVerificationEnabled(enabled: Boolean) {
        verificationStore.setNotificationsEnabled(enabled)
        verificationScheduler.syncSchedule()
        _state.update { it.copy(verificationEnabled = enabled) }
    }

    fun setEquipmentVerificationEnabled(equipmentId: String, enabled: Boolean) {
        verificationStore.setEquipmentVerificationEnabled(equipmentId, enabled)
        verificationScheduler.syncSchedule()
        _state.update { it.copy(verificationEquipment = verificationStore.currentEntries()) }
    }

    fun setManualVerificationDate(equipmentId: String, date: LocalDate?) {
        verificationStore.setManualDate(equipmentId, date)
        verificationScheduler.syncSchedule()
        _state.update { it.copy(verificationEquipment = verificationStore.currentEntries()) }
    }

    fun setPaymentEnabled(enabled: Boolean) = updatePayment { it.copy(enabled = enabled) }
    fun setPaymentMode(mode: PaymentReminderMode) = updatePayment { it.copy(mode = mode) }
    fun setPaymentSingleDate(date: LocalDate?) = updatePayment { it.copy(singleDate = date) }
    fun setPaymentPeriodStart(date: MonthDay?) = updatePayment { it.copy(periodStart = date) }
    fun setPaymentPeriodEnd(date: MonthDay?) = updatePayment { it.copy(periodEnd = date) }
    fun setPaymentTime(time: LocalTime) = updatePayment { it.copy(notificationTime = time) }
    fun setPaymentRepeatDaily(enabled: Boolean) = updatePayment { it.copy(repeatDailyInPeriod = enabled) }

    private fun updatePayment(transform: (PaymentReminderSettings) -> PaymentReminderSettings) {
        val updated = transform(_state.value.payment)
        paymentStore.set(updated)
        paymentScheduler.syncSchedule()
        _state.update { it.copy(payment = updated) }
    }

    private fun load(): NotificationsUiState {
        val readings = readingsStore.get()
        return NotificationsUiState(
            readingsEnabled = readings.enabled,
            readingsHour = readings.hour,
            verificationEnabled = verificationStore.notificationsEnabled(),
            verificationEquipment = verificationStore.currentEntries(),
            payment = paymentStore.get(),
        )
    }
}