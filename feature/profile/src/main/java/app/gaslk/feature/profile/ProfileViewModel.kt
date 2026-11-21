package app.gaslk.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.data.DashboardSource
import app.gaslk.core.model.DashboardSnapshot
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

sealed interface ProfileUiState {
    data object Loading : ProfileUiState
    data class Content(
        val snapshot: DashboardSnapshot,
        val offline: Boolean,
        val syncing: Boolean = false,
    ) : ProfileUiState
    data class Error(val message: String) : ProfileUiState
}

sealed interface ProfileEffect {
    data object SessionExpired : ProfileEffect
    data class Message(val text: String) : ProfileEffect
}

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val repository: DashboardRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<ProfileUiState>(ProfileUiState.Loading)
    val state = _state.asStateFlow()
    private val _effects = Channel<ProfileEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()
    private var loadJob: Job? = null

    init { load() }
    fun retry() = load(force = true)

    fun onVisible() {
        val current = _state.value as? ProfileUiState.Content ?: return
        if (loadJob?.isActive == true) return
        if (current.offline || repository.needsRefresh(current.snapshot.fetchedAtEpochMillis)) load(force = true)
    }

    private fun load(force: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            var shown = _state.value as? ProfileUiState.Content
            if (shown == null && !force) {
                repository.cached()?.let { shown = ProfileUiState.Content(it.snapshot, offline = false) }
            }
            _state.value = shown?.copy(syncing = true) ?: ProfileUiState.Loading
            try {
                val result = if (force) repository.refreshNetwork() else repository.load()
                _state.value = ProfileUiState.Content(result.snapshot, result.source is DashboardSource.Cache)
            } catch (error: Throwable) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                val visible = shown
                when {
                    error is SessionExpiredException -> _effects.send(ProfileEffect.SessionExpired)
                    visible != null -> {
                        _state.value = visible.copy(syncing = false, offline = true)
                        _effects.send(ProfileEffect.Message(message(error, cached = true)))
                    }
                    else -> _state.value = ProfileUiState.Error(message(error, cached = false))
                }
            }
        }
    }

    private fun message(error: Throwable, cached: Boolean) = UserFacingErrorMapper.message(
        error = error,
        cachedDataAvailable = cached,
        fallback = "Не удалось загрузить профиль.",
        networkFallback = if (cached) null else "Нет подключения к сервису и нет сохранённых данных профиля.",
        compatibilityFallback = "Формат профиля на сервере изменился. Требуется обновление приложения.",
    )
}
