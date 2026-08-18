package app.gaslk.feature.auth

import java.net.URI

internal const val OFFICIAL_GUEST_READINGS_URL = "https://www.chmng.ru/pokazania/"

internal object GuestReadingsNavigationPolicy {
    fun isAllowed(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        return host == "chmng.ru" || host.endsWith(".chmng.ru")
    }
}
