package app.gaslk.feature.service

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.data.DashboardSource
import app.gaslk.core.model.DashboardSnapshot
import app.gaslk.core.network.AuthGateway
import app.gaslk.core.network.ProfileSection
import app.gaslk.core.network.SessionExpiredException
import app.gaslk.core.network.UserFacingErrorMapper
import dagger.hilt.android.lifecycle.HiltViewModel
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

sealed interface ServiceEffect { data object SessionExpired : ServiceEffect }

@HiltViewModel
class ServiceViewModel @Inject constructor(
    private val repository: DashboardRepository,
    private val authGateway: AuthGateway,
) : ViewModel() {
    private val _state = MutableStateFlow<ServiceUiState>(ServiceUiState.Loading)
    val state = _state.asStateFlow()
    private val _effects = Channel<ServiceEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    init { load() }
    fun retry() = load(force = true)

    private fun load(force: Boolean = false) = viewModelScope.launch {
        var cached: ServiceUiState.Content? = null
        if (!force) {
            repository.cached()?.let {
                cached = ServiceUiState.Content(it.snapshot, offline = false, syncing = true)
                _state.value = cached!!
            }
        }
        if (cached == null) _state.value = ServiceUiState.Loading
        try {
            val loaded = if (force) repository.refreshNetwork(section = ProfileSection.SERVICE_CENTER)
            else repository.load(section = ProfileSection.SERVICE_CENTER)
            _state.value = ServiceUiState.Content(loaded.snapshot, loaded.source is DashboardSource.Cache)
        } catch (error: Throwable) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            if (error is SessionExpiredException) {
                authGateway.clearLocalSession()
                _effects.send(ServiceEffect.SessionExpired)
            } else if (cached != null) {
                _state.value = cached!!.copy(syncing = false, offline = true)
            } else {
                _state.value = ServiceUiState.Error(
                    UserFacingErrorMapper.message(
                        error = error,
                        fallback = "Не удалось загрузить центр обслуживания.",
                        networkFallback = "Нет подключения к сервису и нет сохранённых данных центра обслуживания.",
                        compatibilityFallback = "Раздел обслуживания изменился на сервере. Требуется обновление приложения.",
                    ),
                )
            }
        }
    }
}
