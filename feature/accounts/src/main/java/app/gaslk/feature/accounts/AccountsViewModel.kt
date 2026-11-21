package app.gaslk.feature.accounts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.model.AccountAttachRequest
import app.gaslk.core.model.AccountOperationResult
import app.gaslk.core.model.AccountRef
import app.gaslk.core.model.AccountVerificationType
import app.gaslk.core.model.DashboardSnapshot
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
        val requiresRefreshBeforeMutation: Boolean = false,
        val showAdd: Boolean = false,
        val newAccount: String = "",
        val newAddress: String = "",
        val verification: String = "",
        val verificationType: AccountVerificationType = AccountVerificationType.METER,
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
    fun updateVerification(value: String) = mutate { state ->
        val cleaned = if (state.verificationType == AccountVerificationType.AMOUNT) {
            value.filter { it.isDigit() || it == ',' || it == '.' }.take(12)
        } else {
            value.filter { it.isLetterOrDigit() || it == '-' }.take(32)
        }
        state.copy(verification = cleaned, validationError = null)
    }
    fun selectVerificationType(type: AccountVerificationType) = mutate {
        it.copy(verificationType = type, verification = "", validationError = null)
    }
    fun requestDelete(account: AccountRef) = mutate { it.copy(pendingDelete = account) }
    fun cancelDelete() = mutate { it.copy(pendingDelete = null) }
    fun requestPrimary(account: AccountRef) = mutate { it.copy(pendingPrimary = account) }
    fun cancelPrimary() = mutate { it.copy(pendingPrimary = null) }

    fun attach() {
        val state = _state.value as? AccountsUiState.Content ?: return
        if (!mutationAllowed(state)) return
        val error = when {
            state.newAccount.length != 12 -> "Номер лицевого счёта должен содержать 12 цифр"
            state.newAddress.trim().length < 5 -> "Укажите адрес объекта"
            state.verification.trim().isEmpty() -> if (state.verificationType == AccountVerificationType.AMOUNT) {
                "Укажите сумму одной из предыдущих оплат"
            } else {
                "Укажите заводской номер прибора учёта"
            }
            state.verificationType == AccountVerificationType.AMOUNT &&
                !state.verification.trim().matches(Regex("\\d{1,9}(?:[.,]\\d{1,2})?")) -> "Сумма должна быть указана в рублях, например 1250,50"
            else -> null
        }
        if (error != null) {
            _state.value = state.copy(validationError = error)
            return
        }
        val target = state.newAccount
        executeVerified(
            fallback = "Не удалось добавить лицевой счёт",
            operation = {
                accountGateway.attach(
                    AccountAttachRequest(target, state.newAddress.trim(), state.verification.trim(), state.verificationType),
                )
            },
            verify = { AccountMutationVerifier.attached(it.accounts, target) },
            confirmedMessage = "Лицевой счёт добавлен и появился в списке объектов.",
            pendingMessage = "Запрос отправлен, но новый лицевой счёт пока не появился в списке. Повторное изменение заблокировано до обновления списка.",
        )
    }

    fun confirmDelete() {
        val state = _state.value as? AccountsUiState.Content ?: return
        if (!mutationAllowed(state)) return
        val account = state.pendingDelete ?: return
        if (account.isPrimary) {
            _state.value = state.copy(pendingDelete = null)
            viewModelScope.launch { _effects.send(AccountsEffect.Message("Сначала назначьте другой лицевой счёт основным.")) }
            return
        }
        executeVerified(
            fallback = "Не удалось удалить лицевой счёт",
            operation = { accountGateway.delete(account.number) },
            verify = { AccountMutationVerifier.deleted(it.accounts, account.number) },
            confirmedMessage = "Лицевой счёт удалён и больше не отображается в списке объектов.",
            pendingMessage = "Запрос на удаление отправлен, но лицевой счёт пока остаётся в списке. Повторное изменение заблокировано до обновления.",
        )
    }

    fun confirmPrimary() {
        val state = _state.value as? AccountsUiState.Content ?: return
        if (!mutationAllowed(state)) return
        val account = state.pendingPrimary ?: return
        executeVerified(
            fallback = "Не удалось изменить основной лицевой счёт",
            operation = { accountGateway.makePrimary(account.number) },
            verify = { AccountMutationVerifier.primary(it.accounts, account.number) },
            confirmedMessage = "Основной лицевой счёт изменён и подтверждён обновлённым списком.",
            pendingMessage = "Сервер принял запрос, но новый основной лицевой счёт пока не отражён в списке. Повторное изменение заблокировано до обновления.",
        )
    }

    private fun mutationAllowed(state: AccountsUiState.Content): Boolean {
        if (!state.requiresRefreshBeforeMutation) return true
        viewModelScope.launch {
            _effects.send(
                AccountsEffect.Message(
                    "Результат предыдущего изменения нужно проверить. Сначала обновите список объектов, чтобы не повторить операцию.",
                ),
            )
        }
        return false
    }

    private fun executeVerified(
        fallback: String,
        operation: suspend () -> AccountOperationResult,
        verify: (DashboardSnapshot) -> Boolean,
        confirmedMessage: String,
        pendingMessage: String,
    ) {
        val initial = _state.value as? AccountsUiState.Content ?: return
        if (initial.busy || initial.requiresRefreshBeforeMutation) return
        _state.value = initial.copy(busy = true, pendingDelete = null, pendingPrimary = null)
        viewModelScope.launch {
            val serverResult = try {
                operation().also { repository.invalidate() }
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (e is SessionExpiredException) {
                    _effects.send(AccountsEffect.SessionExpired)
                } else {
                    val uncertain = MutationFailurePolicy.outcomeMayBeUnknown(e)
                    if (uncertain) repository.invalidate()
                    _state.value = initial.copy(
                        busy = false,
                        requiresRefreshBeforeMutation = uncertain,
                        pendingDelete = null,
                        pendingPrimary = null,
                    )
                    _effects.send(AccountsEffect.Message(mapMutationError(e, fallback, uncertain)))
                }
                return@launch
            }

            try {
                val snapshot = repository.refreshNetwork(section = ProfileSection.ACCOUNTS).snapshot
                val confirmed = verify(snapshot)
                _state.value = AccountsUiState.Content(
                    accounts = snapshot.accounts,
                    currentAccountNumber = snapshot.profile.accountNumber,
                    requiresRefreshBeforeMutation = !confirmed,
                )
                _effects.send(AccountsEffect.Message(if (confirmed) confirmedMessage else pendingMessage))
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (e is SessionExpiredException) {
                    _effects.send(AccountsEffect.SessionExpired)
                } else {
                    _state.value = initial.copy(
                        busy = false,
                        requiresRefreshBeforeMutation = true,
                        pendingDelete = null,
                        pendingPrimary = null,
                    )
                    _effects.send(
                        AccountsEffect.Message(
                            if (serverResult.success) {
                                "Сервер подтвердил запрос, но перепроверить список объектов не удалось. Повторные изменения заблокированы до обновления списка."
                            } else {
                                "Запрос был отправлен серверу, но его результат не удалось подтвердить. Повторные изменения заблокированы до обновления списка."
                            },
                        ),
                    )
                }
            }
        }
    }

    private fun load() = viewModelScope.launch {
        _state.value = AccountsUiState.Loading
        try {
            val data = repository.refreshNetwork(section = ProfileSection.ACCOUNTS).snapshot
            _state.value = AccountsUiState.Content(
                accounts = data.accounts,
                currentAccountNumber = data.profile.accountNumber,
                requiresRefreshBeforeMutation = false,
            )
        } catch (e: Throwable) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            if (e is SessionExpiredException) {
                _effects.send(AccountsEffect.SessionExpired)
            } else {
                _state.value = AccountsUiState.Error(mapLoadError(e))
            }
        }
    }

    private fun mutate(block: (AccountsUiState.Content) -> AccountsUiState.Content) {
        val state = _state.value as? AccountsUiState.Content ?: return
        if (!state.busy && !state.requiresRefreshBeforeMutation) _state.value = block(state)
    }

    private fun mapMutationError(error: Throwable, fallback: String, uncertain: Boolean): String {
        if (uncertain) {
            return "Связь или формат ответа нарушились после отправки запроса. Результат неизвестен; повторные изменения заблокированы до обновления списка объектов."
        }
        return UserFacingErrorMapper.message(
            error = error,
            fallback = fallback,
            networkFallback = "Не удалось связаться с сервисом.",
            operationRejectedFallback = "Сервис отклонил изменение лицевого счёта. Данные не были подтверждены сервером.",
            compatibilityFallback = "Формат управления лицевыми счетами изменился. Требуется обновление приложения.",
            missingContextFallback = "Сервис не предоставил параметры управления лицевыми счетами. Обновите данные и повторите попытку.",
        )
    }

    private fun mapLoadError(error: Throwable): String = UserFacingErrorMapper.message(
        error = error,
        fallback = "Не удалось загрузить лицевые счета.",
        networkFallback = "Нет подключения к сервису. Подключитесь к интернету и обновите список объектов.",
        compatibilityFallback = "Формат раздела лицевых счетов изменился. Требуется обновление приложения.",
    )
}
