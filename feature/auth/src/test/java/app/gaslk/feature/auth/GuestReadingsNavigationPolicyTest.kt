package app.gaslk.feature.auth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuestReadingsNavigationPolicyTest {
    @Test
    fun allowsOnlyHttpsChmngHosts() {
        assertTrue(
            GuestReadingsNavigationPolicy.isAllowed(
                "https://www.chmng.ru/pokazania/",
            ),
        )
        assertTrue(
            GuestReadingsNavigationPolicy.isAllowed(
                "https://luganskgaz.chmng.ru/consumer_lg/pay/",
            ),
        )

        assertFalse(
            GuestReadingsNavigationPolicy.isAllowed(
                "http://www.chmng.ru/pokazania/",
            ),
        )
        assertFalse(
            GuestReadingsNavigationPolicy.isAllowed(
                "https://evilchmng.ru/pokazania/",
            ),
        )
        assertFalse(
            GuestReadingsNavigationPolicy.isAllowed(
                "javascript:alert(1)",
            ),
        )
    }
}
