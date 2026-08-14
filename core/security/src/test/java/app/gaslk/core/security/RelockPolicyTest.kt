package app.gaslk.core.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RelockPolicyTest {
    @Test
    fun locksAfterConfiguredTimeout() {
        assertTrue(
            RelockPolicy.shouldRelock(
                enabled = true,
                timeoutSeconds = 120,
                backgroundedAtMillis = 1_000L,
                foregroundedAtMillis = 121_000L,
            ),
        )
    }

    @Test
    fun staysUnlockedBeforeTimeout() {
        assertFalse(
            RelockPolicy.shouldRelock(
                enabled = true,
                timeoutSeconds = 120,
                backgroundedAtMillis = 1_000L,
                foregroundedAtMillis = 120_999L,
            ),
        )
    }

    @Test
    fun immediateModeLocksOnReturn() {
        assertTrue(
            RelockPolicy.shouldRelock(
                enabled = true,
                timeoutSeconds = 0,
                backgroundedAtMillis = 10_000L,
                foregroundedAtMillis = 10_000L,
            ),
        )
    }

    @Test
    fun disabledPolicyNeverLocks() {
        assertFalse(
            RelockPolicy.shouldRelock(
                enabled = false,
                timeoutSeconds = 0,
                backgroundedAtMillis = 0L,
                foregroundedAtMillis = 999_999L,
            ),
        )
    }
}
