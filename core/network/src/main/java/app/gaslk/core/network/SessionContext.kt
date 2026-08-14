package app.gaslk.core.network

class SessionContext {
    @Volatile private var bitrixSessid: String? = null
    fun updateSessid(value: String?) { bitrixSessid = value?.takeIf { it.isNotBlank() } }
    fun sessid(): String? = bitrixSessid
    fun clear() { bitrixSessid = null }
}
