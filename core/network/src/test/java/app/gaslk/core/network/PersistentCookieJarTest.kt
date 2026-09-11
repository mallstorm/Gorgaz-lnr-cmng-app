package app.gaslk.core.network

import kotlinx.serialization.json.Json
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersistentCookieJarTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val disk = linkedMapOf<String, String>()

    private fun newJar(
        writeResult: Boolean = true,
        onWrite: (() -> Unit)? = null,
    ) = PersistentCookieJar(
        json = json,
        read = { key -> disk[key] },
        write = { key, value ->
            onWrite?.invoke()
            if (writeResult) disk[key] = value
            writeResult
        },
        remove = { key -> disk.remove(key); true },
    )

    @Test
    fun phpSessionCookieSurvivesProcessRestart() {
        val url = "https://luganskgaz.chmng.ru/lk/profile.php".toHttpUrl()
        val sessionCookie = checkNotNull(
            Cookie.parse(url, "PHPSESSID=session-fixture; Path=/; Secure; HttpOnly"),
        )
        val bitrixCookie = checkNotNull(
            Cookie.parse(url, "BITRIX_SM_LOGIN=fixture%40example.invalid; Path=/; Secure"),
        )

        newJar().saveFromResponse(url, listOf(sessionCookie, bitrixCookie))

        // Simulate a killed Android process: all in-memory Cookie objects disappear and a brand
        // new PersistentCookieJar is created from the encrypted persisted snapshot.
        val restored = newJar().loadForRequest(url)

        assertEquals(2, restored.size)
        assertTrue(restored.any { it.name == "PHPSESSID" && it.value == "session-fixture" })
        assertTrue(restored.any { it.name == "BITRIX_SM_LOGIN" })
    }

    @Test
    fun lkScopedRememberCookieRestoresWithoutPhpSession() {
        val url = "https://luganskgaz.chmng.ru/lk/profile.php".toHttpUrl()
        val remembered = checkNotNull(Cookie.parse(url,
            "BITRIX_SM_UIDH=remember-fixture; Path=/lk/; Max-Age=2592000; Secure; HttpOnly"))
        newJar().saveFromResponse(url, listOf(remembered))
        assertTrue(newJar().hasCookiesFor())
        assertEquals("remember-fixture", newJar().loadForRequest(url).single().value)
    }

    @Test
    fun expiredPhpSessionDoesNotDeleteRememberCookie() {
        val url = "https://luganskgaz.chmng.ru/lk/profile.php".toHttpUrl()
        val jar = newJar()
        jar.saveFromResponse(url, listOf(
            checkNotNull(Cookie.parse(url, "PHPSESSID=old; Path=/; Secure")),
            checkNotNull(Cookie.parse(url, "BITRIX_SM_UIDH=remember; Path=/; Max-Age=2592000; Secure")),
        ))
        jar.saveFromResponse(url, listOf(checkNotNull(Cookie.parse(url,
            "PHPSESSID=deleted; Path=/; Max-Age=0; Secure"))))
        val restored = newJar().loadForRequest(url)
        assertEquals(1, restored.size)
        assertEquals("BITRIX_SM_UIDH", restored.single().name)
    }

    @Test
    fun pathSpecificSessionIsSentBeforeRootSession() {
        val url = "https://luganskgaz.chmng.ru/lk/profile.php".toHttpUrl()
        newJar().saveFromResponse(url, listOf(
            checkNotNull(Cookie.parse(url, "PHPSESSID=root; Path=/; Secure")),
            checkNotNull(Cookie.parse(url, "PHPSESSID=lk; Path=/lk/; Secure")),
        ))
        assertEquals(listOf("lk", "root"), newJar().loadForRequest(url).map { it.value })
    }

    @Test
    fun saveDoesNotReturnBeforeDurableWriteCompletes() {
        val url = "https://luganskgaz.chmng.ru/lk/".toHttpUrl()
        val cookie = checkNotNull(Cookie.parse(url, "PHPSESSID=fixture; Path=/; Secure"))
        var committed = false
        val jar = newJar(onWrite = { committed = true })

        jar.saveFromResponse(url, listOf(cookie))

        assertTrue(committed)
        assertTrue(disk.isNotEmpty())
    }

    @Test
    fun logoutClearIsVisibleToNextProcess() {
        val url = "https://luganskgaz.chmng.ru/lk/".toHttpUrl()
        val cookie = checkNotNull(Cookie.parse(url, "PHPSESSID=fixture; Path=/; Secure"))
        val jar = newJar()
        jar.saveFromResponse(url, listOf(cookie))
        assertTrue(jar.hasCookiesFor(url))

        jar.clear()

        assertFalse(newJar().hasCookiesFor(url))
        assertTrue(disk.isEmpty())
    }

    @Test(expected = IllegalStateException::class)
    fun persistenceFailureCannotSilentlyExposeAuthenticatedState() {
        val url = "https://luganskgaz.chmng.ru/lk/".toHttpUrl()
        val cookie = checkNotNull(Cookie.parse(url, "PHPSESSID=fixture; Path=/; Secure"))

        newJar(writeResult = false).saveFromResponse(url, listOf(cookie))
    }
}

