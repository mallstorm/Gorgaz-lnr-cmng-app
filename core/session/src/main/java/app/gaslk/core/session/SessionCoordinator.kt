package app.gaslk.core.session

import app.gaslk.core.database.DashboardCacheStore
import app.gaslk.core.database.WidgetSnapshotStore
import app.gaslk.core.network.*
import app.gaslk.core.security.BiometricSettingsStore
import app.gaslk.core.security.EncryptedCredentialStore
import app.gaslk.core.security.PrivateFilesCleaner
import app.gaslk.core.security.RelockPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException

sealed interface AppSessionState {
    data object Booting : AppSessionState
    data object Guest : AppSessionState
    data class Locked(val resume: AppSessionState? = null) : AppSessionState
    data object Validating : AppSessionState
    data object Authenticated : AppSessionState
    data object AuthenticatedOffline : AppSessionState
    data object Expired : AppSessionState
    data class CompatibilityError(val message: String) : AppSessionState
}

/** Dependencies are separated so lifecycle transitions can be tested without Android or a live account. */
internal interface SessionActions {
    fun hasCookies(): Boolean
    fun hasSavedCredentials(): Boolean
    fun biometricEnabled(): Boolean
    fun timeoutSeconds(): Int
    fun clearSelection()
    fun clearSession()
    fun clearSavedCredentials()
    suspend fun validate()
    suspend fun reauthenticate(): Boolean
    suspend fun clearPrivateData()
}

/** Remote authentication and the local screen lock have independent lifecycles. */
class SessionCoordinator internal constructor(private val actions: SessionActions) {
    constructor(
        cookieJar: PersistentCookieJar,
        authGateway: AuthGateway,
        profileGateway: ProfileGateway,
        biometricSettings: BiometricSettingsStore,
        credentialStore: EncryptedCredentialStore,
        dashboardCache: DashboardCacheStore,
        widgetSnapshot: WidgetSnapshotStore,
        privateFiles: PrivateFilesCleaner,
        accountSelection: AccountSelectionContext,
    ) : this(object : SessionActions {
        override fun hasCookies() = cookieJar.hasCookiesFor()
        override fun hasSavedCredentials() = credentialStore.hasCredentials()
        override fun biometricEnabled() = biometricSettings.isEnabled()
        override fun timeoutSeconds() = biometricSettings.relockTimeoutSeconds()
        override fun clearSelection() = accountSelection.clear()
        override fun clearSession() = authGateway.clearLocalSession()
        override fun clearSavedCredentials() { credentialStore.clear() }
        override suspend fun validate() { profileGateway.loadDashboard() }
        override suspend fun reauthenticate(): Boolean {
            val saved = credentialStore.load() ?: return false
            authGateway.login(saved.login, saved.password)
            return true
        }
        override suspend fun clearPrivateData() {
            runCatching { dashboardCache.clear() }
            widgetSnapshot.clear()
            privateFiles.clear()
        }
    })

    private val _state = MutableStateFlow<AppSessionState>(AppSessionState.Booting)
    val state = _state.asStateFlow()
    private var backgroundedAtMillis: Long? = null
    private var generation = 0L

    suspend fun bootstrap() {
        if (_state.value != AppSessionState.Booting) return
        if (!actions.hasCookies() && !actions.hasSavedCredentials()) {
            actions.clearSelection()
            _state.value = AppSessionState.Guest
            return
        }
        if (actions.biometricEnabled()) {
            // Cold process: there is no in-memory authenticated screen to resume.
            _state.value = AppSessionState.Locked()
            return
        }
        if (actions.hasCookies()) validateStoredSession() else restoreSavedCredentials()
    }

    suspend fun onBiometricUnlocked() {
        val locked = _state.value as? AppSessionState.Locked ?: return
        backgroundedAtMillis = null
        locked.resume?.let {
            // A local lock does not expire cookies, clear the account, or contact the server.
            if (it == AppSessionState.Expired && actions.hasSavedCredentials()) {
                restoreSavedCredentials()
            } else {
                _state.value = it
            }
            return
        }
        if (!actions.hasCookies() && !actions.hasSavedCredentials()) {
            actions.clearSelection()
            _state.value = AppSessionState.Guest
            return
        }
        if (actions.hasCookies()) validateRemote() else restoreSavedCredentials()
    }

    fun onAuthenticated() {
        generation++
        backgroundedAtMillis = null
        actions.clearSelection()
        _state.value = AppSessionState.Authenticated
    }

    fun onAppBackgrounded(nowMillis: Long = System.currentTimeMillis()) {
        if (isAuthenticated(_state.value)) backgroundedAtMillis = nowMillis
    }

    fun onAppForegrounded(nowMillis: Long = System.currentTimeMillis()) {
        val backgroundedAt = backgroundedAtMillis ?: return
        backgroundedAtMillis = null
        val current = _state.value
        if (!isAuthenticated(current)) return
        if (RelockPolicy.shouldRelock(
                enabled = actions.biometricEnabled(),
                timeoutSeconds = actions.timeoutSeconds(),
                backgroundedAtMillis = backgroundedAt,
                foregroundedAtMillis = nowMillis,
            )
        ) {
            _state.value = AppSessionState.Locked(resume = current)
        }
    }

    suspend fun validateStoredSession() {
        // A retry callback cannot bypass the fingerprint gate.
        if (_state.value is AppSessionState.Locked) {
            // Only the successful biometric callback can enter validation for a cold start.
            return
        }
        validateRemote()
    }

    private suspend fun validateRemote() {
        val attempt = ++generation
        _state.value = AppSessionState.Validating
        try {
            actions.validate()
            if (attempt == generation) _state.value = AppSessionState.Authenticated
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            if (attempt != generation) return
            when (t) {
                is SessionExpiredException -> recoverExpiredSession(attempt)
                is BackendCompatibilityException -> _state.value = AppSessionState.CompatibilityError(
                    "Формат личного кабинета изменился или сервис запросил дополнительную проверку.",
                )
                is IOException -> _state.value = AppSessionState.AuthenticatedOffline
                is BackendHttpException -> if (t.status >= 500) {
                    _state.value = AppSessionState.AuthenticatedOffline
                } else {
                    _state.value = AppSessionState.CompatibilityError(
                        "Сервис не смог подтвердить сохранённую сессию.",
                    )
                }
                else -> _state.value = AppSessionState.AuthenticatedOffline
            }
        }
    }

    suspend fun onSessionExpired() {
        // Several visible features may observe the same expired cookie at once. The first one
        // owns recovery; later callbacks must not clear cookies in the middle of that login.
        if (_state.value == AppSessionState.Validating) return
        if (_state.value is AppSessionState.Locked) {
            generation++
            backgroundedAtMillis = null
            _state.value = AppSessionState.Locked(AppSessionState.Expired)
            return
        }
        recoverExpiredSession(++generation)
    }

    suspend fun onLoggedOut() {
        generation++
        backgroundedAtMillis = null
        actions.clearSelection()
        actions.clearSession()
        actions.clearSavedCredentials()
        actions.clearPrivateData()
        _state.value = AppSessionState.Guest
    }

    private suspend fun restoreSavedCredentials() {
        recoverExpiredSession(++generation)
    }

    private suspend fun recoverExpiredSession(attempt: Long) {
        if (attempt != generation) return
        if (!actions.hasSavedCredentials()) {
            expirePermanently()
            return
        }
        _state.value = AppSessionState.Validating
        actions.clearSession()
        try {
            if (!actions.reauthenticate()) {
                actions.clearSavedCredentials()
                expirePermanently()
                return
            }
            if (attempt == generation) {
                actions.clearSelection()
                _state.value = AppSessionState.Authenticated
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            if (attempt != generation) return
            when (t) {
                is AuthenticationRejectedException -> {
                    actions.clearSavedCredentials()
                    expirePermanently()
                }
                is BackendCompatibilityException -> _state.value = AppSessionState.CompatibilityError(
                    "Сервис запросил дополнительную проверку, поэтому автоматический вход временно недоступен.",
                )
                is IOException -> _state.value = AppSessionState.AuthenticatedOffline
                is BackendHttpException -> if (t.status >= 500) {
                    _state.value = AppSessionState.AuthenticatedOffline
                } else {
                    _state.value = AppSessionState.CompatibilityError(
                        "Сервис не смог восстановить сохранённый вход.",
                    )
                }
                else -> _state.value = AppSessionState.AuthenticatedOffline
            }
        }
    }

    private suspend fun expirePermanently() {
        val wasLocked = _state.value is AppSessionState.Locked
        generation++
        backgroundedAtMillis = null
        actions.clearSelection()
        actions.clearSession()
        actions.clearPrivateData()
        // A late server response must not dismiss an active local lock.
        _state.value = if (wasLocked) AppSessionState.Locked(AppSessionState.Expired) else AppSessionState.Expired
    }

    private fun isAuthenticated(state: AppSessionState) =
        state == AppSessionState.Authenticated || state == AppSessionState.AuthenticatedOffline
}
