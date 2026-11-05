package app.gaslk.core.network

import java.net.URI

/**
 * Security boundary for payment URLs returned by the backend.
 *
 * The cabinet creates Sber acquiring / SBP payments (`sber_phone`, `payment_type=qr|card`), so a
 * returned HTTPS link must belong to a known payment family. An arbitrary public host is refused:
 * a tampered backend reply must not be able to open a look-alike payment page inside the app.
 * `sbp://`/`bank100000000xxx://` deep links are opened only by a banking application chosen by the
 * system and therefore carry no web origin.
 */
object PaymentLinkPolicy {
    /** Registrable domains; any subdomain of these is accepted. */
    private val trustedPaymentDomains = setOf(
        "chmng.ru",
        "nspk.ru",
        "sbp.ru",
        "sberbank.ru",
        "sber.ru",
        "sberbank.com",
        "payecom.ru",
        "rbsuat.com",
        "tinkoff.ru",
        "tbank.ru",
        "vtb.ru",
        "gazprombank.ru",
        "psbank.ru",
        "rncb.ru",
        "genbank.ru",
        "yoomoney.ru",
        "cloudpayments.ru",
        "paymaster.ru",
        "robokassa.ru",
        "uniteller.ru",
        "mixplat.ru",
    )

    private val bankSchemePattern = Regex("^bank1000000\\d{5}$")

    fun isAllowed(raw: String): Boolean {
        val value = raw.trim()
        if (value.isEmpty() || value.any { it.isWhitespace() || it.code < 0x20 }) return false
        val uri = runCatching { URI(value) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false

        if (scheme == "sbp" || bankSchemePattern.matches(scheme)) {
            return !uri.schemeSpecificPart.isNullOrBlank()
        }
        if (scheme != "https") return false
        if (!uri.rawUserInfo.isNullOrBlank()) return false
        if (uri.port != -1 && uri.port != 443) return false

        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        if (host.isBlank() || isLiteralAddress(host)) return false
        return trustedPaymentDomains.any { domain -> host == domain || host.endsWith(".$domain") }
    }

    private fun isLiteralAddress(host: String): Boolean {
        if (host.startsWith("[") || host.contains(':')) return true
        val parts = host.split('.')
        return parts.size == 4 && parts.all { it.toIntOrNull() != null }
    }
}
