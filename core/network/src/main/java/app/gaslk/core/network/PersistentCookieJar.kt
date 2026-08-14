package app.gaslk.core.network

import app.gaslk.core.security.EncryptedStringStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

class PersistentCookieJar(
    private val store: EncryptedStringStore,
    private val json: Json,
) : CookieJar {
    private val lock = Any()
    private val key = "cookies_v1"
    private val cookies = linkedMapOf<String, Cookie>()

    init { restore() }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) = synchronized(lock) {
        removeExpired()
        cookies.forEach { cookie ->
            val id = cookieId(cookie)
            if (cookie.expiresAt <= System.currentTimeMillis()) this.cookies.remove(id)
            else this.cookies[id] = cookie
        }
        persist()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = synchronized(lock) {
        removeExpired()
        cookies.values.filter { it.matches(url) }
    }

    fun hasCookiesFor(url: HttpUrl = BackendConfig.baseUrl): Boolean = synchronized(lock) {
        loadForRequest(url).isNotEmpty()
    }

    fun clear() = synchronized(lock) {
        cookies.clear()
        store.remove(key)
    }

    private fun restore() = synchronized(lock) {
        val raw = store.get(key) ?: return@synchronized
        runCatching {
            json.decodeFromString(ListSerializer(StoredCookie.serializer()), raw)
                .mapNotNull(StoredCookie::toCookie)
                .forEach { cookies[cookieId(it)] = it }
        }.onFailure {
            cookies.clear()
            store.remove(key)
        }
        removeExpired()
    }

    private fun persist() {
        val payload = cookies.values.map(StoredCookie::from)
        store.put(key, json.encodeToString(ListSerializer(StoredCookie.serializer()), payload))
    }

    private fun removeExpired() {
        val now = System.currentTimeMillis()
        val it = cookies.iterator()
        while (it.hasNext()) if (it.next().value.expiresAt <= now) it.remove()
    }

    private fun cookieId(c: Cookie) = "${c.name}|${c.domain}|${c.path}"
}

@Serializable
private data class StoredCookie(
    val name: String,
    val value: String,
    val expiresAt: Long,
    val domain: String,
    val path: String,
    val secure: Boolean,
    val httpOnly: Boolean,
    val hostOnly: Boolean,
) {
    fun toCookie(): Cookie? = runCatching {
        Cookie.Builder()
            .name(name)
            .value(value)
            .expiresAt(expiresAt)
            .path(path)
            .apply {
                if (this@StoredCookie.hostOnly) hostOnlyDomain(this@StoredCookie.domain)
                else domain(this@StoredCookie.domain)
                if (this@StoredCookie.secure) secure()
                if (this@StoredCookie.httpOnly) httpOnly()
            }
            .build()
    }.getOrNull()

    companion object {
        fun from(c: Cookie) = StoredCookie(
            c.name, c.value, c.expiresAt, c.domain, c.path, c.secure, c.httpOnly, c.hostOnly,
        )
    }
}
