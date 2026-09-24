package app.gaslk.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.data.DashboardSource
import app.gaslk.core.model.DashboardSnapshot
import app.gaslk.core.network.AuthGateway
import app.gaslk.core.network.SessionExpiredException
import app.gaslk.core.network.UserFacingErrorMapper
import app.gaslk.core.reminders.ReminderSettingsStore
import app.gaslk.core.reminders.VerificationPreferencesStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Content(
        val data: DashboardSnapshot,
        val refreshing: Boolean = false,
        val offline: Boolean = false,
    ) : HomeUiState
    data class Error(val message: String) : HomeUiState
}

sealed interface HomeEffect {
    data object SessionExpired : HomeEffect
    data object LoggedOut : HomeEffect
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: DashboardRepository,
    private val authGateway: AuthGateway,
    private val reminderStore: ReminderSettingsStore,
    private val verificationStore: VerificationPreferencesStore,
) : ViewModel() {
    private val _state = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val state = _state.asStateFlow()
    private val _effects = Channel<HomeEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    init { load() }

    fun refresh() = load(refresh = true, forceNetwork = true)
    fun selectAccount(selector: String) = load(accountSelector = selector, forceNetwork = true)

    fun logout() = viewModelScope.launch {
        runCatching { authGateway.logout() }
        runCatching { repository.clearCache() }
        _effects.send(HomeEffect.LoggedOut)
    }

    private fun load(accountSelector: String? = null, refresh: Boolean = false, forceNetwork: Boolean = false) {
        viewModelScope.launch {
            var previous = _state.value as? HomeUiState.Content
            if (!forceNetwork && previous == null) {
                repository.cached(accountSelector)?.let { cached ->
                    val data = resolved(cached.snapshot)
                    previous = HomeUiState.Content(data, refreshing = true, offline = false)
                    _state.value = previous
                }
            }
            if (refresh && previous != null) _state.value = previous.copy(refreshing = true)
            else if (previous == null || accountSelector != null) _state.value = HomeUiState.Loading
            try {
                val loaded = if (forceNetwork) repository.refreshNetwork(accountSelector) else repository.load(accountSelector)
                val effective = resolved(loaded.snapshot)
                _state.value = HomeUiState.Content(
                    data = effective,
                    refreshing = false,
                    offline = loaded.source is DashboardSource.Cache,
                )
            } catch (error: Throwable) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                if (error is SessionExpiredException) {
                    authGateway.clearLocalSession()
                    _effects.send(HomeEffect.SessionExpired)
                } else if (previous != null) {
                    _state.value = previous.copy(refreshing = false, offline = true)
                } else {
                    _state.value = HomeUiState.Error(
                        UserFacingErrorMapper.message(
                            error = error,
                            fallback = "Не удалось загрузить личный кабинет.",
                            networkFallback = "Нет подключения к сервису. Сохранённых данных для этого объекта пока нет.",
                            compatibilityFallback = "Формат личного кабинета изменился или сервис запросил дополнительную проверку.",
                        ),
                    )
                }
            }
        }
    }

    private fun resolved(raw: DashboardSnapshot): DashboardSnapshot {
        reminderStore.setCurrentAccount(raw.profile.accountNumber)
        // Keep the latest server equipment snapshot separately. Manual verification dates are
        // applied only for presentation/reminders and never overwrite server values.
        verificationStore.syncCurrentEquipment(raw.profile.accountNumber, raw.equipment)
        return raw.copy(
            equipment = verificationStore.resolvedEquipment(raw.profile.accountNumber, raw.equipment),
        )
    }
}
