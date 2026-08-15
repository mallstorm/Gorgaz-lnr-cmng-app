package app.gaslk.feature.payments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.model.Balance
import app.gaslk.core.model.PaymentMethod
import app.gaslk.core.model.PaymentRequest
import app.gaslk.core.network.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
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
    private val authGateway: AuthGateway,
) : ViewModel() {
    private val _state = MutableStateFlow<PaymentsUiState>(PaymentsUiState.Loading)
    val state = _state.asStateFlow()
    private val _effects = Channel<PaymentsEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    init { load() }
    fun retry() = load()

    fun updateAmount(value: String) {
        val state = _state.value as? PaymentsUiState.Content ?: return
        val filtered = value.filter { it.isDigit() || it == ',' || it == '.' }.take(12)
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
        val error = when {
            amount == null -> "Введите сумму оплаты"
            amount <= 0.0 -> "Сумма должна быть больше нуля"
            amount > 5_000_000.0 -> "Проверьте сумму оплаты"
            else -> null
        }
        if (error != null) {
            _state.value = state.copy(validationError = error)
            return
        }
        _state.value = state.copy(creating = true, validationError = null)
        viewModelScope.launch {
            try {
                val fresh = repository.refreshNetwork().snapshot
                val baseline = fresh.balance.headline?.rubles
                val link = paymentGateway.createPayment(PaymentRequest(amount!!, state.method))
                _state.value = state.copy(
                    balance = fresh.balance,
                    accountNumber = fresh.profile.accountNumber,
                    creating = false,
                    paymentLaunched = true,
                    baselineBalance = baseline,
                    verificationStatus = PaymentVerificationStatus.AWAITING_RETURN,
                )
                _effects.send(PaymentsEffect.OpenPayment(link.url))
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (e is SessionExpiredException) {
                    authGateway.clearLocalSession()
                    _effects.send(PaymentsEffect.SessionExpired)
                } else {
                    _state.value = state.copy(creating = false)
                    _effects.send(PaymentsEffect.Message(mapPaymentCreationError(e)))
                }
            }
        }
    }

    fun onReturnedFromPayment() {
        val state = _state.value as? PaymentsUiState.Content ?: return
        if (!state.paymentLaunched || state.verificationInProgress) return
        _state.value = state.copy(paymentLaunched = false, verificationInProgress = true)
        verifyBalance(state.copy(paymentLaunched = false, verificationInProgress = true))
    }

    fun verifyAgain() {
        val state = _state.value as? PaymentsUiState.Content ?: return
        if (state.verificationInProgress || state.verificationStatus == PaymentVerificationStatus.NONE) return
        _state.value = state.copy(paymentLaunched = false, verificationInProgress = true)
        verifyBalance(state.copy(paymentLaunched = false, verificationInProgress = true))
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
                authGateway.clearLocalSession()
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

    private fun load() = viewModelScope.launch {
        _state.value = PaymentsUiState.Loading
        try {
            val data = repository.refreshNetwork().snapshot
            val suggested = if (data.balance.headlineKind == app.gaslk.core.model.BalanceKind.DEBT) {
                data.balance.headline?.rubles?.takeIf { it > 0.0 }?.let { String.format(java.util.Locale.US, "%.2f", it) }.orEmpty()
            } else ""
            _state.value = PaymentsUiState.Content(data.balance, data.profile.accountNumber, suggested)
        } catch (e: Throwable) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            if (e is SessionExpiredException) {
                authGateway.clearLocalSession()
                _effects.send(PaymentsEffect.SessionExpired)
            } else {
                _state.value = PaymentsUiState.Error(mapLoadError(e))
            }
        }
    }

    private fun mapPaymentCreationError(error: Throwable): String = UserFacingErrorMapper.message(
        error = error,
        fallback = "Не удалось получить подтверждённую ссылку на оплату.",
        networkFallback = "Связь прервалась при создании платежа. Платёжная ссылка не получена, а результат запроса неизвестен; обновите баланс перед новой попыткой.",
        operationRejectedFallback = "Платёжный сервис не подтвердил создание платежа. Повторите попытку позже.",
        compatibilityFallback = "Платёжный протокол или ссылка сервиса не прошли проверку безопасности. Требуется обновление приложения.",
        missingContextFallback = "Сервис не предоставил параметры создания платежа. Обновите данные и попробуйте снова.",
    )

    private fun mapLoadError(error: Throwable): String = UserFacingErrorMapper.message(
        error = error,
        fallback = "Не удалось загрузить данные для оплаты.",
        networkFallback = "Нет подключения к сервису. Оплата доступна только после получения свежего баланса.",
        compatibilityFallback = "Формат платёжного раздела изменился. Требуется обновление приложения.",
    )
}
