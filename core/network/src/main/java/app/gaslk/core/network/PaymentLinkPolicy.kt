package app.gaslk.core.network

import java.net.URI

/** Security boundary for payment URLs returned by the backend. */
object PaymentLinkPolicy {
    fun isAllowed(raw: String): Boolean {
        val value = raw.trim()
        if (value.isEmpty()) return false
        val uri = runCatching { URI(value) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false

        if (scheme == "sbp") {
            return !uri.schemeSpecificPart.isNullOrBlank()
        }
        if (scheme != "https") return false
        if (!uri.userInfo.isNullOrBlank()) return false

        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        if (host.isBlank() || host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return false
        if (isUnsafeLiteralIpv4(host)) return false
        if (host == "::1" || host.startsWith("fe80:") || host.startsWith("fc") || host.startsWith("fd")) return false
        return true
    }

    private fun isUnsafeLiteralIpv4(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4) return false
        val numbers = parts.map { it.toIntOrNull() ?: return false }
        if (numbers.any { it !in 0..255 }) return true
        val a = numbers[0]
        val b = numbers[1]
        return a == 0 || a == 10 || a == 127 ||
            (a == 169 && b == 254) ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            a >= 224
    }
}
