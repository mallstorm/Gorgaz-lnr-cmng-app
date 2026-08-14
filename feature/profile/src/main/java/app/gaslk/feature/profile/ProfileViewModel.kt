package app.gaslk.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.data.DashboardSource
import app.gaslk.core.model.DashboardSnapshot
import app.gaslk.core.network.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

sealed interface ProfileUiState {
    data object Loading : ProfileUiState
    data class Content(val snapshot: DashboardSnapshot, val offline: Boolean) : ProfileUiState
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
    fun retry() = load(true)
    private fun load(force: Boolean = false) = viewModelScope.launch {
        _state.value = ProfileUiState.Loading
        try {
            val result = if (force) repository.refreshNetwork() else repository.load()
            _state.value = ProfileUiState.Content(result.snapshot, result.source is DashboardSource.Cache)
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            if (t is SessionExpiredException) { authGateway.clearLocalSession(); _effects.send(ProfileEffect.SessionExpired) }
            else _state.value = ProfileUiState.Error(when (t) {
                is IOException -> "Нет подключения к сервису и нет сохранённых данных профиля."
                is BackendCompatibilityException -> "Формат профиля на сервере изменился. Требуется обновление приложения."
                is BackendHttpException -> "Сервис временно недоступен (код ${t.status})."
                else -> "Не удалось загрузить профиль."
            })
        }
    }
}
