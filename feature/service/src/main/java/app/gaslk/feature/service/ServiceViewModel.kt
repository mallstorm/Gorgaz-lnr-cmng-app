package app.gaslk.feature.service

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gaslk.core.data.*
import app.gaslk.core.model.DashboardSnapshot
import app.gaslk.core.network.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

sealed interface ServiceUiState { data object Loading:ServiceUiState; data class Content(val data:DashboardSnapshot,val offline:Boolean):ServiceUiState; data class Error(val message:String):ServiceUiState }
sealed interface ServiceEffect { data object SessionExpired:ServiceEffect }
@HiltViewModel class ServiceViewModel @Inject constructor(private val repository:DashboardRepository, private val auth:AuthGateway):ViewModel(){
    private val _state=MutableStateFlow<ServiceUiState>(ServiceUiState.Loading); val state=_state.asStateFlow()
    private val _effects=Channel<ServiceEffect>(Channel.BUFFERED); val effects=_effects.receiveAsFlow()
    init{load()}; fun retry()=load(true)
    private fun load(force:Boolean=false)=viewModelScope.launch{
        _state.value=ServiceUiState.Loading
        try{ val l=if(force) repository.refreshNetwork(section=ProfileSection.SERVICE_CENTER) else repository.load(section=ProfileSection.SERVICE_CENTER); _state.value=ServiceUiState.Content(l.snapshot,l.source is DashboardSource.Cache) }
        catch(t:Throwable){ if(t is kotlinx.coroutines.CancellationException) throw t; if(t is SessionExpiredException){auth.clearLocalSession();_effects.send(ServiceEffect.SessionExpired)} else _state.value=ServiceUiState.Error(when(t){is IOException->"Нет подключения к сервису.";is BackendCompatibilityException->"Раздел обслуживания изменился на сервере.";is BackendHttpException->"Сервис временно недоступен (код ${t.status}).";else->"Не удалось загрузить центр обслуживания."}) }
    }
}
