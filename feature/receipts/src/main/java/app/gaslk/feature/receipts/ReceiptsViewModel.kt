package app.gaslk.feature.receipts

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.data.DashboardSource
import app.gaslk.core.model.DashboardSnapshot
import app.gaslk.core.model.ElectronicReceiptPreference
import app.gaslk.core.model.Receipt
import app.gaslk.core.network.*
import app.gaslk.core.security.EncryptedFileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

sealed interface ReceiptsUiState {
    data object Loading : ReceiptsUiState
    data class Content(
        val receipts: List<Receipt>,
        val accountNumber: String? = null,
        val electronicReceipt: ElectronicReceiptPreference? = null,
        val busyUrl: String? = null,
        val preferenceBusy: Boolean = false,
        val preferenceRequiresRefresh: Boolean = false,
        val offline: Boolean = false,
        val syncing: Boolean = false,
        val archivedUrls: Set<String> = emptySet(),
        val fetchedAtEpochMillis: Long = 0L,
    ) : ReceiptsUiState
    data class Error(val message: String) : ReceiptsUiState
}

sealed interface ReceiptsEffect {
    data class OpenPdf(val filePath: String) : ReceiptsEffect
    data class SharePdf(val filePath: String) : ReceiptsEffect
    data class Message(val text: String) : ReceiptsEffect
    data object SessionExpired : ReceiptsEffect
}

@HiltViewModel
class ReceiptsViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val repository: DashboardRepository,
    private val receiptGateway: ReceiptGateway,
    private val electronicReceiptGateway: ElectronicReceiptGateway,
    private val accountScope: AccountSelectionContext,
    encryptedFileStore: EncryptedFileStore,
) : ViewModel() {
    private val archive = ReceiptArchive(context, encryptedFileStore)
    private val _state = MutableStateFlow<ReceiptsUiState>(ReceiptsUiState.Loading)
    val state = _state.asStateFlow()
    private val _effects = Channel<ReceiptsEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()
    private var loadJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) { archive.clearTransient() }
        load()
        viewModelScope.launch {
            accountScope.selection.drop(1).distinctUntilChanged().collect { selected ->
                val displayed = (_state.value as? ReceiptsUiState.Content)?.accountNumber ?: return@collect
                if (!selected.accountNumber.isNullOrBlank() && selected.accountNumber != displayed) {
                    load(force = true)
                }
            }
        }
    }

    fun retry() = load(true)

    fun onVisible() {
        val current = _state.value as? ReceiptsUiState.Content ?: return
        if (loadJob?.isActive == true || current.preferenceBusy || current.busyUrl != null) return
        if (current.offline || repository.needsRefresh(current.fetchedAtEpochMillis)) load(force = true)
    }
    fun open(receipt: Receipt) = download(receipt, share = false)
    fun share(receipt: Receipt) = download(receipt, share = true)

    fun setElectronicReceiptEnabled(enabled: Boolean) {
        val current = _state.value as? ReceiptsUiState.Content ?: return
        if (current.offline || current.preferenceBusy) return
        if (current.preferenceRequiresRefresh) {
            viewModelScope.launch {
                _effects.send(ReceiptsEffect.Message("Сначала обновите раздел, чтобы проверить результат предыдущего изменения электронной квитанции."))
            }
            return
        }
        _state.value = current.copy(preferenceBusy = true)
        viewModelScope.launch {
            try {
                electronicReceiptGateway.setEnabled(enabled, current.accountNumber)
                repository.invalidate()
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                if (t is SessionExpiredException) {
                    _effects.send(ReceiptsEffect.SessionExpired)
                } else {
                    val uncertain = MutationFailurePolicy.outcomeMayBeUnknown(t)
                    if (uncertain) repository.invalidate()
                    _state.value = current.copy(
                        preferenceBusy = false,
                        preferenceRequiresRefresh = uncertain,
                    )
                    _effects.send(ReceiptsEffect.Message(mapPreferenceMutationError(t)))
                }
                return@launch
            }

            try {
                val loaded = repository.refreshNetwork(section = ProfileSection.RECEIPTS)
                val refreshed = loaded.snapshot
                val actual = refreshed.electronicReceipt?.enabled
                val verified = actual == enabled
                _state.value = content(refreshed, offline = false).copy(
                    preferenceRequiresRefresh = !verified,
                )
                _effects.send(
                    ReceiptsEffect.Message(
                        when {
                            verified && enabled -> "Электронная квитанция включена и подтверждена обновлёнными данными."
                            verified && !enabled -> "Электронная квитанция отключена и подтверждена обновлёнными данными."
                            else -> "Сервер подтвердил изменение, но новое состояние пока не отобразилось. Повторное переключение заблокировано до обновления раздела."
                        },
                    ),
                )
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                if (t is SessionExpiredException) {
                    _effects.send(ReceiptsEffect.SessionExpired)
                } else {
                    _state.value = current.copy(
                        preferenceBusy = false,
                        preferenceRequiresRefresh = true,
                    )
                    _effects.send(
                        ReceiptsEffect.Message(
                            "Сервер подтвердил изменение электронной квитанции, но перепроверить состояние не удалось. Повторное переключение заблокировано до обновления раздела.",
                        ),
                    )
                }
            }
        }
    }

    private fun load(force: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val shown = _state.value as? ReceiptsUiState.Content
            if (shown != null) {
                _state.value = shown.copy(syncing = true)
            } else {
                _state.value = ReceiptsUiState.Loading
                if (!force) {
                    repository.cached()?.let { cached ->
                        // A cached list is useful instantly, while only locally archived PDFs can
                        // be opened before a fresh authenticated page restores operation context.
                        _state.value = content(cached.snapshot, offline = true, syncing = true)
                    }
                }
            }
            try {
                val loaded = if (force) repository.refreshNetwork(section = ProfileSection.RECEIPTS)
                else repository.load(section = ProfileSection.RECEIPTS)
                _state.value = content(loaded.snapshot, loaded.source is DashboardSource.Cache)
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                if (t is SessionExpiredException) {
                    _effects.send(ReceiptsEffect.SessionExpired)
                } else {
                    val visible = _state.value as? ReceiptsUiState.Content
                    if (visible != null) {
                        _state.value = visible.copy(syncing = false, offline = true)
                        _effects.send(ReceiptsEffect.Message(mapLoadError(t)))
                    } else {
                        _state.value = ReceiptsUiState.Error(mapLoadError(t))
                    }
                }
            }
        }
    }

    private suspend fun content(
        snapshot: DashboardSnapshot,
        offline: Boolean,
        syncing: Boolean = false,
    ): ReceiptsUiState.Content =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            ReceiptsUiState.Content(
                receipts = snapshot.receipts,
                accountNumber = snapshot.profile.accountNumber,
                electronicReceipt = snapshot.electronicReceipt,
                offline = offline,
                syncing = syncing,
                archivedUrls = snapshot.receipts.filter(archive::contains).map { it.url }.toSet(),
                fetchedAtEpochMillis = snapshot.fetchedAtEpochMillis,
            )
        }

    private fun download(receipt: Receipt, share: Boolean) = viewModelScope.launch {
        val current = _state.value as? ReceiptsUiState.Content ?: return@launch
        if (current.busyUrl != null) return@launch
        _state.value = current.copy(busyUrl = receipt.url)
        try {
            val ready = kotlinx.coroutines.withContext(Dispatchers.IO) {
                when {
                    archive.contains(receipt) -> archive.materialize(receipt)
                    current.offline -> throw IOException("Receipt is not archived")
                    else -> {
                        val temp = archive.downloadTemp(receipt)
                        receiptGateway.download(receipt, temp)
                        archive.archive(receipt, temp)
                        archive.materialize(receipt)
                    }
                }
            }
            (_state.value as? ReceiptsUiState.Content)?.let { latest ->
                _state.value = latest.copy(busyUrl = null, archivedUrls = latest.archivedUrls + receipt.url)
            }
            _effects.send(if (share) ReceiptsEffect.SharePdf(ready.absolutePath) else ReceiptsEffect.OpenPdf(ready.absolutePath))
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            (_state.value as? ReceiptsUiState.Content)?.let { latest -> _state.value = latest.copy(busyUrl = null) }
            if (t is SessionExpiredException) {
                _effects.send(ReceiptsEffect.SessionExpired)
            } else {
                _effects.send(ReceiptsEffect.Message(mapReceiptError(t)))
            }
        }
    }

    override fun onCleared() {
        // viewModelScope is already cancelled here; a short-lived IO thread removes decrypted PDFs.
        Thread { runCatching { archive.clearTransient() } }.start()
        super.onCleared()
    }

    private fun mapPreferenceMutationError(error: Throwable): String = UserFacingErrorMapper.message(
        error = error,
        fallback = "Не удалось подтвердить изменение электронной квитанции.",
        networkFallback = "Связь прервалась во время изменения. Результат неизвестен; повторное переключение заблокировано до обновления раздела.",
        operationRejectedFallback = "Сервис отклонил изменение настройки электронной квитанции.",
        compatibilityFallback = "Сервис не вернул ожидаемое подтверждение изменения. Сначала обновите раздел; при повторении потребуется обновление приложения.",
        missingContextFallback = "Сервис не предоставил параметры настройки. Обновите экран и повторите попытку.",
    )

    private fun mapLoadError(error: Throwable): String = UserFacingErrorMapper.message(
        error = error,
        fallback = "Не удалось загрузить квитанции.",
        networkFallback = "Нет подключения к сервису и нет доступной сохранённой копии списка квитанций.",
        compatibilityFallback = "Формат раздела квитанций изменился. Требуется обновление приложения.",
    )

    private fun mapReceiptError(error: Throwable): String = UserFacingErrorMapper.message(
        error = error,
        fallback = "Не удалось открыть квитанцию.",
        networkFallback = "Квитанция не сохранена в защищённом архиве и сейчас недоступна без сети.",
        compatibilityFallback = "Формат квитанции или сервиса изменился. Требуется обновление приложения.",
    )
}
