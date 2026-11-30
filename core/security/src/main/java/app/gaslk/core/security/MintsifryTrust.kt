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

    /** GlobalSign Root R46 / E46: public roots that Android 13 and older do not ship. */
    const val GLOBALSIGN_R46_SHA256 = "4FA3126D8D3A11D1C4855A4F807CBAD6CF919D3A5A88B03BEA2C6372D93C40C9"
    const val GLOBALSIGN_E46_SHA256 = "CBB9C44D84B8043E1050EA31A69F514955D7BFD2E2C6B49301019AD61D9F5058"

    private val allowedSuffixes = listOf("ru", "su", "xn--p1ai")

    @Volatile private var cachedAnchors: Set<TrustAnchor>? = null

    fun isAllowedHost(host: String?): Boolean {
        val normalized = host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return false
        if (normalized.isEmpty() || normalized.contains(':')) return false
        val ascii = runCatching { java.net.IDN.toASCII(normalized) }.getOrDefault(normalized)
        return allowedSuffixes.any { ascii == it || ascii.endsWith(".$it") }
    }

    fun anchors(context: Context): Set<TrustAnchor> = cachedAnchors ?: synchronized(this) {
        cachedAnchors ?: (
            loadAnchors(
                context.resources.openRawResource(R.raw.russian_trusted_root_ca),
                context.resources.openRawResource(R.raw.russian_trusted_sub_ca),
            ) + loadGlobalSignAnchors(
                context.resources.openRawResource(R.raw.globalsign_root_r46),
                context.resources.openRawResource(R.raw.globalsign_root_e46),
                context.resources.openRawResource(R.raw.globalsign_gcc_r46_dv_tls_ca_2025),
            )
        ).also { cachedAnchors = it }
    }

    /**
     * Since 24.11.2026 *.chmng.ru is served by "GlobalSign GCC R46 DV TLS CA 2025" → GlobalSign
     * Root R46. That root reached the Android system store only in Android 14, so on Android 13
     * and older every connection to the cabinet failed with an SSL handshake error ("Нет
     * соединения с сервисом") while Chrome, which has its own root store, kept working.
     * OkHttp gets the roots from network_security_config.xml; the WebView fallback receives only
     * the leaf certificate, so the issuing CA is bundled too and verified against R46 here.
     */
    internal fun loadGlobalSignAnchors(r46: InputStream, e46: InputStream, gccR46Dv: InputStream): Set<TrustAnchor> {
        val factory = CertificateFactory.getInstance("X.509")
        val r46Cert = r46.use { factory.generateCertificate(it) as X509Certificate }
        require(sha256(r46Cert.encoded) == GLOBALSIGN_R46_SHA256) { "Bundled GlobalSign Root R46 does not match the pinned fingerprint" }
        val e46Cert = e46.use { factory.generateCertificate(it) as X509Certificate }
        require(sha256(e46Cert.encoded) == GLOBALSIGN_E46_SHA256) { "Bundled GlobalSign Root E46 does not match the pinned fingerprint" }
        val issuing = gccR46Dv.use { factory.generateCertificate(it) as X509Certificate }
        issuing.verify(r46Cert.publicKey)
        return setOf(TrustAnchor(r46Cert, null), TrustAnchor(e46Cert, null), TrustAnchor(issuing, null))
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
