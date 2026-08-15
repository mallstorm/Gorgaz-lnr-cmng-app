package app.gaslk.core.network

import org.junit.Assert.assertEquals
import org.junit.Test

class BackendPageClassifierTest {
    @Test
    fun detectsReturnedLoginPageAsExpiredSessionState() {
        val html = resource("session_login_fixture.html")
        assertEquals(BackendPageKind.LOGIN, BackendPageClassifier.classify(html))
    }

    @Test
    fun detectsAntiBotPageBeforeDomainParser() {
        val html = resource("ddos_guard_fixture.html")
        assertEquals(BackendPageKind.DDOS_GUARD, BackendPageClassifier.classify(html))
    }

    @Test
    fun arbitraryContentIsLeftForDomainParser() {
        assertEquals(
            BackendPageKind.CONTENT,
            BackendPageClassifier.classify("<html><body><main>maintenance</main></body></html>"),
        )
    }

    private fun resource(name: String): String = requireNotNull(javaClass.classLoader?.getResource(name)).readText()
}
