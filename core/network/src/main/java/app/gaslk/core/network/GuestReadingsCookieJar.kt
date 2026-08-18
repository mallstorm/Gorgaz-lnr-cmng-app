package app.gaslk.core.network

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

/**
 * Process-memory-only cookie jar for the unauthenticated public readings flow.
 * It is deliberately separate from PersistentCookieJar and never writes to disk.
 */
class GuestReadingsCookieJar : CookieJar {
    private val cookies = mutableListOf<Cookie>()

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        purgeExpired()
        cookies.forEach { incoming ->
            this.cookies.removeAll { stored ->
                stored.name == incoming.name &&
                    stored.domain == incoming.domain &&
                    stored.path == incoming.path
            }
            if (incoming.expiresAt > System.currentTimeMillis()) {
                this.cookies += incoming
            }
        }
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        purgeExpired()
        return cookies.filter { it.matches(url) }
    }

    @Synchronized
    fun clear() {
        cookies.clear()
    }

    private fun purgeExpired() {
        val now = System.currentTimeMillis()
        cookies.removeAll { it.expiresAt <= now }
    }
}
