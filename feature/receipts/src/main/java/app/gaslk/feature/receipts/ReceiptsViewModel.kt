package app.gaslk.feature.receipts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gaslk.core.data.*
import app.gaslk.core.model.*
import app.gaslk.core.network.*
import app.gaslk.core.security.EncryptedFileStore
import android.content.Context
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

sealed interface ReceiptsUiState { data object Loading:ReceiptsUiState; data class Content(val receipts:List<Receipt>,val electronicReceipt:ElectronicReceiptPreference?=null,val busyUrl:String?=null,val preferenceBusy:Boolean=false,val offline:Boolean=false,val archivedUrls:Set<String> = emptySet()):ReceiptsUiState; data class Error(val message:String):ReceiptsUiState }
sealed interface ReceiptsEffect { data class OpenPdf(val filePath:String):ReceiptsEffect; data class SharePdf(val filePath:String):ReceiptsEffect; data class Message(val text:String):ReceiptsEffect; data object SessionExpired:ReceiptsEffect }

@HiltViewModel class ReceiptsViewModel @Inject constructor(
    @ApplicationContext context:Context,
    private val repository:DashboardRepository,
    private val receiptGateway:ReceiptGateway,
    private val electronicReceiptGateway:ElectronicReceiptGateway,
    private val authGateway:AuthGateway,
    encryptedFileStore:EncryptedFileStore,
):ViewModel(){
    private val archive=ReceiptArchive(context,encryptedFileStore)
    private val _state=MutableStateFlow<ReceiptsUiState>(ReceiptsUiState.Loading);val state=_state.asStateFlow();private val _effects=Channel<ReceiptsEffect>(Channel.BUFFERED);val effects=_effects.receiveAsFlow()
    init{archive.clearTransient();load()}
    fun retry()=load(true);fun open(r:Receipt)=download(r,false);fun share(r:Receipt)=download(r,true)
    fun setElectronicReceiptEnabled(enabled:Boolean){val current=_state.value as? ReceiptsUiState.Content?:return;if(current.offline||current.preferenceBusy)return;_state.value=current.copy(preferenceBusy=true);viewModelScope.launch{try{val result=electronicReceiptGateway.setEnabled(enabled);_effects.send(ReceiptsEffect.Message(result.message));val loaded=repository.refreshNetwork(section=ProfileSection.RECEIPTS);_state.value=content(loaded.snapshot,false)}catch(t:Throwable){if(t is kotlinx.coroutines.CancellationException)throw t;if(t is SessionExpiredException){authGateway.clearLocalSession();_effects.send(ReceiptsEffect.SessionExpired)}else{_state.value=current.copy(preferenceBusy=false);_effects.send(ReceiptsEffect.Message(mapPreferenceError(t)))}}}}
    private fun load(force:Boolean=false)=viewModelScope.launch{_state.value=ReceiptsUiState.Loading;try{val l=if(force)repository.refreshNetwork(section=ProfileSection.RECEIPTS)else repository.load(section=ProfileSection.RECEIPTS);_state.value=content(l.snapshot,l.source is DashboardSource.Cache)}catch(t:Throwable){if(t is kotlinx.coroutines.CancellationException)throw t;if(t is SessionExpiredException){authGateway.clearLocalSession();_effects.send(ReceiptsEffect.SessionExpired)}else _state.value=ReceiptsUiState.Error(mapError(t))}}
    private fun content(snapshot:DashboardSnapshot,offline:Boolean)=ReceiptsUiState.Content(snapshot.receipts,snapshot.electronicReceipt,offline=offline,archivedUrls=snapshot.receipts.filter(archive::contains).map{it.url}.toSet())
    private fun download(receipt:Receipt,share:Boolean)=viewModelScope.launch{val current=_state.value as? ReceiptsUiState.Content?:return@launch;_state.value=current.copy(busyUrl=receipt.url);try{val ready=when{archive.contains(receipt)->archive.materialize(receipt);current.offline->throw IOException("Receipt is not archived");else->{val temp=archive.downloadTemp(receipt);receiptGateway.download(receipt,temp);archive.archive(receipt,temp);archive.materialize(receipt)}};_state.value=current.copy(busyUrl=null,archivedUrls=current.archivedUrls+receipt.url);_effects.send(if(share)ReceiptsEffect.SharePdf(ready.absolutePath)else ReceiptsEffect.OpenPdf(ready.absolutePath))}catch(t:Throwable){if(t is kotlinx.coroutines.CancellationException)throw t;_state.value=current.copy(busyUrl=null);if(t is SessionExpiredException){authGateway.clearLocalSession();_effects.send(ReceiptsEffect.SessionExpired)}else _effects.send(ReceiptsEffect.Message(mapError(t)))}}
    override fun onCleared(){archive.clearTransient();super.onCleared()}
    private fun mapPreferenceError(t:Throwable)=when(t){is MissingOperationContextException->"Сервис не предоставил параметры настройки. Обновите экран.";is BackendOperationException->t.message?:"Сервис не принял настройку.";is BackendCompatibilityException->"Формат настройки изменился.";is BackendHttpException->"Сервис временно недоступен (код ${t.status}).";is IOException->"Нет подключения к сервису.";else->"Не удалось изменить настройку."}
    private fun mapError(t:Throwable)=when(t){is BackendCompatibilityException->"Формат квитанции или сервиса изменился.";is BackendHttpException->"Сервис квитанций временно недоступен (код ${t.status}).";is IOException->"Квитанция не сохранена в защищённом архиве или нет сети.";else->"Не удалось загрузить квитанцию."}
}
