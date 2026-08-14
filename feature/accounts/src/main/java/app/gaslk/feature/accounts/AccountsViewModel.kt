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
import java.io.IOException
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
    fun updateAccount(v: String) = mutate { it.copy(newAccount = v.filter(Char::isDigit).take(12), validationError = null) }
    fun updateAddress(v: String) = mutate { it.copy(newAddress = v.take(180), validationError = null) }
    fun updateVerification(v: String) = mutate { it.copy(verification = v.take(64), validationError = null) }
    fun requestDelete(a: AccountRef) = mutate { it.copy(pendingDelete = a) }
    fun cancelDelete() = mutate { it.copy(pendingDelete = null) }
    fun requestPrimary(a: AccountRef) = mutate { it.copy(pendingPrimary = a) }
    fun cancelPrimary() = mutate { it.copy(pendingPrimary = null) }

    fun attach() {
        val s = _state.value as? AccountsUiState.Content ?: return
        val error = when {
            s.newAccount.length != 12 -> "Номер лицевого счёта должен содержать 12 цифр"
            s.newAddress.trim().length < 5 -> "Укажите адрес объекта"
            s.verification.trim().isEmpty() -> "Укажите номер прибора учёта или сумму предыдущей оплаты"
            else -> null
        }
        if (error != null) {
            _state.value = s.copy(validationError = error)
            return
        }
        execute("Не удалось добавить лицевой счёт") {
            accountGateway.attach(AccountAttachRequest(s.newAccount, s.newAddress.trim(), s.verification.trim())).message
        }
    }

    fun confirmDelete() {
        val s = _state.value as? AccountsUiState.Content ?: return
        val account = s.pendingDelete ?: return
        if (account.isPrimary) {
            _state.value = s.copy(pendingDelete = null)
            viewModelScope.launch { _effects.send(AccountsEffect.Message("Сначала назначьте другой лицевой счёт основным.")) }
            return
        }
        execute("Не удалось удалить лицевой счёт") { accountGateway.delete(account.number).message }
    }

    fun confirmPrimary() {
        val s = _state.value as? AccountsUiState.Content ?: return
        val account = s.pendingPrimary ?: return
        execute("Не удалось изменить основной лицевой счёт") { accountGateway.makePrimary(account.number).message }
    }

    private fun execute(fallback: String, block: suspend () -> String) {
        val s = _state.value as? AccountsUiState.Content ?: return
        if (s.busy) return
        _state.value = s.copy(busy = true, pendingDelete = null, pendingPrimary = null)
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
                    _state.value = s.copy(busy = false, pendingDelete = null, pendingPrimary = null)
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
            } else _state.value = AccountsUiState.Error(mapError(e, "Не удалось загрузить лицевые счета"))
        }
    }

    private fun mutate(block: (AccountsUiState.Content) -> AccountsUiState.Content) {
        val s = _state.value as? AccountsUiState.Content ?: return
        if (!s.busy) _state.value = block(s)
    }

    private fun mapError(e: Throwable, fallback: String): String = when (e) {
        is MissingOperationContextException -> "Сервис не предоставил параметры управления лицевыми счетами. Обновите данные."
        is BackendOperationException -> e.message ?: fallback
        is BackendCompatibilityException -> "Формат управления лицевыми счетами изменился. Требуется обновление приложения."
        is BackendHttpException -> "Сервис временно недоступен (код ${e.status})."
        is IOException -> "Нет подключения к сервису."
        else -> fallback
    }
}
