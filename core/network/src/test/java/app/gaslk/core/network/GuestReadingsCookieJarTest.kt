package app.gaslk.core.network

import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuestReadingsCookieJarTest {
    @Test fun keepsGuestCookiesOnlyInMemoryAndCanClearThem() {
        val jar = GuestReadingsCookieJar()
        val url = "https://www.chmng.ru/pokazania/".toHttpUrl()
        val cookie = checkNotNull(Cookie.parse(url, "PHPSESSID=fixture; Path=/; Secure"))

        jar.saveFromResponse(url, listOf(cookie))
        assertEquals("fixture", jar.loadForRequest(url).single().value)
        jar.clear()
        assertTrue(jar.loadForRequest(url).isEmpty())
    }
}
