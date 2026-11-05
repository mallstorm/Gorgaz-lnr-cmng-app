package app.gaslk.feature.service

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.data.DashboardSource
import app.gaslk.core.model.DashboardSnapshot
import app.gaslk.core.network.ProfileSection
import app.gaslk.core.network.SessionExpiredException
import app.gaslk.core.network.UserFacingErrorMapper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ServiceUiState {
    data object Loading : ServiceUiState
    data class Content(
        val data: DashboardSnapshot,
        val offline: Boolean,
        val syncing: Boolean = false,
    ) : ServiceUiState
    data class Error(val message: String) : ServiceUiState
}

sealed interface ServiceEffect {
    data object SessionExpired : ServiceEffect
    data class Message(val text: String) : ServiceEffect
}

@HiltViewModel
class ServiceViewModel @Inject constructor(
    private val repository: DashboardRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<ServiceUiState>(ServiceUiState.Loading)
    val state = _state.asStateFlow()
    private val _effects = Channel<ServiceEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()
    private var loadJob: Job? = null

    init { load() }
    fun retry() = load(force = true)

    fun onVisible() {
        val current = _state.value as? ServiceUiState.Content ?: return
        if (loadJob?.isActive == true) return
        if (current.offline || repository.needsRefresh(current.data.fetchedAtEpochMillis)) load(force = true)
    }

    private fun load(force: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            var shown = _state.value as? ServiceUiState.Content
            if (shown == null && !force) {
                repository.cached()?.let { cached -> shown = ServiceUiState.Content(cached.snapshot, offline = false) }
            }
            _state.value = shown?.copy(syncing = true) ?: ServiceUiState.Loading
            try {
                val loaded = if (force) repository.refreshNetwork(section = ProfileSection.SERVICE_CENTER)
                else repository.load(section = ProfileSection.SERVICE_CENTER)
                _state.value = ServiceUiState.Content(loaded.snapshot, loaded.source is DashboardSource.Cache)
            } catch (error: Throwable) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                val visible = shown
                when {
                    error is SessionExpiredException -> _effects.send(ServiceEffect.SessionExpired)
                    visible != null -> {
                        _state.value = visible.copy(syncing = false, offline = true)
                        _effects.send(ServiceEffect.Message(message(error, cached = true)))
                    }
                    else -> _state.value = ServiceUiState.Error(message(error, cached = false))
                }
            }
        }
    }

    private fun message(error: Throwable, cached: Boolean) = UserFacingErrorMapper.message(
        error = error,
        cachedDataAvailable = cached,
        fallback = "Не удалось загрузить центр обслуживания.",
        networkFallback = if (cached) null else "Нет подключения к сервису и нет сохранённых данных центра обслуживания.",
        compatibilityFallback = "Раздел обслуживания изменился на сервере. Требуется обновление приложения.",
    )
}
