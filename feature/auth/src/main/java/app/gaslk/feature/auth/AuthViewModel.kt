package app.gaslk.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gaslk.core.network.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

enum class AuthMode { LOGIN, REGISTER, RECOVER }

data class AuthUiState(
    val mode: AuthMode = AuthMode.LOGIN,
    val login: String = "",
    val password: String = "",
    val passwordRetype: String = "",
    val passwordVisible: Boolean = false,
    val captchaCode: String? = null,
    val captchaBytes: ByteArray? = null,
    val captchaWord: String = "",
    val consent: Boolean = false,
    val submitting: Boolean = false,
    val captchaLoading: Boolean = false,
    val error: String? = null,
    val info: String? = null,
)

sealed interface AuthEffect { data object Authenticated : AuthEffect }

@HiltViewModel
class AuthViewModel @Inject constructor(private val gateway: AuthGateway) : ViewModel() {
    private val _state = MutableStateFlow(AuthUiState())
    val state = _state.asStateFlow()
    private val _effects = Channel<AuthEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    fun setMode(mode: AuthMode) {
        _state.update { it.copy(mode = mode, error = null, info = null, password = "", passwordRetype = "", captchaWord = "") }
        if (mode == AuthMode.REGISTER) refreshCaptcha()
    }

    fun setLogin(v: String) = _state.update { it.copy(login = v, error = null, info = null) }
    fun setPassword(v: String) = _state.update { it.copy(password = v, error = null) }
    fun setPasswordRetype(v: String) = _state.update { it.copy(passwordRetype = v, error = null) }
    fun setCaptchaWord(v: String) = _state.update { it.copy(captchaWord = v.take(16), error = null) }
    fun setConsent(v: Boolean) = _state.update { it.copy(consent = v, error = null) }
    fun togglePassword() = _state.update { it.copy(passwordVisible = !it.passwordVisible) }

    fun refreshCaptcha() {
        val current = _state.value
        if (current.captchaLoading) return
        viewModelScope.launch {
            _state.update { it.copy(captchaLoading = true, error = null) }
            try {
                val challenge = gateway.loadRegistrationCaptcha()
                _state.update { it.copy(captchaLoading = false, captchaCode = challenge.code, captchaBytes = challenge.imageBytes, captchaWord = "") }
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(captchaLoading = false, error = mapError(e)) }
            }
        }
    }

    fun submit() = when (_state.value.mode) {
        AuthMode.LOGIN -> submitLogin()
        AuthMode.REGISTER -> submitRegistration()
        AuthMode.RECOVER -> submitRecovery()
    }

    private fun submitLogin() {
        val s = _state.value
        if (s.submitting) return
        if (s.login.isBlank() || s.password.isBlank()) {
            _state.update { it.copy(error = "Введите логин и пароль") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(submitting = true, error = null, info = null) }
            try {
                gateway.login(s.login, s.password)
                _state.update { it.copy(password = "", submitting = false) }
                _effects.send(AuthEffect.Authenticated)
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(submitting = false, error = mapError(e)) }
            }
        }
    }

    private fun submitRegistration() {
        val s = _state.value
        val error = when {
            s.login.isBlank() -> "Укажите e-mail"
            !s.login.contains('@') -> "Проверьте e-mail"
            s.password.length < 6 -> "Пароль должен содержать не менее 6 символов"
            s.password != s.passwordRetype -> "Пароли не совпадают"
            s.captchaCode.isNullOrBlank() || s.captchaBytes == null -> "Обновите CAPTCHA"
            s.captchaWord.isBlank() -> "Введите код с картинки"
            !s.consent -> "Для регистрации необходимо согласие на обработку персональных данных"
            else -> null
        }
        if (error != null) {
            _state.update { it.copy(error = error) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(submitting = true, error = null, info = null) }
            try {
                val result = gateway.register(s.login, s.password, s.passwordRetype, s.captchaCode!!, s.captchaWord, s.consent)
                _state.update {
                    it.copy(
                        mode = AuthMode.LOGIN,
                        password = "",
                        passwordRetype = "",
                        captchaWord = "",
                        submitting = false,
                        info = result.message,
                    )
                }
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(submitting = false, error = mapError(e)) }
                refreshCaptcha()
            }
        }
    }

    private fun submitRecovery() {
        val s = _state.value
        if (s.login.isBlank() || !s.login.contains('@')) {
            _state.update { it.copy(error = "Укажите e-mail аккаунта") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(submitting = true, error = null, info = null) }
            try {
                val result = gateway.recoverPassword(s.login)
                _state.update { it.copy(submitting = false, mode = AuthMode.LOGIN, info = result.message) }
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(submitting = false, error = mapError(e)) }
            }
        }
    }

    private fun mapError(e: Throwable): String = when (e) {
        is AuthenticationRejectedException -> e.message ?: "Неверный логин или пароль"
        is BackendOperationException -> e.message ?: "Сервис отклонил операцию"
        is BackendCompatibilityException -> "Сервис запросил дополнительную проверку или изменил формат. Нужна совместимость новой версии."
        is BackendHttpException -> "Сервис временно недоступен (код ${e.status})."
        is IOException -> "Нет соединения с сервисом. Проверьте интернет."
        else -> "Не удалось выполнить операцию."
    }
}
