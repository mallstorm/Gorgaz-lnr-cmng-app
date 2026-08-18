package app.gaslk.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gaslk.core.network.BackendCompatibilityException
import app.gaslk.core.network.BackendOperationException
import app.gaslk.core.network.BackendHttpException
import app.gaslk.core.network.GuestBranchOption
import app.gaslk.core.network.GuestManagementOption
import app.gaslk.core.network.GuestMeter
import app.gaslk.core.network.GuestReadingVerification
import app.gaslk.core.network.GuestReadingsBootstrap
import app.gaslk.core.network.GuestReadingsGateway
import app.gaslk.core.network.UserFacingErrorMapper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

data class GuestReadingsUiState(
    val loading: Boolean = false,
    val bootstrap: GuestReadingsBootstrap? = null,
    val selectedBranch: GuestBranchOption? = null,
    val managementOptions: List<GuestManagementOption> = emptyList(),
    val selectedManagement: GuestManagementOption? = null,
    val accountNumber: String = "",
    val reading: String = "",
    val meters: List<GuestMeter> = emptyList(),
    val selectedMeter: GuestMeter? = null,
    val captchaCode: String = "",
    val captchaBytes: ByteArray? = null,
    val captchaWord: String = "",
    val consent: Boolean = false,
    val loadingMeters: Boolean = false,
    val refreshingCaptcha: Boolean = false,
    val verifying: Boolean = false,
    val submitting: Boolean = false,
    val finalAttemptUncertain: Boolean = false,
    val verification: GuestReadingVerification? = null,
    val successMessage: String? = null,
    val error: String? = null,
    val compatibilityBlocked: Boolean = false,
)

@HiltViewModel
class GuestReadingsViewModel @Inject constructor(
    private val gateway: GuestReadingsGateway,
) : ViewModel() {
    private val _state = MutableStateFlow(GuestReadingsUiState())
    val state = _state.asStateFlow()

    init { reload() }

    fun reload() {
        if (_state.value.loading) return
        viewModelScope.launch {
            gateway.resetSession()
            _state.value = GuestReadingsUiState(loading = true)
            try {
                val bootstrap = gateway.loadBootstrap()
                val branch = bootstrap.branches.firstOrNull { it.label.contains("Луганскгаз", true) }
                    ?: bootstrap.branches.firstOrNull()
                _state.value = GuestReadingsUiState(
                    bootstrap = bootstrap,
                    selectedBranch = branch,
                    managementOptions = bootstrap.managementsFor(branch),
                    captchaCode = bootstrap.captcha.code,
                    captchaBytes = bootstrap.captcha.imageBytes,
                )
            } catch (error: Throwable) {
                failure(error) { state, message, compatibility ->
                    state.copy(loading = false, error = message, compatibilityBlocked = compatibility)
                }
            }
        }
    }

    fun selectBranch(branch: GuestBranchOption) {
        val bootstrap = _state.value.bootstrap ?: return
        _state.update {
            it.copy(
                selectedBranch = branch,
                managementOptions = bootstrap.managementsFor(branch),
                selectedManagement = null,
                meters = emptyList(), selectedMeter = null, verification = null, error = null,
            )
        }
    }

    fun selectManagement(value: GuestManagementOption) = _state.update { it.copy(selectedManagement = value, verification = null, error = null) }
    fun selectMeter(value: GuestMeter) = _state.update { it.copy(selectedMeter = value, verification = null, error = null) }
    fun setCaptchaWord(value: String) = _state.update { it.copy(captchaWord = value.take(24), error = null) }
    fun setConsent(value: Boolean) = _state.update { it.copy(consent = value, error = null) }

    fun setAccount(value: String) {
        val normalized = value.filter(Char::isDigit).take(12)
        _state.update { current ->
            if (current.accountNumber == normalized) current else current.copy(
                accountNumber = normalized, meters = emptyList(), selectedMeter = null, verification = null, error = null,
            )
        }
    }

    fun setReading(value: String) {
        val filtered = value.filter { it.isDigit() || it == '.' || it == ',' }.take(16)
        _state.update { it.copy(reading = filtered, verification = null, error = null) }
    }

    fun loadMeters() {
        val current = _state.value
        val branch = current.selectedBranch
        val bootstrap = current.bootstrap
        val validation = when {
            branch == null -> "Выберите филиал"
            current.selectedManagement == null -> "Выберите управление / участок"
            bootstrap == null -> "Форма ещё не загружена"
            else -> GuestReadingsValidation.account(current.accountNumber)
        }
        if (validation != null) { _state.update { it.copy(error = validation) }; return }
        if (current.loadingMeters) return
        viewModelScope.launch {
            _state.update { it.copy(loadingMeters = true, error = null) }
            try {
                val meters = gateway.loadMeters(current.accountNumber, branch!!, bootstrap!!.fields)
                _state.update { it.copy(loadingMeters = false, meters = meters, selectedMeter = meters.singleOrNull()) }
            } catch (error: Throwable) {
                failure(error) { state, message, compatibility ->
                    state.copy(loadingMeters = false, meters = emptyList(), selectedMeter = null, error = message, compatibilityBlocked = compatibility)
                }
            }
        }
    }

    fun refreshCaptcha() {
        if (_state.value.refreshingCaptcha) return
        viewModelScope.launch {
            _state.update { it.copy(refreshingCaptcha = true, error = null) }
            try {
                val challenge = gateway.refreshCaptcha()
                _state.update { it.copy(refreshingCaptcha = false, captchaCode = challenge.code, captchaBytes = challenge.imageBytes, captchaWord = "") }
            } catch (error: Throwable) {
                failure(error) { state, message, compatibility -> state.copy(refreshingCaptcha = false, error = message, compatibilityBlocked = compatibility) }
            }
        }
    }

    fun verify() {
        val current = _state.value
        val validation = when {
            current.bootstrap == null -> "Форма ещё не загружена"
            current.selectedBranch == null -> "Выберите филиал"
            current.selectedManagement == null -> "Выберите управление / участок"
            GuestReadingsValidation.account(current.accountNumber) != null -> GuestReadingsValidation.account(current.accountNumber)
            GuestReadingsValidation.reading(current.reading) != null -> GuestReadingsValidation.reading(current.reading)
            current.meters.isEmpty() -> "Сначала найдите прибор учёта"
            current.selectedMeter == null -> "Выберите счётчик"
            GuestReadingsValidation.captcha(current.captchaWord) != null -> GuestReadingsValidation.captcha(current.captchaWord)
            !current.consent -> "Подтвердите согласие на обработку персональных данных"
            else -> null
        }
        if (validation != null) { _state.update { it.copy(error = validation) }; return }
        if (current.verifying) return
        viewModelScope.launch {
            _state.update { it.copy(verifying = true, error = null) }
            try {
                val result = gateway.verify(
                    current.selectedBranch!!, current.selectedManagement!!, current.accountNumber,
                    current.reading, current.selectedMeter!!, current.captchaCode, current.captchaWord,
                    current.consent, current.bootstrap!!.fields,
                )
                _state.update { it.copy(verifying = false, verification = result) }
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                val rejected = error is BackendOperationException
                failure(error) { state, message, compatibility ->
                    state.copy(
                        verifying = false,
                        error = if (rejected) "Сервис не подтвердил проверку данных. Проверьте показание и CAPTCHA." else message,
                        compatibilityBlocked = compatibility,
                    )
                }
                if (rejected) refreshCaptcha()
            }
        }
    }

    fun cancelVerification() = _state.update { if (it.finalAttemptUncertain) it else it.copy(verification = null, error = null) }

    fun submitVerified() {
        val verification = _state.value.verification ?: return
        if (_state.value.submitting || _state.value.finalAttemptUncertain) return
        viewModelScope.launch {
            _state.update { it.copy(submitting = true, error = null) }
            try {
                val result = gateway.submit(verification)
                _state.update {
                    it.copy(
                        submitting = false, verification = null, successMessage = result.message,
                        accountNumber = "", reading = "", meters = emptyList(), selectedMeter = null,
                        captchaWord = "", consent = false,
                    )
                }
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                val uncertain = error is IOException || error is BackendCompatibilityException ||
                    (error is BackendHttpException && error.status >= 500)
                failure(error) { state, message, compatibility ->
                    state.copy(
                        submitting = false,
                        finalAttemptUncertain = uncertain,
                        error = if (uncertain) "Сервис не подтвердил результат финальной отправки. Автоматический повтор заблокирован, чтобы не отправить показания дважды." else message,
                        compatibilityBlocked = compatibility,
                    )
                }
            }
        }
    }

    fun startAnother() { _state.update { it.copy(successMessage = null, error = null) }; refreshCaptcha() }
    fun close() { gateway.resetSession(); _state.value = GuestReadingsUiState() }

    override fun onCleared() { gateway.resetSession(); super.onCleared() }

    private fun failure(error: Throwable, transform: (GuestReadingsUiState, String, Boolean) -> GuestReadingsUiState) {
        if (error is CancellationException) throw error
        val compatibility = error is BackendCompatibilityException
        val message = UserFacingErrorMapper.message(
            error,
            fallback = "Не удалось выполнить операцию передачи показаний.",
            networkFallback = "Нет соединения с сервисом. Проверьте интернет и повторите попытку.",
            operationRejectedFallback = "Сервис не подтвердил операцию. Показания не отправлены.",
            compatibilityFallback = "Официальный сервис изменил формат или запросил дополнительную проверку. Показания не отправлены.",
        )
        _state.update { transform(it, message, compatibility) }
    }
}
