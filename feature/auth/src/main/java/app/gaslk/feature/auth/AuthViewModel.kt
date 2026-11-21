package app.gaslk.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.network.AuthGateway
import app.gaslk.core.network.UserFacingErrorMapper
import app.gaslk.core.security.EncryptedCredentialStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AuthMode { LOGIN, REGISTER, RECOVER }

data class AuthUiState(
    val mode: AuthMode = AuthMode.LOGIN,
    val login: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val phone: String = "",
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
class AuthViewModel @Inject constructor(
    private val gateway: AuthGateway,
    private val dashboardRepository: DashboardRepository,
    private val credentialStore: EncryptedCredentialStore,
) : ViewModel() {
    private val _state = MutableStateFlow(AuthUiState())
    val state = _state.asStateFlow()
    private val _effects = Channel<AuthEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    fun setMode(mode: AuthMode) {
        _state.update { it.copy(mode = mode, error = null, info = null, password = "", passwordRetype = "", captchaWord = "") }
    }

    fun setLogin(value: String) = _state.update { it.copy(login = value, error = null, info = null) }
    fun setFirstName(value: String) = _state.update { it.copy(firstName = value.take(100), error = null) }
    fun setLastName(value: String) = _state.update { it.copy(lastName = value.take(100), error = null) }
    fun setPhone(value: String) = _state.update { it.copy(phone = value.take(32), error = null) }
    fun setPassword(value: String) = _state.update { it.copy(password = value, error = null) }
    fun setPasswordRetype(value: String) = _state.update { it.copy(passwordRetype = value, error = null) }
    fun setCaptchaWord(value: String) = _state.update { it.copy(captchaWord = value.take(16), error = null) }
    fun setConsent(value: Boolean) = _state.update { it.copy(consent = value, error = null) }
    fun togglePassword() = _state.update { it.copy(passwordVisible = !it.passwordVisible) }

    fun refreshCaptcha() {
        val current = _state.value
        if (current.captchaLoading) return
        viewModelScope.launch {
            _state.update { it.copy(captchaLoading = true, error = null) }
            try {
                val challenge = gateway.loadRegistrationCaptcha()
                _state.update { it.copy(captchaLoading = false, captchaCode = challenge.code, captchaBytes = challenge.imageBytes, captchaWord = "") }
            } catch (error: Throwable) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                _state.update { it.copy(captchaLoading = false, error = mapError(error)) }
            }
        }
    }

    fun submit() = when (_state.value.mode) {
        AuthMode.LOGIN -> submitLogin()
        AuthMode.REGISTER -> submitRegistration()
        AuthMode.RECOVER -> submitRecovery()
    }

    private fun submitLogin() {
        val state = _state.value
        if (state.submitting) return
        if (state.login.isBlank() || state.password.isBlank()) {
            _state.update { it.copy(error = "Введите логин и пароль") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(submitting = true, error = null, info = null) }
            try {
                val confirmed = gateway.login(state.login, state.password)
                val credentialsStored = runCatching {
                    credentialStore.save(state.login, state.password)
                }.getOrElse {
                    gateway.clearLocalSession()
                    throw IllegalStateException("Не удалось зашифровать данные автоматического входа", it)
                }
                if (!credentialsStored) {
                    // Do not leave an authenticated cookie behind when the user was promised a
                    // durable automatic login but the encrypted write could not be committed.
                    gateway.clearLocalSession()
                    error("Не удалось безопасно сохранить данные для автоматического входа")
                }
                dashboardRepository.seedAuthenticated(confirmed)
                _state.update { it.copy(password = "", submitting = false) }
                _effects.send(AuthEffect.Authenticated)
            } catch (error: Throwable) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                _state.update { it.copy(submitting = false, error = mapError(error)) }
            }
        }
    }

    private fun submitRegistration() {
        val state = _state.value
        val validation = when {
            state.firstName.isBlank() -> "Укажите имя"
            state.lastName.isBlank() -> "Укажите фамилию"
            state.phone.isBlank() -> "Укажите телефон"
            state.login.isBlank() -> "Укажите e-mail"
            !state.login.contains('@') -> "Проверьте e-mail"
            state.firstName.trim().length < 2 -> "Имя должно содержать минимум 2 символа"
            state.lastName.trim().length < 2 -> "Фамилия должна содержать минимум 2 символа"
            state.phone.filter(Char::isDigit).length < 10 -> "Проверьте номер телефона"
            state.password.length < 6 -> "Пароль должен содержать не менее 6 символов"
            state.password != state.passwordRetype -> "Пароли не совпадают"
            !state.consent -> "Для регистрации необходимо согласие на обработку персональных данных"
            else -> null
        }
        if (validation != null) {
            _state.update { it.copy(error = validation) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(submitting = true, error = null, info = null) }
            try {
                val result = gateway.register(
                    state.firstName,
                    state.lastName,
                    state.login,
                    state.phone,
                    state.password,
                    state.passwordRetype,
                    state.consent,
                )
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
            } catch (error: Throwable) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                _state.update { it.copy(submitting = false, error = mapError(error)) }
            }
        }
    }

    private fun submitRecovery() {
        val state = _state.value
        if (state.login.isBlank() || !state.login.contains('@')) {
            _state.update { it.copy(error = "Укажите e-mail аккаунта") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(submitting = true, error = null, info = null) }
            try {
                val result = gateway.recoverPassword(state.login)
                _state.update { it.copy(submitting = false, mode = AuthMode.LOGIN, info = result.message) }
            } catch (error: Throwable) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                _state.update { it.copy(submitting = false, error = mapError(error)) }
            }
        }
    }

    private fun mapError(error: Throwable): String {
        // Server validation texts ("Неверный логин или пароль", "Пользователь с таким e-mail уже
        // существует") are meant for the user; show them instead of a generic fallback.
        val serverText = (error as? app.gaslk.core.network.AuthenticationRejectedException)?.message
            ?: (error as? app.gaslk.core.network.BackendOperationException)?.message
        serverText?.takeIf { it.isNotBlank() && it != "Authentication rejected" }?.let { return it }
        return genericError(error)
    }

    private fun genericError(error: Throwable): String = UserFacingErrorMapper.message(
        error = error,
        fallback = "Не удалось выполнить операцию авторизации.",
        networkFallback = "Нет соединения с сервисом. Проверьте интернет и повторите попытку.",
        operationRejectedFallback = "Сервис не подтвердил операцию. Проверьте введённые данные и повторите попытку.",
        compatibilityFallback = "Сервис запросил дополнительную проверку или изменил формат. Требуется обновление приложения.",
        authenticationFallback = "Не удалось выполнить вход. Проверьте логин и пароль.",
    )
}
