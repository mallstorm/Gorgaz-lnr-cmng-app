package app.gaslk.feature.payments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.model.Balance
import app.gaslk.core.model.BalanceKind
import app.gaslk.core.model.PaymentMethod
import app.gaslk.core.model.PaymentRequest
import app.gaslk.core.network.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

enum class PaymentVerificationStatus { NONE, AWAITING_RETURN, BALANCE_CHANGED, NOT_CONFIRMED, CHECK_FAILED }

sealed interface PaymentsUiState {
    data object Loading : PaymentsUiState
    data class Content(
        val balance: Balance,
        val accountNumber: String?,
        val amount: String,
        val method: PaymentMethod = PaymentMethod.QR,
        val creating: Boolean = false,
        val verificationInProgress: Boolean = false,
        val validationError: String? = null,
        val paymentLaunched: Boolean = false,
        val verificationStatus: PaymentVerificationStatus = PaymentVerificationStatus.NONE,
        val baselineBalance: Double? = null,
        val fetchedAtEpochMillis: Long = 0L,
    ) : PaymentsUiState {
        val hasUnresolvedAttempt: Boolean
            get() = verificationStatus == PaymentVerificationStatus.AWAITING_RETURN ||
                verificationStatus == PaymentVerificationStatus.NOT_CONFIRMED ||
                verificationStatus == PaymentVerificationStatus.CHECK_FAILED
    }
    data class Error(val message: String) : PaymentsUiState
}

sealed interface PaymentsEffect {
    data class OpenPayment(val url: String) : PaymentsEffect
    data class Message(val text: String) : PaymentsEffect
    data object SessionExpired : PaymentsEffect
}

@HiltViewModel
class PaymentsViewModel @Inject constructor(
    private val repository: DashboardRepository,
    private val paymentGateway: PaymentGateway,
    private val accountScope: AccountSelectionContext,
) : ViewModel() {
    private val _state = MutableStateFlow<PaymentsUiState>(PaymentsUiState.Loading)
    val state = _state.asStateFlow()
    private val _effects = Channel<PaymentsEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()
    private var loadJob: Job? = null

    init {
        load()
        viewModelScope.launch {
            accountScope.selection.drop(1).distinctUntilChanged().collect { selected ->
                val displayed = (_state.value as? PaymentsUiState.Content)?.accountNumber ?: return@collect
                if (!selected.accountNumber.isNullOrBlank() && selected.accountNumber != displayed) load()
            }
        }
    }
    fun retry() = load()

    /** Re-entering the screen refreshes the balance, unless an attempt is being verified. */
    fun onVisible() {
        val state = _state.value as? PaymentsUiState.Content ?: return
        if (loadJob?.isActive == true || state.creating || state.verificationInProgress) return
        if (state.paymentLaunched || state.hasUnresolvedAttempt) return
        if (repository.needsRefresh(state.fetchedAtEpochMillis)) load(keepAmount = true)
    }

    /** The banking app or browser could not be opened: no payment page was shown. */
    fun onPaymentLaunchFailed() {
        val state = _state.value as? PaymentsUiState.Content ?: return
        if (!state.paymentLaunched) return
        _state.value = state.copy(paymentLaunched = false)
        viewModelScope.launch {
            _effects.send(
                PaymentsEffect.Message(
                    "Не удалось открыть платёжную страницу: на устройстве нет подходящего браузера или банковского приложения. Ссылка создана; проверьте баланс перед новой попыткой.",
                ),
            )
        }
    }

    fun updateAmount(value: String) {
        val state = _state.value as? PaymentsUiState.Content ?: return
        val filtered = buildString {
            var separator = false
            var fraction = 0
            value.forEach { ch ->
                when {
                    ch.isDigit() && !separator && length < 9 -> append(ch)
                    ch.isDigit() && separator && fraction < 2 -> { append(ch); fraction++ }
                    (ch == ',' || ch == '.') && !separator -> { if (isEmpty()) append('0'); append(','); separator = true }
                }
            }
        }
        _state.value = state.copy(amount = filtered, validationError = null)
    }

    fun selectMethod(method: PaymentMethod) {
        val state = _state.value as? PaymentsUiState.Content ?: return
        if (!state.hasUnresolvedAttempt && !state.creating && !state.verificationInProgress) {
            _state.value = state.copy(method = method)
        }
    }

    fun createPayment() {
        val state = _state.value as? PaymentsUiState.Content ?: return
        if (state.creating || state.verificationInProgress) return
        if (state.hasUnresolvedAttempt) {
            viewModelScope.launch {
                _effects.send(PaymentsEffect.Message("Сначала проверьте предыдущую попытку оплаты или явно закройте её перед созданием новой."))
            }
            return
        }

        val amount = state.amount.replace(',', '.').toDoubleOrNull()
        val validation = when {
            amount == null -> "Введите сумму оплаты"
            amount <= 0.0 -> "Сумма должна быть больше нуля"
            amount > 5_000_000.0 -> "Проверьте сумму оплаты"
            java.math.BigDecimal.valueOf(amount).stripTrailingZeros().scale() > 2 -> "Укажите сумму с точностью до копеек"
            else -> null
        }
        if (validation != null) {
            _state.value = state.copy(validationError = validation)
            return
        }
        _state.value = state.copy(creating = true, validationError = null)

        viewModelScope.launch {
            // Phase 1 is a read only. If it fails, no payment creation request has been sent.
            val fresh = try {
                repository.refreshNetwork().snapshot
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (e is SessionExpiredException) {
                    _effects.send(PaymentsEffect.SessionExpired)
                } else {
                    _state.value = state.copy(creating = false)
                    _effects.send(PaymentsEffect.Message(mapPreparationError(e)))
                }
                return@launch
            }

            val baseline = fresh.balance.headline?.rubles
            val prepared = state.copy(
                balance = fresh.balance,
                accountNumber = fresh.profile.accountNumber,
                creating = true,
                baselineBalance = baseline,
                fetchedAtEpochMillis = fresh.fetchedAtEpochMillis,
            )
            _state.value = prepared

            // Phase 2 mutates server state. Network/5xx/compatibility failure after this point can be
            // ambiguous, so a new payment is blocked until the user verifies or explicitly closes it.
            try {
                val link = paymentGateway.createPayment(PaymentRequest(amount!!, state.method, prepared.accountNumber))
                repository.invalidate()
                _state.value = prepared.copy(
                    creating = false,
                    paymentLaunched = true,
                    verificationStatus = PaymentVerificationStatus.AWAITING_RETURN,
                )
                _effects.send(PaymentsEffect.OpenPayment(link.url))
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (e is SessionExpiredException) {
                    _effects.send(PaymentsEffect.SessionExpired)
                } else {
                    val uncertain = isUncertainCreation(e)
                    if (uncertain) repository.invalidate()
                    _state.value = prepared.copy(
                        creating = false,
                        paymentLaunched = false,
                        verificationStatus = if (uncertain) PaymentVerificationStatus.CHECK_FAILED else PaymentVerificationStatus.NONE,
                        baselineBalance = if (uncertain) baseline else null,
                    )
                    _effects.send(PaymentsEffect.Message(mapPaymentCreationError(e, uncertain)))
                }
            }
        }
    }

    fun onReturnedFromPayment() {
        val state = _state.value as? PaymentsUiState.Content ?: return
        if (!state.paymentLaunched || state.verificationInProgress) return
        val source = state.copy(paymentLaunched = false, verificationInProgress = true)
        _state.value = source
        verifyBalance(source)
    }

    fun verifyAgain() {
        val state = _state.value as? PaymentsUiState.Content ?: return
        if (state.verificationInProgress || state.verificationStatus == PaymentVerificationStatus.NONE) return
        val source = state.copy(paymentLaunched = false, verificationInProgress = true)
        _state.value = source
        verifyBalance(source)
    }

    /** Called only after an explicit user confirmation in UI. */
    fun abandonUnresolvedAttempt() {
        val state = _state.value as? PaymentsUiState.Content ?: return
        if (state.creating || state.verificationInProgress) return
        _state.value = state.copy(
            paymentLaunched = false,
            verificationStatus = PaymentVerificationStatus.NONE,
            baselineBalance = null,
        )
    }

    private fun verifyBalance(source: PaymentsUiState.Content) = viewModelScope.launch {
        try {
            val data = repository.refreshNetwork().snapshot
            val baseline = source.baselineBalance
            val current = data.balance.headline?.rubles
            val changed = baseline != null && current != null && kotlin.math.abs(current - baseline) >= 0.01
            _state.value = source.copy(
                balance = data.balance,
                accountNumber = data.profile.accountNumber,
                fetchedAtEpochMillis = data.fetchedAtEpochMillis,
                verificationInProgress = false,
                verificationStatus = if (changed) PaymentVerificationStatus.BALANCE_CHANGED else PaymentVerificationStatus.NOT_CONFIRMED,
            )
            _effects.send(
                PaymentsEffect.Message(
                    if (changed) "Баланс личного кабинета изменился. Это подтверждает обновление данных, но не заменяет банковский чек."
                    else "Изменение баланса пока не подтверждено. Не создавайте второй платёж, пока не проверите предыдущую попытку.",
                ),
            )
        } catch (e: Throwable) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            if (e is SessionExpiredException) {
                _effects.send(PaymentsEffect.SessionExpired)
            } else {
                _state.value = source.copy(
                    verificationInProgress = false,
                    verificationStatus = PaymentVerificationStatus.CHECK_FAILED,
                )
                _effects.send(
                    PaymentsEffect.Message(
                        "Не удалось перепроверить баланс. Статус предыдущей оплаты неизвестен; не создавайте новый платёж, пока не проверите состояние позже.",
                    ),
                )
            }
        }
    }

    private fun load(keepAmount: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val shown = _state.value as? PaymentsUiState.Content
            if (shown == null) _state.value = PaymentsUiState.Loading
            else _state.value = shown.copy(verificationInProgress = false)
            try {
                val data = repository.refreshNetwork().snapshot
                val suggested = if (data.balance.headlineKind == BalanceKind.DEBT) {
                    data.balance.headline?.rubles?.takeIf { it > 0.0 }
                        ?.let { java.math.BigDecimal.valueOf(it).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString().replace('.', ',') }
                        .orEmpty()
                } else ""
                val amount = if (keepAmount && shown != null && shown.accountNumber == data.profile.accountNumber) {
                    shown.amount
                } else suggested
                _state.value = PaymentsUiState.Content(
                    balance = data.balance,
                    accountNumber = data.profile.accountNumber,
                    amount = amount,
                    method = shown?.method ?: PaymentMethod.QR,
                    fetchedAtEpochMillis = data.fetchedAtEpochMillis,
                )
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (e is SessionExpiredException) {
                    _effects.send(PaymentsEffect.SessionExpired)
                } else if (shown != null) {
                    _state.value = shown
                    _effects.send(PaymentsEffect.Message(mapLoadError(e)))
                } else {
                    _state.value = PaymentsUiState.Error(mapLoadError(e))
                }
            }
        }
    }

    private fun isUncertainCreation(error: Throwable): Boolean = error is IOException ||
        error is BackendCompatibilityException ||
        (error is BackendHttpException && error.status >= 500)

    private fun mapPreparationError(error: Throwable): String = UserFacingErrorMapper.message(
        error = error,
        fallback = "Не удалось обновить данные перед оплатой.",
        networkFallback = "Нет подключения к сервису. Запрос на создание платежа не отправлялся.",
        compatibilityFallback = "Не удалось получить актуальные параметры оплаты. Запрос на создание платежа не отправлялся.",
    )

    private fun mapPaymentCreationError(error: Throwable, uncertain: Boolean): String {
        if (uncertain) {
            return "Запрос на создание платежа был отправлен, но подтверждённая ссылка не получена. Результат неизвестен; новая оплата заблокирована до проверки баланса или явного закрытия попытки."
        }
        (error as? app.gaslk.core.network.BackendOperationException)?.message
            ?.takeIf { it.isNotBlank() && it != "Сервис не вернул ссылку для оплаты" }
            ?.let { return "Платёжный сервис отклонил создание платежа: $it" }
        return UserFacingErrorMapper.message(
            error = error,
            fallback = "Не удалось получить подтверждённую ссылку на оплату.",
            networkFallback = "Не удалось получить платёжную ссылку.",
            operationRejectedFallback = "Платёжный сервис отклонил создание платежа.",
            compatibilityFallback = "Платёжный протокол или ссылка сервиса не прошли проверку безопасности. Требуется обновление приложения.",
            missingContextFallback = "Сервис не предоставил параметры создания платежа. Обновите данные и попробуйте снова.",
        )
    }

    private fun mapLoadError(error: Throwable): String = UserFacingErrorMapper.message(
        error = error,
        fallback = "Не удалось загрузить данные для оплаты.",
        networkFallback = "Нет подключения к сервису. Оплата доступна только после получения свежего баланса.",
        compatibilityFallback = "Формат платёжного раздела изменился. Требуется обновление приложения.",
    )
}
