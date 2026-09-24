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
import kotlinx.coroutines.Job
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
        val syncing: Boolean = false,
        val requiresRefreshBeforeSubmit: Boolean = false,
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
    private val accountScope: AccountSelectionContext,
) : ViewModel() {
    private val _state = MutableStateFlow<ReadingsUiState>(ReadingsUiState.Loading)
    val state = _state.asStateFlow()
    private val _effects = Channel<ReadingsEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()
    private var loadJob: Job? = null

    init {
        load()
        viewModelScope.launch {
            accountScope.selection
                .drop(1)
                .distinctUntilChanged()
                .collect { selected ->
                    val displayedAccount = (_state.value as? ReadingsUiState.Content)
                        ?.dashboard?.profile?.accountNumber
                    if (
                        !selected.accountNumber.isNullOrBlank() &&
                        selected.accountNumber != displayedAccount
                    ) {
                        // Navigation keeps this ViewModel alive. A home-screen account switch must
                        // therefore invalidate the retained readings snapshot and operation tokens.
                        load(forceNetwork = true)
                    }
                }
        }
    }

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
        if (current.requiresRefreshBeforeSubmit) {
            viewModelScope.launch {
                _effects.send(ReadingsEffect.Message("Предыдущая отправка завершилась с неопределённым результатом. Сначала обновите данные, чтобы исключить повторную передачу."))
            }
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
            pendingConfirmation = ReadingSubmission(meter.operationKey, meter.lastReading, value!!, current.dashboard.profile.accountNumber),
        )
    }

    fun dismissConfirmation() {
        val current = _state.value as? ReadingsUiState.Content ?: return
        _state.value = current.copy(pendingConfirmation = null)
    }

    fun confirmSubmit() {
        val current = _state.value as? ReadingsUiState.Content ?: return
        if (current.offline || current.requiresRefreshBeforeSubmit) return
        val request = current.pendingConfirmation ?: return
        if (request.accountNumber.isNullOrBlank() || accountScope.currentAccountNumber() != request.accountNumber) {
            _state.value = current.copy(pendingConfirmation = null, requiresRefreshBeforeSubmit = true)
            return
        }
        if (current.submitting) return
        _state.value = current.copy(submitting = true, pendingConfirmation = null)

        viewModelScope.launch {
            try {
                readingGateway.submit(request)
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (e is SessionExpiredException) {
                    authGateway.clearLocalSession()
                    _effects.send(ReadingsEffect.SessionExpired)
                } else {
                    val latest = _state.value as? ReadingsUiState.Content
                    val uncertain = e is IOException || e is BackendCompatibilityException
                    if (latest != null) {
                        _state.value = latest.copy(
                            submitting = false,
                            requiresRefreshBeforeSubmit = uncertain,
                        )
                    }
                    _effects.send(ReadingsEffect.Message(mapSubmitError(e)))
                }
                return@launch
            }

            // response.php gave an explicit positive acknowledgement. From this point we never tell
            // the user that the submit failed merely because the follow-up refresh failed.
            reminderStore.markSubmitted(current.dashboard.profile.accountNumber)

            try {
                val snapshot = repository.refreshNetwork(section = ProfileSection.READINGS).snapshot
                val reflected = ReadingMutationVerifier.reflected(snapshot, request.meterOperationKey, request.newValue)
                val selected = snapshot.meters.firstOrNull { it.operationKey == request.meterOperationKey }?.operationKey
                    ?: snapshot.meters.firstOrNull()?.operationKey.orEmpty()
                _state.value = ReadingsUiState.Content(snapshot, selected, draft = "", offline = false)
                _effects.send(
                    ReadingsEffect.Message(
                        if (reflected) {
                            "Показания приняты сервером и подтверждены обновлёнными данными."
                        } else {
                            "Сервер подтвердил приём показаний, но история ещё не обновилась. Не отправляйте то же значение повторно; проверьте данные позже."
                        },
                    ),
                )
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (e is SessionExpiredException) {
                    authGateway.clearLocalSession()
                    _effects.send(ReadingsEffect.SessionExpired)
                } else {
                    _state.value = current.copy(
                        draft = "",
                        submitting = false,
                        pendingConfirmation = null,
                        requiresRefreshBeforeSubmit = true,
                    )
                    _effects.send(
                        ReadingsEffect.Message(
                            "Сервер подтвердил приём показаний, но обновить историю сейчас не удалось. Повторная отправка заблокирована до обновления данных.",
                        ),
                    )
                }
            }
        }
    }

    private fun load(forceNetwork: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.value = ReadingsUiState.Loading
            if (!forceNetwork) {
                repository.cached()?.let { cached ->
                    val data = cached.snapshot
                    val first = data.meters.firstOrNull()?.operationKey.orEmpty()
                    // Cached data has no live backend operation tokens, so it must remain
                    // read-only until the background refresh completes.
                    _state.value = ReadingsUiState.Content(
                        dashboard = data,
                        selectedMeterKey = first,
                        // The cached page has no live operation context yet.  It is not an
                        // offline failure though: the request below is already restoring it.
                        offline = true,
                        syncing = true,
                    )
                }
            }
            try {
            val loaded = if (forceNetwork) repository.refreshNetwork(section = ProfileSection.READINGS)
            else repository.load(section = ProfileSection.READINGS)
            val data = loaded.snapshot
            val first = data.meters.firstOrNull()?.operationKey.orEmpty()
            _state.value = ReadingsUiState.Content(
                dashboard = data,
                selectedMeterKey = first,
                offline = loaded.source is DashboardSource.Cache,
                syncing = false,
            )
        } catch (e: Throwable) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            if (e is SessionExpiredException) {
                authGateway.clearLocalSession()
                _effects.send(ReadingsEffect.SessionExpired)
                } else {
                    _state.value = ReadingsUiState.Error(mapLoadError(e))
                }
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

    private fun mapSubmitError(error: Throwable): String = UserFacingErrorMapper.message(
        error = error,
        fallback = "Не удалось подтвердить передачу показаний.",
        networkFallback = "Связь прервалась во время отправки. Результат неизвестен; повторная отправка заблокирована до обновления истории.",
        operationRejectedFallback = "Сервис отклонил показания. Проверьте введённое значение и состояние счётчика.",
        compatibilityFallback = "Сервис не вернул ожидаемое подтверждение передачи показаний. Повторная отправка заблокирована до проверки истории или обновления приложения.",
        missingContextFallback = "Сервис не предоставил параметры передачи показаний. Обновите экран и попробуйте снова.",
    )

    private fun mapLoadError(error: Throwable): String = UserFacingErrorMapper.message(
        error = error,
        fallback = "Не удалось загрузить показания.",
        networkFallback = "Нет подключения к сервису и нет доступной сохранённой истории показаний.",
        compatibilityFallback = "Формат раздела показаний изменился. Требуется обновление приложения.",
    )

    private fun ReadingsUiState.Content.selectedMeter(): GasMeter? = dashboard.meters.firstOrNull { it.operationKey == selectedMeterKey }
    private fun format(value: Double): String = if (value % 1.0 == 0.0) value.toLong().toString() else value.toString().replace('.', ',')
}
