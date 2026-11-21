package app.gaslk.core.security

import android.content.Context
import android.net.http.SslCertificate
import android.os.Build
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.security.cert.CertPathValidator
import java.security.cert.CertificateFactory
import java.security.cert.PKIXParameters
import java.security.cert.TrustAnchor
import java.security.cert.X509Certificate
import java.util.Locale

/**
 * Russian Trusted Root CA (НУЦ Минцифры) and its Sub CA, bundled with the app.
 *
 * Sber acquiring, SBP pages and several banks serve certificates issued by this national CA,
 * which Android and Chrome do not trust, so the payment page used to ask the user to install a
 * certificate or switch to Yandex Browser. The app trusts this CA **only** for `.ru`, `.su` and
 * `.рф` hosts (the same restriction as name-constrained installs), both through
 * `network_security_config.xml` and in the payment WebView fallback below.
 */
object MintsifryTrust {
    /** SHA-256 of the DER root certificate; the bundled file is rejected if it ever differs. */
    const val ROOT_SHA256 = "D26D2D0231B7C39F92CC738512BA54103519E4405D68B5BD703E9788CA8ECF31"

    private val allowedSuffixes = listOf("ru", "su", "xn--p1ai")

    @Volatile private var cachedAnchors: Set<TrustAnchor>? = null

    fun isAllowedHost(host: String?): Boolean {
        val normalized = host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return false
        if (normalized.isEmpty() || normalized.contains(':')) return false
        val ascii = runCatching { java.net.IDN.toASCII(normalized) }.getOrDefault(normalized)
        return allowedSuffixes.any { ascii == it || ascii.endsWith(".$it") }
    }

    fun anchors(context: Context): Set<TrustAnchor> = cachedAnchors ?: synchronized(this) {
        cachedAnchors ?: loadAnchors(
            context.resources.openRawResource(R.raw.russian_trusted_root_ca),
            context.resources.openRawResource(R.raw.russian_trusted_sub_ca),
        ).also { cachedAnchors = it }
    }

    internal fun loadAnchors(root: InputStream, sub: InputStream): Set<TrustAnchor> {
        val factory = CertificateFactory.getInstance("X.509")
        val rootCert = root.use { factory.generateCertificate(it) as X509Certificate }
        require(sha256(rootCert.encoded) == ROOT_SHA256) { "Bundled Russian Trusted Root CA does not match the pinned fingerprint" }
        val subCert = sub.use { factory.generateCertificate(it) as X509Certificate }
        subCert.verify(rootCert.publicKey)
        return setOf(TrustAnchor(rootCert, null), TrustAnchor(subCert, null))
    }

    /**
     * Validates a server certificate that the platform rejected: the chain must lead to the
     * bundled national CA, be currently valid, and name [host]; the host must be in .ru/.su/.рф.
     */
    fun isTrusted(context: Context, chain: List<X509Certificate>, host: String?): Boolean =
        isTrusted(anchors(context), chain, host)

    internal fun isTrusted(anchors: Set<TrustAnchor>, chain: List<X509Certificate>, host: String?): Boolean {
        if (chain.isEmpty() || !isAllowedHost(host)) return false
        val leaf = chain.first()
        if (!matchesHost(leaf, host!!)) return false
        return runCatching {
            val path = CertificateFactory.getInstance("X.509").generateCertPath(chain)
            val params = PKIXParameters(anchors).apply { isRevocationEnabled = false }
            CertPathValidator.getInstance("PKIX").validate(path, params)
            true
        }.getOrDefault(false)
    }

    /** Extracts the X.509 leaf from a WebView SSL error certificate on every supported API level. */
    fun x509(certificate: SslCertificate?): X509Certificate? {
        certificate ?: return null
        if (Build.VERSION.SDK_INT >= 29) return certificate.x509Certificate
        val bytes = SslCertificate.saveState(certificate)?.getByteArray("x509-certificate") ?: return null
        return runCatching {
            CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(bytes)) as X509Certificate
        }.getOrNull()
    }

    internal fun matchesHost(certificate: X509Certificate, host: String): Boolean {
        val target = host.lowercase(Locale.ROOT).trimEnd('.')
        val names = runCatching { certificate.subjectAlternativeNames }.getOrNull()
            ?.filter { it.size >= 2 && it[0] == 2 }
            ?.mapNotNull { it[1] as? String }
            .orEmpty()
        return names.any { pattern -> hostMatches(pattern.lowercase(Locale.ROOT).trimEnd('.'), target) }
    }

    internal fun hostMatches(pattern: String, host: String): Boolean {
        if (!pattern.startsWith("*.")) return pattern == host
        val suffix = pattern.substring(1) // ".example.ru"
        if (!host.endsWith(suffix)) return false
        val label = host.removeSuffix(suffix)
        return label.isNotEmpty() && !label.contains('.')
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02X".format(it.toInt() and 0xff) }
}
