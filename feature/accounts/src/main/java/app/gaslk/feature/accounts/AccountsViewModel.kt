package app.gaslk.feature.accounts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.model.AccountAttachRequest
import app.gaslk.core.model.AccountRef
import app.gaslk.core.network.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface AccountsUiState {
    data object Loading : AccountsUiState
    data class Content(
        val accounts: List<AccountRef>,
        val currentAccountNumber: String?,
        val busy: Boolean = false,
        val showAdd: Boolean = false,
        val newAccount: String = "",
        val newAddress: String = "",
        val verification: String = "",
        val validationError: String? = null,
        val pendingDelete: AccountRef? = null,
        val pendingPrimary: AccountRef? = null,
    ) : AccountsUiState
    data class Error(val message: String) : AccountsUiState
}

sealed interface AccountsEffect {
    data class Message(val text: String) : AccountsEffect
    data object SessionExpired : AccountsEffect
}

@HiltViewModel
class AccountsViewModel @Inject constructor(
    private val repository: DashboardRepository,
    private val accountGateway: AccountGateway,
    private val authGateway: AuthGateway,
) : ViewModel() {
    private val _state = MutableStateFlow<AccountsUiState>(AccountsUiState.Loading)
    val state = _state.asStateFlow()
    private val _effects = Channel<AccountsEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    init { load() }
    fun retry() = load()

    fun openAdd() = mutate { it.copy(showAdd = true, validationError = null) }
    fun closeAdd() = mutate { it.copy(showAdd = false, validationError = null) }
    fun updateAccount(value: String) = mutate { it.copy(newAccount = value.filter(Char::isDigit).take(12), validationError = null) }
    fun updateAddress(value: String) = mutate { it.copy(newAddress = value.take(180), validationError = null) }
    fun updateVerification(value: String) = mutate { it.copy(verification = value.take(64), validationError = null) }
    fun requestDelete(account: AccountRef) = mutate { it.copy(pendingDelete = account) }
    fun cancelDelete() = mutate { it.copy(pendingDelete = null) }
    fun requestPrimary(account: AccountRef) = mutate { it.copy(pendingPrimary = account) }
    fun cancelPrimary() = mutate { it.copy(pendingPrimary = null) }

    fun attach() {
        val state = _state.value as? AccountsUiState.Content ?: return
        val error = when {
            state.newAccount.length != 12 -> "Номер лицевого счёта должен содержать 12 цифр"
            state.newAddress.trim().length < 5 -> "Укажите адрес объекта"
            state.verification.trim().isEmpty() -> "Укажите номер прибора учёта или сумму предыдущей оплаты"
            else -> null
        }
        if (error != null) {
            _state.value = state.copy(validationError = error)
            return
        }
        execute("Не удалось добавить лицевой счёт") {
            accountGateway.attach(AccountAttachRequest(state.newAccount, state.newAddress.trim(), state.verification.trim())).message
        }
    }

    fun confirmDelete() {
        val state = _state.value as? AccountsUiState.Content ?: return
        val account = state.pendingDelete ?: return
        if (account.isPrimary) {
            _state.value = state.copy(pendingDelete = null)
            viewModelScope.launch { _effects.send(AccountsEffect.Message("Сначала назначьте другой лицевой счёт основным.")) }
            return
        }
        execute("Не удалось удалить лицевой счёт") { accountGateway.delete(account.number).message }
    }

    fun confirmPrimary() {
        val state = _state.value as? AccountsUiState.Content ?: return
        val account = state.pendingPrimary ?: return
        execute("Не удалось изменить основной лицевой счёт") { accountGateway.makePrimary(account.number).message }
    }

    private fun execute(fallback: String, block: suspend () -> String) {
        val state = _state.value as? AccountsUiState.Content ?: return
        if (state.busy) return
        _state.value = state.copy(busy = true, pendingDelete = null, pendingPrimary = null)
        viewModelScope.launch {
            try {
                val message = block()
                _effects.send(AccountsEffect.Message(message))
                reloadAfterOperation()
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (e is SessionExpiredException) {
                    authGateway.clearLocalSession()
                    _effects.send(AccountsEffect.SessionExpired)
                } else {
                    _state.value = state.copy(busy = false, pendingDelete = null, pendingPrimary = null)
                    _effects.send(AccountsEffect.Message(mapError(e, fallback)))
                }
            }
        }
    }

    private suspend fun reloadAfterOperation() {
        val data = repository.refreshNetwork(section = ProfileSection.ACCOUNTS).snapshot
        _state.value = AccountsUiState.Content(data.accounts, data.profile.accountNumber)
    }

    private fun load() = viewModelScope.launch {
        _state.value = AccountsUiState.Loading
        try {
            val data = repository.refreshNetwork(section = ProfileSection.ACCOUNTS).snapshot
            _state.value = AccountsUiState.Content(data.accounts, data.profile.accountNumber)
        } catch (e: Throwable) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            if (e is SessionExpiredException) {
                authGateway.clearLocalSession()
                _effects.send(AccountsEffect.SessionExpired)
            } else {
                _state.value = AccountsUiState.Error(mapError(e, "Не удалось загрузить лицевые счета"))
            }
        }
    }

    private fun mutate(block: (AccountsUiState.Content) -> AccountsUiState.Content) {
        val state = _state.value as? AccountsUiState.Content ?: return
        if (!state.busy) _state.value = block(state)
    }

    private fun mapError(error: Throwable, fallback: String): String = UserFacingErrorMapper.message(
        error = error,
        fallback = fallback,
        networkFallback = "Нет подключения к сервису. Изменения лицевых счетов не выполнены.",
        operationRejectedFallback = "Сервис не подтвердил изменение лицевого счёта.",
        compatibilityFallback = "Формат управления лицевыми счетами изменился. Требуется обновление приложения.",
        missingContextFallback = "Сервис не предоставил параметры управления лицевыми счетами. Обновите данные и повторите попытку.",
    )
}
