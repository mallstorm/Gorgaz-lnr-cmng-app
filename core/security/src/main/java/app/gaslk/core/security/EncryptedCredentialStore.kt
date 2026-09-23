package app.gaslk.core.security

/** Credentials are encrypted by [EncryptedStringStore] with an Android Keystore AES-GCM key. */
data class SavedCredentials(
    val login: String,
    val password: String,
)

class EncryptedCredentialStore private constructor(
    private val read: (String) -> String?,
    private val write: (String, String) -> Boolean,
    private val remove: (String) -> Boolean,
) {
    constructor(store: EncryptedStringStore) : this(store::get, store::putDurable, store::removeDurable)

    internal constructor(
        read: (String) -> String?,
        write: (String, String) -> Boolean,
        remove: (String) -> Boolean,
        @Suppress("UNUSED_PARAMETER") testOnly: Unit = Unit,
    ) : this(read, write, remove)

    fun save(login: String, password: String): Boolean {
        val normalizedLogin = login.trim()
        require(normalizedLogin.isNotBlank())
        require(password.isNotEmpty())
        val payload = "${normalizedLogin.length}\n$normalizedLogin$password"
        return write(KEY, payload)
    }

    fun load(): SavedCredentials? {
        val payload = read(KEY) ?: return null
        val separator = payload.indexOf('\n')
        if (separator <= 0) return null
        val loginLength = payload.substring(0, separator).toIntOrNull() ?: return null
        val body = payload.substring(separator + 1)
        if (loginLength <= 0 || loginLength >= body.length) return null
        val login = body.take(loginLength)
        val password = body.drop(loginLength)
        if (login.isBlank() || password.isEmpty()) return null
        return SavedCredentials(login, password)
    }

    fun hasCredentials(): Boolean = load() != null

    fun clear(): Boolean = remove(KEY)

    private companion object {
        const val KEY = "account_credentials_v1"
    }
}
