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
    private val reminderStore: ReminderSettingsStore,
    private val accountScope: AccountSelectionContext,
    tariffStore: app.gaslk.core.reminders.TariffStore,
) : ViewModel() {
    /** User-entered gas prices used to show the cost of the consumption. */
    val tariffs = tariffStore.periods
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

    /** Called when the tab becomes visible again; reloads stale data without blanking the screen. */
    fun onVisible() {
        val current = _state.value as? ReadingsUiState.Content ?: return
        if (loadJob?.isActive == true || current.submitting || current.pendingConfirmation != null) return
        if (current.offline || repository.needsRefresh(current.dashboard.fetchedAtEpochMillis)) {
            load(forceNetwork = true)
        }
    }

    fun selectMeter(operationKey: String) {
        val current = _state.value as? ReadingsUiState.Content ?: return
        if (current.dashboard.meters.none { it.operationKey == operationKey }) return
        _state.value = current.copy(selectedMeterKey = operationKey, draft = "", validationError = null, pendingConfirmation = null)
    }

    fun updateDraft(value: String) {
        val current = _state.value as? ReadingsUiState.Content ?: return
        _state.value = current.copy(draft = ReadingInput.sanitize(value), validationError = null)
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
        val value = ReadingInput.parse(current.draft)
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
                    _effects.send(ReadingsEffect.SessionExpired)
                } else {
                    val latest = _state.value as? ReadingsUiState.Content
                    val uncertain = MutationFailurePolicy.outcomeMayBeUnknown(e)
                    if (uncertain) repository.invalidate()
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
            // Home, analytics and equipment show the same meter; force them to reload on return.
            repository.invalidate()

            try {
                val snapshot = repository.refreshNetwork(section = ProfileSection.READINGS).snapshot
                val reflected = ReadingMutationVerifier.reflected(
                    snapshot = snapshot,
                    meterOperationKey = request.meterOperationKey,
                    submittedValue = request.newValue,
                    previousValue = request.previousValue,
                )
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
            val shown = _state.value as? ReadingsUiState.Content
            if (shown != null) {
                // Keep the visible data while live data is fetched; submission stays disabled
                // until the fresh page restores runtime operation context.
                _state.value = shown.copy(syncing = true, pendingConfirmation = null, validationError = null)
            } else {
                _state.value = ReadingsUiState.Loading
                if (!forceNetwork) {
                    repository.cached()?.let { cached ->
                        _state.value = ReadingsUiState.Content(
                            dashboard = cached.snapshot,
                            selectedMeterKey = cached.snapshot.meters.firstOrNull()?.operationKey.orEmpty(),
                            // Cached data has no live backend operation tokens: read-only until
                            // the request below completes.
                            offline = true,
                            syncing = true,
                        )
                    }
                }
            }
            try {
                val loaded = if (forceNetwork) repository.refreshNetwork(section = ProfileSection.READINGS)
                else repository.load(section = ProfileSection.READINGS)
                val data = loaded.snapshot
                markIfSubmittedThisMonth(data)
                val before = _state.value as? ReadingsUiState.Content
                val sameAccount = before?.dashboard?.profile?.accountNumber == data.profile.accountNumber
                val keepKey = before?.selectedMeterKey?.takeIf { key -> sameAccount && data.meters.any { it.operationKey == key } }
                _state.value = ReadingsUiState.Content(
                    dashboard = data,
                    selectedMeterKey = keepKey ?: data.meters.firstOrNull()?.operationKey.orEmpty(),
                    draft = if (keepKey != null) before?.draft.orEmpty() else "",
                    offline = loaded.source is DashboardSource.Cache,
                    syncing = false,
                    requiresRefreshBeforeSubmit = false,
                )
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (e is SessionExpiredException) {
                    _effects.send(ReadingsEffect.SessionExpired)
                } else {
                    val visible = _state.value as? ReadingsUiState.Content
                    if (visible != null) {
                        _state.value = visible.copy(syncing = false, offline = true)
                        _effects.send(ReadingsEffect.Message(mapLoadError(e)))
                    } else {
                        _state.value = ReadingsUiState.Error(mapLoadError(e))
                    }
                }
            }
        }
    }

    /**
     * Readings may also be sent from the website or the guest form. When the cabinet already
     * lists a reading dated this month, the monthly reminder is no longer needed.
     */
    private fun markIfSubmittedThisMonth(data: DashboardSnapshot) {
        val month = java.time.YearMonth.now()
        if (data.readings.any { it.date?.let(java.time.YearMonth::from) == month }) {
            reminderStore.markSubmitted(data.profile.accountNumber)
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
    private fun format(value: Double): String = ReadingInput.format(value)
}
