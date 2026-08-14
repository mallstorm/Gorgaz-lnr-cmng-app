package app.gaslk.core.session

import app.gaslk.core.network.*
import app.gaslk.core.security.BiometricSettingsStore
import app.gaslk.core.security.PrivateFilesCleaner
import app.gaslk.core.database.DashboardCacheStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException

sealed interface AppSessionState {
    data object Booting : AppSessionState
    data object Guest : AppSessionState
    data object Locked : AppSessionState
    data object Validating : AppSessionState
    data object Authenticated : AppSessionState
    data object AuthenticatedOffline : AppSessionState
    data object Expired : AppSessionState
    data class CompatibilityError(val message: String) : AppSessionState
}

/** Single source of truth for the application-level login/session lifecycle. */
class SessionCoordinator(
    private val cookieJar: PersistentCookieJar,
    private val authGateway: AuthGateway,
    private val profileGateway: ProfileGateway,
    private val biometricSettings: BiometricSettingsStore,
    private val dashboardCache: DashboardCacheStore,
    private val privateFiles: PrivateFilesCleaner,
) {
    private val _state = MutableStateFlow<AppSessionState>(AppSessionState.Booting)
    val state = _state.asStateFlow()

    suspend fun bootstrap() {
        if (!cookieJar.hasCookiesFor()) {
            _state.value = AppSessionState.Guest
            return
        }
        if (biometricSettings.isEnabled()) {
            _state.value = AppSessionState.Locked
            return
        }
        validateStoredSession()
    }

    suspend fun onBiometricUnlocked() {
        if (!cookieJar.hasCookiesFor()) {
            _state.value = AppSessionState.Guest
            return
        }
        validateStoredSession()
    }

    fun onAuthenticated() { _state.value = AppSessionState.Authenticated }

    suspend fun validateStoredSession() {
        _state.value = AppSessionState.Validating
        try {
            profileGateway.loadDashboard()
            _state.value = AppSessionState.Authenticated
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            when (t) {
                is SessionExpiredException -> expire()
                is BackendCompatibilityException -> _state.value = AppSessionState.CompatibilityError(
                    "Формат личного кабинета изменился или сервис запросил дополнительную проверку.",
                )
                is IOException -> _state.value = AppSessionState.AuthenticatedOffline
                is BackendHttpException -> if (t.status >= 500) _state.value = AppSessionState.AuthenticatedOffline
                    else _state.value = AppSessionState.CompatibilityError("Сервис вернул код ${t.status} при проверке сессии.")
                else -> _state.value = AppSessionState.AuthenticatedOffline
            }
        }
    }

    suspend fun onSessionExpired() { expire() }

    suspend fun onLoggedOut() {
        authGateway.clearLocalSession()
        clearPrivateData()
        _state.value = AppSessionState.Guest
    }

    private suspend fun expire() {
        authGateway.clearLocalSession()
        clearPrivateData()
        _state.value = AppSessionState.Expired
    }

    private suspend fun clearPrivateData() {
        runCatching { dashboardCache.clear() }
        privateFiles.clear()
    }
}
