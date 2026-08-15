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
        val validationError: String? = null,
        val paymentLaunched: Boolean = false,
        val verificationStatus: PaymentVerificationStatus = PaymentVerificationStatus.NONE,
        val baselineBalance: Double? = null,
    ) : PaymentsUiState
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
        _state.value = state.copy(amount = filtered, validationError = null, verificationStatus = PaymentVerificationStatus.NONE)
    }

    fun selectMethod(method: PaymentMethod) {
        val state = _state.value as? PaymentsUiState.Content ?: return
        _state.value = state.copy(method = method)
    }

    fun createPayment() {
        val state = _state.value as? PaymentsUiState.Content ?: return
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
        _state.value = state.copy(creating = true, validationError = null, verificationStatus = PaymentVerificationStatus.NONE)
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
                    _effects.send(PaymentsEffect.Message(mapPaymentError(e)))
                }
            }
        }
    }

    fun onReturnedFromPayment() {
        val state = _state.value as? PaymentsUiState.Content ?: return
        if (!state.paymentLaunched) return
        viewModelScope.launch {
            try {
                val data = repository.refreshNetwork().snapshot
                val baseline = state.baselineBalance
                val current = data.balance.headline?.rubles
                val changed = baseline != null && current != null && kotlin.math.abs(current - baseline) >= 0.01
                _state.value = state.copy(
                    balance = data.balance,
                    accountNumber = data.profile.accountNumber,
                    paymentLaunched = false,
                    verificationStatus = if (changed) PaymentVerificationStatus.BALANCE_CHANGED else PaymentVerificationStatus.NOT_CONFIRMED,
                )
                _effects.send(
                    PaymentsEffect.Message(
                        if (changed) "Баланс на сервере изменился. Данные обновлены."
                        else "Возврат из платёжного сервиса получен, но изменение баланса пока не подтверждено сервером.",
                    ),
                )
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (e is SessionExpiredException) {
                    authGateway.clearLocalSession()
                    _effects.send(PaymentsEffect.SessionExpired)
                } else {
                    _state.value = state.copy(paymentLaunched = false, verificationStatus = PaymentVerificationStatus.CHECK_FAILED)
                    _effects.send(PaymentsEffect.Message("Не удалось перепроверить баланс. Это не означает, что платёж не выполнен; обновите данные позже."))
                }
            }
        }
    }

    fun verifyAgain() {
        val state = _state.value as? PaymentsUiState.Content ?: return
        _state.value = state.copy(paymentLaunched = true)
        onReturnedFromPayment()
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
                _state.value = PaymentsUiState.Error(mapPaymentError(e))
            }
        }
    }

    private fun mapPaymentError(error: Throwable): String = UserFacingErrorMapper.message(
        error = error,
        fallback = "Не удалось создать платёж.",
        networkFallback = "Нет подключения к сервису. Платёж не был создан.",
        operationRejectedFallback = "Платёжный сервис не подтвердил создание платежа. Повторите попытку позже.",
        compatibilityFallback = "Платёжный протокол сервиса изменился. Требуется обновление приложения.",
        missingContextFallback = "Сервис не предоставил параметры создания платежа. Обновите данные и попробуйте снова.",
    )
}
