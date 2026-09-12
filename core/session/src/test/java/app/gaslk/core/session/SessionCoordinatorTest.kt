package app.gaslk.core.session

import app.gaslk.core.network.SessionExpiredException
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SessionCoordinatorTest {
    private class FakeActions : SessionActions {
        var cookies = true
        var biometrics = true
        var timeout = 0
        var validations = 0
        var clears = 0
        var selectionsCleared = 0
        var dataCleared = 0
        var validation: suspend () -> Unit = {}
        override fun hasCookies() = cookies
        override fun biometricEnabled() = biometrics
        override fun timeoutSeconds() = timeout
        override fun clearSelection() { selectionsCleared++ }
        override fun clearSession() { clears++; cookies = false }
        override suspend fun validate() { validations++; validation() }
        override suspend fun clearPrivateData() { dataCleared++ }
    }

    private fun lock(s: SessionCoordinator) {
        s.onAppBackgrounded(1_000)
        s.onAppForegrounded(1_000)
        assertTrue(s.state.value is AppSessionState.Locked)
    }

    @Test fun immediateLockAndFingerprintPreserveLoginWithoutServerRequest() = runBlocking {
        val a = FakeActions()
        val s = SessionCoordinator(a)
        s.onAuthenticated()
        // Any accidental server validation would expire this otherwise active local session.
        a.validation = { throw SessionExpiredException() }
        repeat(5) {
            lock(s)
            s.onBiometricUnlocked()
            assertEquals(AppSessionState.Authenticated, s.state.value)
        }
        assertEquals(0, a.validations)
        assertEquals(0, a.clears)
        assertEquals(0, a.dataCleared)
        assertEquals(1, a.selectionsCleared) // Only the initial login resets object selection.
    }

    @Test fun fingerprintCancelLeavesCabinetLocked() {
        val s = SessionCoordinator(FakeActions())
        s.onAuthenticated()
        lock(s)
        s.onAppBackgrounded(2_000)
        s.onAppForegrounded(3_000)
        assertEquals(AppSessionState.Locked(AppSessionState.Authenticated), s.state.value)
    }

    @Test fun offlineCabinetSurvivesLocalLock() = runBlocking {
        val a = FakeActions().apply { biometrics = false; validation = { throw IOException() } }
        val s = SessionCoordinator(a)
        s.bootstrap()
        assertEquals(AppSessionState.AuthenticatedOffline, s.state.value)
        a.biometrics = true
        lock(s)
        s.onBiometricUnlocked()
        assertEquals(AppSessionState.AuthenticatedOffline, s.state.value)
        assertEquals(1, a.validations)
        assertEquals(0, a.clears)
    }

    @Test fun coldStartRequiresFingerprintThenOneServerValidation() = runBlocking {
        val a = FakeActions()
        val s = SessionCoordinator(a)
        s.bootstrap()
        assertEquals(AppSessionState.Locked(), s.state.value)
        s.validateStoredSession() // Retry cannot bypass local authentication.
        assertEquals(0, a.validations)
        s.onBiometricUnlocked()
        assertEquals(AppSessionState.Authenticated, s.state.value)
        assertEquals(1, a.validations)
    }

    @Test fun realServerExpiryOnColdStartStillRequiresLogin() = runBlocking {
        val a = FakeActions().apply { validation = { throw SessionExpiredException() } }
        val s = SessionCoordinator(a)
        s.bootstrap()
        s.onBiometricUnlocked()
        assertEquals(AppSessionState.Expired, s.state.value)
        assertEquals(1, a.clears)
    }

    @Test fun explicitLogoutCannotBeUndoneByLateFingerprintCallback() = runBlocking {
        val a = FakeActions()
        val s = SessionCoordinator(a)
        s.onAuthenticated()
        lock(s)
        s.onLoggedOut()
        s.onBiometricUnlocked()
        assertEquals(AppSessionState.Guest, s.state.value)
        assertEquals(1, a.clears)
        assertEquals(0, a.validations)
    }

    @Test fun lateExpiryDoesNotDismissFingerprintGate() = runBlocking {
        val a = FakeActions()
        val s = SessionCoordinator(a)
        s.onAuthenticated()
        lock(s)
        s.onSessionExpired()
        assertEquals(AppSessionState.Locked(AppSessionState.Expired), s.state.value)
        s.onBiometricUnlocked()
        assertEquals(AppSessionState.Expired, s.state.value)
    }

    @Test fun lateValidationCannotRestoreLoggedOutAccount() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val a = FakeActions().apply {
            biometrics = false
            validation = { entered.complete(Unit); finish.await() }
        }
        val s = SessionCoordinator(a)
        val job = launch { s.bootstrap() }
        entered.await()
        s.onLoggedOut()
        finish.complete(Unit)
        job.join()
        assertEquals(AppSessionState.Guest, s.state.value)
    }
}
