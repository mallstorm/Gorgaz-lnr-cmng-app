package app.gaslk.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gaslk.core.model.TariffCalculator
import app.gaslk.core.model.TariffPeriod
import app.gaslk.core.network.BackendCompatibilityException
import app.gaslk.core.network.BackendHttpException
import app.gaslk.core.network.BackendOperationException
import app.gaslk.core.network.GuestBranch
import app.gaslk.core.network.GuestCaptchaImage
import app.gaslk.core.network.GuestFormRejectedException
import app.gaslk.core.network.GuestManagement
import app.gaslk.core.network.GuestMeter
import app.gaslk.core.network.GuestReadingRequest
import app.gaslk.core.network.GuestReadingsGateway
import app.gaslk.core.network.GuestSubmissionResult
import app.gaslk.core.network.GuestVerification
import app.gaslk.core.network.UserFacingErrorMapper
import app.gaslk.core.reminders.ReminderSettingsStore
import app.gaslk.core.reminders.TariffStore
import app.gaslk.core.security.EncryptedStringStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.math.BigDecimal
import javax.inject.Inject

enum class GuestStep { FORM, CONFIRM, DONE }

data class GuestReadingsUiState(
    val loading: Boolean = true,
    val loadError: String? = null,
    val branches: List<GuestBranch> = emptyList(),
    val managements: List<GuestManagement> = emptyList(),
    val branch: GuestBranch? = null,
    val management: GuestManagement? = null,
    val account: String = "",
    val reading: String = "",
    val meters: List<GuestMeter> = emptyList(),
    val metersLoading: Boolean = false,
    val metersChecked: Boolean = false,
    val metersError: String? = null,
    val meter: GuestMeter? = null,
    val captcha: GuestCaptchaImage? = null,
    val captchaLoading: Boolean = false,
    val captchaWord: String = "",
    val consent: Boolean = false,
    val remember: Boolean = true,
    val showErrors: Boolean = false,
    val formError: String? = null,
    val busy: Boolean = false,
    val step: GuestStep = GuestStep.FORM,
    val verification: GuestVerification? = null,
    val result: GuestSubmissionResult? = null,
    /** Final POST may have reached the server: never resend blindly. */
    val submitUncertain: Boolean = false,
    val tariff: TariffPeriod? = null,
) {
    val accountError: String? get() = GuestReadingsValidation.account(account, branch)
    val prefixWarning: String? get() = GuestReadingsValidation.prefixWarning(account, management)
    val readingError: String? get() = GuestReadingsValidation.reading(reading)
    val captchaError: String? get() = GuestReadingsValidation.captcha(captchaWord)
    val needsManagement: Boolean get() = branch?.requiresManagement == true
    val meterRequired: Boolean get() = meters.size > 1

    val canSubmit: Boolean
        get() = !busy && branch != null && (!needsManagement || management != null) &&
            accountError == null && readingError == null && captchaError == null && consent &&
            (!meterRequired || meter != null) && !metersLoading

    fun consumptionCost(): BigDecimal? {
        val volume = verification?.consumption?.takeIf { it >= 0 } ?: return null
        return tariff?.let { TariffCalculator.cost(volume, it) }
    }
}

@HiltViewModel
class GuestReadingsViewModel @Inject constructor(
    private val gateway: GuestReadingsGateway,
    private val secureStore: EncryptedStringStore,
    private val reminderStore: ReminderSettingsStore,
    private val tariffStore: TariffStore,
) : ViewModel() {
    private val _state = MutableStateFlow(GuestReadingsUiState(tariff = tariffStore.current()))
    val state = _state.asStateFlow()
    private var metersJob: Job? = null

    init { load() }

    fun load() {
        _state.update { it.copy(loading = true, loadError = null) }
        viewModelScope.launch {
            try {
                val form = gateway.loadForm()
                val saved = readPrefill()
                val branch = form.branches.firstOrNull { it.id == saved?.branchId }
                    ?: form.branches.firstOrNull { it.id == GuestBranch.LUGANSKGAZ }
                val management = form.managements.firstOrNull { it.label == saved?.management }
                    .takeIf { branch?.requiresManagement == true }
                _state.update {
                    it.copy(
                        loading = false,
                        branches = form.branches,
                        managements = form.managements,
                        branch = branch,
                        management = management,
                        account = if (saved != null && saved.branchId == branch?.id) saved.account else it.account,
                        captcha = form.captcha,
                        captchaWord = "",
                    )
                }
                scheduleMeters(immediate = true)
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                _state.update { it.copy(loading = false, loadError = message(t, "Не удалось открыть форму передачи показаний.")) }
            }
        }
    }

    fun selectBranch(branch: GuestBranch) {
        _state.update {
            it.copy(
                branch = branch,
                management = if (branch.requiresManagement) it.management else null,
                meters = emptyList(), meter = null, metersChecked = false, metersError = null, formError = null,
            )
        }
        scheduleMeters(immediate = true)
    }

    fun selectManagement(management: GuestManagement) = _state.update { it.copy(management = management, formError = null) }

    fun setAccount(value: String) {
        val max = _state.value.branch?.accountLength ?: 20
        val digits = value.filter(Char::isDigit).take(max)
        if (digits == _state.value.account) return
        _state.update { it.copy(account = digits, meters = emptyList(), meter = null, metersChecked = false, metersError = null, formError = null) }
        scheduleMeters()
    }

    fun setReading(value: String) = _state.update { it.copy(reading = GuestReadingsValidation.sanitizeReading(value), formError = null) }
    fun selectMeter(meter: GuestMeter) = _state.update { it.copy(meter = meter) }
    fun setCaptchaWord(value: String) = _state.update { it.copy(captchaWord = value.filter { c -> c.isLetterOrDigit() }.take(10), formError = null) }
    fun setConsent(value: Boolean) = _state.update { it.copy(consent = value) }
    fun setRemember(value: Boolean) = _state.update { it.copy(remember = value) }
    fun retryMeters() = scheduleMeters(immediate = true)

    /** Tap on the account field's check icon: ask the service for the account's meters right now. */
    fun checkAccount() = scheduleMeters(immediate = true)

    fun refreshCaptcha() {
        if (_state.value.captchaLoading) return
        _state.update { it.copy(captchaLoading = true) }
        viewModelScope.launch {
            try {
                val image = gateway.refreshCaptcha()
                _state.update { it.copy(captcha = image, captchaWord = "", captchaLoading = false) }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                _state.update { it.copy(captchaLoading = false, formError = message(t, "Не удалось обновить код с картинки.")) }
            }
        }
    }

    /** Step 1: the service checks the account, CAPTCHA and returns the previous reading. */
    fun check() {
        val s = _state.value
        if (!s.canSubmit) {
            _state.update { it.copy(showErrors = true) }
            return
        }
        val request = GuestReadingRequest(
            branch = s.branch!!,
            management = s.management,
            accountNumber = s.account,
            reading = s.reading.replace(',', '.'),
            meter = s.meter ?: s.meters.singleOrNull(),
            captchaCode = s.captcha?.code.orEmpty(),
            captchaWord = s.captchaWord,
        )
        _state.update { it.copy(busy = true, formError = null) }
        viewModelScope.launch {
            try {
                val verification = gateway.verify(request)
                _state.update {
                    it.copy(busy = false, step = GuestStep.CONFIRM, verification = verification, tariff = tariffStore.current())
                }
            } catch (rejected: GuestFormRejectedException) {
                val image = runCatching { gateway.refreshCaptcha(rejected.newCaptcha) }.getOrNull()
                _state.update {
                    it.copy(
                        busy = false,
                        formError = rejected.message,
                        captcha = image ?: it.captcha,
                        captchaWord = "",
                    )
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                _state.update { it.copy(busy = false, formError = message(t, "Сервис не проверил данные. Попробуйте ещё раз.")) }
                refreshCaptcha()
            }
        }
    }

    /** Step 2: the final submission, only after the user has seen the verified data. */
    fun send() {
        val s = _state.value
        val verification = s.verification ?: return
        if (s.busy || s.submitUncertain) return
        _state.update { it.copy(busy = true, formError = null) }
        viewModelScope.launch {
            try {
                val result = gateway.submit(verification)
                reminderStore.markSubmitted(verification.request.accountNumber)
                if (s.remember) savePrefill(verification.request) else clearPrefill()
                _state.update { it.copy(busy = false, step = GuestStep.DONE, result = result) }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                val uncertain = t is IOException || t is BackendCompatibilityException ||
                    (t is BackendHttpException && t.status >= 500)
                _state.update {
                    it.copy(
                        busy = false,
                        submitUncertain = uncertain,
                        formError = if (uncertain) {
                            "Связь прервалась после отправки. Показания могли быть приняты — не отправляйте повторно, проверьте позже в личном кабинете или по телефону."
                        } else {
                            (t as? BackendOperationException)?.message ?: message(t, "Сервис не принял показания.")
                        },
                    )
                }
            }
        }
    }

    /** Back from the confirmation: the used CAPTCHA is spent, so a fresh one is loaded. */
    fun edit() {
        if (_state.value.busy) return
        _state.update { it.copy(step = GuestStep.FORM, verification = null, formError = null, submitUncertain = false) }
        refreshCaptcha()
    }

    fun startOver() {
        _state.update {
            GuestReadingsUiState(tariff = tariffStore.current(), remember = it.remember)
        }
        gateway.resetSession()
        load()
    }

    override fun onCleared() {
        gateway.resetSession()
        super.onCleared()
    }

    private fun scheduleMeters(immediate: Boolean = false) {
        metersJob?.cancel()
        val s = _state.value
        val branch = s.branch ?: return
        val complete = branch.accountLength?.let { s.account.length == it } ?: (s.account.length >= 6)
        if (!complete) return
        metersJob = viewModelScope.launch {
            if (!immediate) delay(500)
            _state.update { it.copy(metersLoading = true, metersError = null) }
            try {
                val meters = gateway.loadMeters(s.account, branch)
                _state.update {
                    if (it.account != s.account || it.branch != branch) it
                    else it.copy(metersLoading = false, metersChecked = true, meters = meters, meter = meters.singleOrNull())
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                // The site also continues without a meter list (equipmUuid stays empty).
                _state.update {
                    it.copy(metersLoading = false, metersChecked = true, metersError = message(t, "Не удалось получить список счётчиков."))
                }
            }
        }
    }

    private fun message(t: Throwable, fallback: String) = UserFacingErrorMapper.message(
        error = t,
        fallback = fallback,
        networkFallback = "Нет связи с сервисом ЧМНГ. Проверьте интернет и повторите.",
        compatibilityFallback = "Сервис ЧМНГ запросил дополнительную проверку или изменил форму. Попробуйте позже или откройте сайт.",
    )

    private data class Prefill(val branchId: String, val management: String?, val account: String)

    private fun readPrefill(): Prefill? = runCatching {
        secureStore.get(PREFILL_KEY)?.split('\n')?.takeIf { it.size == 3 }?.let { (b, m, a) ->
            Prefill(b, m.ifBlank { null }, a.filter(Char::isDigit))
        }
    }.getOrNull()

    private fun savePrefill(request: GuestReadingRequest) {
        runCatching {
            secureStore.put(PREFILL_KEY, listOf(request.branch.id, request.management?.label.orEmpty(), request.accountNumber).joinToString("\n"))
        }
    }

    private fun clearPrefill() { runCatching { secureStore.remove(PREFILL_KEY) } }

    private companion object { const val PREFILL_KEY = "guest_readings_prefill_v1" }
}
