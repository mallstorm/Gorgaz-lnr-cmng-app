package app.gaslk.core.network

import app.gaslk.core.security.EncryptedStringStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

class PersistentCookieJar private constructor(
    private val persistence: CookiePersistence,
    private val json: Json,
) : CookieJar {
    constructor(store: EncryptedStringStore, json: Json) : this(
        persistence = EncryptedCookiePersistence(store),
        json = json,
    )

    internal constructor(
        json: Json,
        read: (String) -> String?,
        write: (String, String) -> Boolean,
        remove: (String) -> Boolean,
    ) : this(
        persistence = LambdaCookiePersistence(read, write, remove),
        json = json,
    )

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
        persistDurably()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = synchronized(lock) {
        removeExpired()
        cookies.values.filter { it.matches(url) }.sortedByDescending { it.path.length }
    }

    fun hasCookiesFor(url: HttpUrl = BackendConfig.baseUrl.resolve("/lk/profile.php")!!): Boolean = synchronized(lock) {
        removeExpired()
        cookies.values.any { it.matches(url) }
    }

    /**
     * Forces the current encrypted cookie snapshot to disk before an authenticated UI state is
     * exposed. Normally saveFromResponse() has already done this; the explicit checkpoint makes
     * the lifecycle contract clear and testable.
     */
    fun checkpoint() = synchronized(lock) {
        removeExpired()
        persistDurably()
    }

    fun clear() = synchronized(lock) {
        cookies.clear()
        check(persistence.remove(key)) { "Unable to durably clear persisted session cookies" }
    }

    private fun restore() = synchronized(lock) {
        val raw = persistence.read(key) ?: return@synchronized
        runCatching {
            json.decodeFromString(ListSerializer(StoredCookie.serializer()), raw)
                .mapNotNull(StoredCookie::toCookie)
                .forEach { cookies[cookieId(it)] = it }
        }.onFailure {
            cookies.clear()
            persistence.remove(key)
        }
        removeExpired()
    }

    private fun persistDurably() {
        val payload = cookies.values.map(StoredCookie::from)
        val encoded = json.encodeToString(ListSerializer(StoredCookie.serializer()), payload)
        check(persistence.write(key, encoded)) { "Unable to durably persist session cookies" }
    }

    private fun removeExpired() {
        val now = System.currentTimeMillis()
        val it = cookies.iterator()
        while (it.hasNext()) if (it.next().value.expiresAt <= now) it.remove()
    }

    private fun cookieId(c: Cookie) = "${c.name}|${c.domain}|${c.path}"
}

private interface CookiePersistence {
    fun read(key: String): String?
    fun write(key: String, value: String): Boolean
    fun remove(key: String): Boolean
}

private class EncryptedCookiePersistence(
    private val store: EncryptedStringStore,
) : CookiePersistence {
    override fun read(key: String): String? = store.get(key)
    override fun write(key: String, value: String): Boolean = store.putDurable(key, value)
    override fun remove(key: String): Boolean = store.removeDurable(key)
}

private class LambdaCookiePersistence(
    private val readBlock: (String) -> String?,
    private val writeBlock: (String, String) -> Boolean,
    private val removeBlock: (String) -> Boolean,
) : CookiePersistence {
    override fun read(key: String): String? = readBlock(key)
    override fun write(key: String, value: String): Boolean = writeBlock(key, value)
    override fun remove(key: String): Boolean = removeBlock(key)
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

