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
import kotlinx.coroutines.Job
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
    data class Message(val text: String) : HomeEffect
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

    private var loadJob: Job? = null

    init { load() }

    fun refresh() = load(refresh = true, forceNetwork = true)
    fun selectAccount(selector: String) = load(accountSelector = selector, refresh = true, forceNetwork = true)

    /** Tab re-entry, return from a sub-screen or from background: reload when the data is stale. */
    fun onVisible() {
        val current = _state.value as? HomeUiState.Content ?: return
        if (loadJob?.isActive == true) return
        if (current.offline || repository.needsRefresh(current.data.fetchedAtEpochMillis)) {
            load(refresh = true, forceNetwork = true)
        }
    }

    fun logout() = viewModelScope.launch {
        runCatching { authGateway.logout() }
        runCatching { repository.clearCache() }
        _effects.send(HomeEffect.LoggedOut)
    }

    private fun load(accountSelector: String? = null, refresh: Boolean = false, forceNetwork: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            var previous = _state.value as? HomeUiState.Content
            if (!forceNetwork && previous == null) {
                repository.cached(accountSelector)?.let { cached ->
                    previous = HomeUiState.Content(resolved(cached.snapshot), refreshing = true, offline = false)
                    _state.value = previous!!
                }
            }
            val shown = previous
            // Switching the object keeps the current screen visible with a progress indicator
            // instead of a blank spinner; the new object's data replaces it once it arrives.
            _state.value = if (shown != null && (refresh || accountSelector != null)) shown.copy(refreshing = true)
            else shown ?: HomeUiState.Loading
            try {
                val loaded = if (forceNetwork) repository.refreshNetwork(accountSelector) else repository.load(accountSelector)
                _state.value = HomeUiState.Content(
                    data = resolved(loaded.snapshot),
                    refreshing = false,
                    offline = loaded.source is DashboardSource.Cache,
                )
            } catch (error: Throwable) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                if (error is SessionExpiredException) {
                    _effects.send(HomeEffect.SessionExpired)
                } else if (shown != null) {
                    // A failed object switch must not label the previous object's data as offline.
                    _state.value = shown.copy(refreshing = false, offline = shown.offline || accountSelector == null)
                    _effects.send(HomeEffect.Message(mapError(error, cached = true)))
                } else {
                    _state.value = HomeUiState.Error(mapError(error, cached = false))
                }
            }
        }
    }

    private fun mapError(error: Throwable, cached: Boolean) = UserFacingErrorMapper.message(
        error = error,
        cachedDataAvailable = cached,
        fallback = "Не удалось загрузить личный кабинет.",
        networkFallback = if (cached) "Нет подключения к сервису. Показаны последние сохранённые данные." else "Нет подключения к сервису. Сохранённых данных для этого объекта пока нет.",
        compatibilityFallback = "Формат личного кабинета изменился или сервис запросил дополнительную проверку.",
    )

    private fun resolved(raw: DashboardSnapshot): DashboardSnapshot {
        reminderStore.setCurrentAccount(raw.profile.accountNumber)
        // A reading of this month in the cabinet (sent via the site, guest form or app) means
        // the monthly reminder is already satisfied.
        val month = java.time.YearMonth.now()
        if (raw.readings.any { it.date?.let(java.time.YearMonth::from) == month }) {
            reminderStore.markSubmitted(raw.profile.accountNumber)
        }
        // Keep the latest server equipment snapshot separately. Manual verification dates are
        // applied only for presentation/reminders and never overwrite server values.
        verificationStore.syncCurrentEquipment(raw.profile.accountNumber, raw.equipment)
        return raw.copy(
            equipment = verificationStore.resolvedEquipment(raw.profile.accountNumber, raw.equipment),
        )
    }
}
