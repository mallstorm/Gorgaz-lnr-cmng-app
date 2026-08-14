package app.gaslk.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.data.DashboardSource
import app.gaslk.core.model.DashboardSnapshot
import app.gaslk.core.network.*
import app.gaslk.core.reminders.ReminderSettingsStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.IOException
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

sealed interface HomeEffect { data object SessionExpired : HomeEffect; data object LoggedOut : HomeEffect }

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: DashboardRepository,
    private val authGateway: AuthGateway,
    private val reminderStore: ReminderSettingsStore,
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
            val previous = _state.value as? HomeUiState.Content
            if (refresh && previous != null) _state.value = previous.copy(refreshing = true)
            else if (previous == null || accountSelector != null) _state.value = HomeUiState.Loading
            try {
                val loaded = if (forceNetwork) repository.refreshNetwork(accountSelector) else repository.load(accountSelector)
                reminderStore.setCurrentAccount(loaded.snapshot.profile.accountNumber)
                _state.value = HomeUiState.Content(
                    data = loaded.snapshot,
                    refreshing = false,
                    offline = loaded.source is DashboardSource.Cache,
                )
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (e is SessionExpiredException) {
                    authGateway.clearLocalSession()
                    _effects.send(HomeEffect.SessionExpired)
                } else if (previous != null) {
                    _state.value = previous.copy(refreshing = false)
                } else {
                    _state.value = HomeUiState.Error(mapError(e))
                }
            }
        }
    }

    private fun mapError(e: Throwable): String = when (e) {
        is BackendCompatibilityException -> "Сервис изменил формат данных или запросил дополнительную проверку."
        is BackendHttpException -> "Сервис временно недоступен (код ${e.status})."
        is IOException -> "Нет подключения к сервису. Сохранённых данных для этого объекта пока нет."
        else -> "Не удалось загрузить данные личного кабинета."
    }
}
