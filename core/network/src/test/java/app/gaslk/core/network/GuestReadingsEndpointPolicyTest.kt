package app.gaslk.core.network

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuestReadingsEndpointPolicyTest {
    @Test fun allowsOfficialHost() {
        assertTrue(GuestReadingsEndpointPolicy.isAllowed("https://www.chmng.ru/pokazania/".toHttpUrl()))
    }

    @Test fun allowsOfficialSubdomain() {
        assertTrue(GuestReadingsEndpointPolicy.isAllowed("https://captcha.chmng.ru/image".toHttpUrl()))
    }

    @Test fun rejectsHttp() {
        assertFalse(GuestReadingsEndpointPolicy.isAllowed("http://www.chmng.ru/pokazania/".toHttpUrl()))
    }

    @Test fun rejectsLookalikeDomain() {
        assertFalse(GuestReadingsEndpointPolicy.isAllowed("https://chmng.ru.example.com/pokazania/".toHttpUrl()))
    }
}
