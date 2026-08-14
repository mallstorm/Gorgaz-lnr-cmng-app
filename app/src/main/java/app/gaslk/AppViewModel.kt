package app.gaslk

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gaslk.core.session.AppSessionState
import app.gaslk.core.session.SessionCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppViewModel @Inject constructor(private val sessions: SessionCoordinator) : ViewModel() {
    val sessionState: StateFlow<AppSessionState> = sessions.state

    init { viewModelScope.launch { sessions.bootstrap() } }

    fun authenticated() = sessions.onAuthenticated()
    fun sessionExpired() { viewModelScope.launch { sessions.onSessionExpired() } }
    fun loggedOut() { viewModelScope.launch { sessions.onLoggedOut() } }
    fun biometricUnlocked() { viewModelScope.launch { sessions.onBiometricUnlocked() } }
    fun retryValidation() { viewModelScope.launch { sessions.validateStoredSession() } }
    fun appBackgrounded() = sessions.onAppBackgrounded()
    fun appForegrounded() = sessions.onAppForegrounded()
}
