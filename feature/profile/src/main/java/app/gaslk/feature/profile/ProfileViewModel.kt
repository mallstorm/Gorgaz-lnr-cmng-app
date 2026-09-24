package app.gaslk.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.data.DashboardSource
import app.gaslk.core.model.DashboardSnapshot
import app.gaslk.core.network.AuthGateway
import app.gaslk.core.network.SessionExpiredException
import app.gaslk.core.network.UserFacingErrorMapper
import dagger.hilt.android.lifecycle.HiltViewModel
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

sealed interface ProfileEffect { data object SessionExpired : ProfileEffect }

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val repository: DashboardRepository,
    private val authGateway: AuthGateway,
) : ViewModel() {
    private val _state = MutableStateFlow<ProfileUiState>(ProfileUiState.Loading)
    val state = _state.asStateFlow()
    private val _effects = Channel<ProfileEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    init { load() }
    fun retry() = load(force = true)

    private fun load(force: Boolean = false) = viewModelScope.launch {
        var cached: ProfileUiState.Content? = null
        if (!force) {
            repository.cached()?.let {
                cached = ProfileUiState.Content(it.snapshot, offline = false, syncing = true)
                _state.value = cached!!
            }
        }
        if (cached == null) _state.value = ProfileUiState.Loading
        try {
            val result = if (force) repository.refreshNetwork() else repository.load()
            _state.value = ProfileUiState.Content(result.snapshot, result.source is DashboardSource.Cache)
        } catch (error: Throwable) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            if (error is SessionExpiredException) {
                authGateway.clearLocalSession()
                _effects.send(ProfileEffect.SessionExpired)
            } else if (cached != null) {
                _state.value = cached!!.copy(syncing = false, offline = true)
            } else {
                _state.value = ProfileUiState.Error(
                    UserFacingErrorMapper.message(
                        error = error,
                        fallback = "Не удалось загрузить профиль.",
                        networkFallback = "Нет подключения к сервису и нет сохранённых данных профиля.",
                        compatibilityFallback = "Формат профиля на сервере изменился. Требуется обновление приложения.",
                    ),
                )
            }
        }
    }
}
