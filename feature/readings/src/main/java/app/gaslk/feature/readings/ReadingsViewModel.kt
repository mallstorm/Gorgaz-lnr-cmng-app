package app.gaslk.feature.readings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.data.DashboardSource
import app.gaslk.core.model.DashboardSnapshot
import app.gaslk.core.model.GasMeter
import app.gaslk.core.model.ReadingSubmission
import app.gaslk.core.model.ReadingRules
import app.gaslk.core.model.ReadingValidationError
import app.gaslk.core.network.*
import app.gaslk.core.reminders.ReminderSettingsStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

sealed interface ReadingsUiState {
    data object Loading : ReadingsUiState
    data class Content(
        val dashboard: DashboardSnapshot,
        val selectedMeterKey: String,
        val draft: String = "",
        val submitting: Boolean = false,
        val validationError: String? = null,
        val pendingConfirmation: ReadingSubmission? = null,
        val offline: Boolean = false,
    ) : ReadingsUiState
    data class Error(val message: String) : ReadingsUiState
}

sealed interface ReadingsEffect {
    data class Message(val text: String) : ReadingsEffect
    data object SessionExpired : ReadingsEffect
}

@HiltViewModel
class ReadingsViewModel @Inject constructor(
    private val repository: DashboardRepository,
    private val readingGateway: ReadingGateway,
    private val authGateway: AuthGateway,
    private val reminderStore: ReminderSettingsStore,
) : ViewModel() {
    private val _state = MutableStateFlow<ReadingsUiState>(ReadingsUiState.Loading)
    val state = _state.asStateFlow()
    private val _effects = Channel<ReadingsEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    init { load() }

    fun retry() = load(forceNetwork = true)

    fun selectMeter(operationKey: String) {
        val current = _state.value as? ReadingsUiState.Content ?: return
        if (current.dashboard.meters.none { it.operationKey == operationKey }) return
        _state.value = current.copy(selectedMeterKey = operationKey, draft = "", validationError = null, pendingConfirmation = null)
    }

    fun updateDraft(value: String) {
        val current = _state.value as? ReadingsUiState.Content ?: return
        val filtered = value.filter { it.isDigit() || it == ',' || it == '.' }.take(12)
        _state.value = current.copy(draft = filtered, validationError = null)
    }

    fun requestSubmit() {
        val current = _state.value as? ReadingsUiState.Content ?: return
        if (current.offline) {
            viewModelScope.launch { _effects.send(ReadingsEffect.Message("Передача показаний недоступна офлайн. Подключитесь к интернету и обновите экран.")) }
            return
        }
        val meter = current.selectedMeter() ?: return
        val value = current.draft.replace(',', '.').toDoubleOrNull()
        val error = validate(meter, value)
        if (error != null) {
            _state.value = current.copy(validationError = error)
            return
        }
        _state.value = current.copy(
            validationError = null,
            pendingConfirmation = ReadingSubmission(meter.operationKey, meter.lastReading, value!!),
        )
    }

    fun dismissConfirmation() {
        val current = _state.value as? ReadingsUiState.Content ?: return
        _state.value = current.copy(pendingConfirmation = null)
    }

    fun confirmSubmit() {
        val current = _state.value as? ReadingsUiState.Content ?: return
        if (current.offline) return
        val request = current.pendingConfirmation ?: return
        if (current.submitting) return
        _state.value = current.copy(submitting = true, pendingConfirmation = null)
        viewModelScope.launch {
            try {
                val result = readingGateway.submit(request)
                if (!result.accepted) throw BackendOperationException(result.message)
                reminderStore.markSubmitted(current.dashboard.profile.accountNumber)
                _effects.send(ReadingsEffect.Message(result.message))
                refreshAfterSubmit(request.meterOperationKey)
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (e is SessionExpiredException) {
                    authGateway.clearLocalSession()
                    _effects.send(ReadingsEffect.SessionExpired)
                } else {
                    val latest = _state.value as? ReadingsUiState.Content
                    if (latest != null) _state.value = latest.copy(submitting = false)
                    _effects.send(ReadingsEffect.Message(mapError(e)))
                }
            }
        }
    }

    private suspend fun refreshAfterSubmit(preferredMeterKey: String) {
        val loaded = repository.refreshNetwork(section = ProfileSection.READINGS)
        val snapshot = loaded.snapshot
        val selected = snapshot.meters.firstOrNull { it.operationKey == preferredMeterKey }?.operationKey
            ?: snapshot.meters.firstOrNull()?.operationKey.orEmpty()
        _state.value = ReadingsUiState.Content(snapshot, selected, draft = "", offline = false)
    }

    private fun load(forceNetwork: Boolean = false) = viewModelScope.launch {
        _state.value = ReadingsUiState.Loading
        try {
            val loaded = if (forceNetwork) repository.refreshNetwork(section = ProfileSection.READINGS)
            else repository.load(section = ProfileSection.READINGS)
            val data = loaded.snapshot
            val first = data.meters.firstOrNull()?.operationKey.orEmpty()
            _state.value = ReadingsUiState.Content(data, first, offline = loaded.source is DashboardSource.Cache)
        } catch (e: Throwable) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            if (e is SessionExpiredException) {
                authGateway.clearLocalSession()
                _effects.send(ReadingsEffect.SessionExpired)
            } else {
                _state.value = ReadingsUiState.Error(mapError(e))
            }
        }
    }

    private fun validate(meter: GasMeter, value: Double?): String? = when (ReadingRules.validate(meter.lastReading, value)) {
        ReadingValidationError.EMPTY -> "Введите показания счётчика"
        ReadingValidationError.NEGATIVE -> "Показания не могут быть отрицательными"
        ReadingValidationError.LOWER_THAN_PREVIOUS -> "Новые показания не могут быть меньше последних (${meter.lastReading?.let(::format) ?: "—"})"
        ReadingValidationError.IMPLAUSIBLY_LARGE -> "Проверьте введённое значение"
        null -> null
    }

    private fun mapError(e: Throwable): String = when (e) {
        is MissingOperationContextException -> "Сервис не предоставил данные, необходимые для передачи показаний. Обновите экран и попробуйте снова."
        is BackendOperationException -> e.message ?: "Сервер отклонил передачу показаний."
        is BackendCompatibilityException -> "Формат сервиса изменился. Требуется обновление приложения."
        is BackendHttpException -> "Сервис временно недоступен (код ${e.status})."
        is IOException -> "Нет подключения к сервису."
        else -> "Не удалось передать показания."
    }

    private fun ReadingsUiState.Content.selectedMeter(): GasMeter? = dashboard.meters.firstOrNull { it.operationKey == selectedMeterKey }
    private fun format(value: Double): String = if (value % 1.0 == 0.0) value.toLong().toString() else value.toString().replace('.', ',')
}
