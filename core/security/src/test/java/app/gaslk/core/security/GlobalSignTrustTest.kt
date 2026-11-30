package app.gaslk.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.cert.CertPathValidator
import java.security.cert.CertificateFactory
import java.security.cert.PKIXParameters
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class GlobalSignTrustTest {
    private val raw = "src/main/res/raw/"
    private fun anchors() = MintsifryTrust.loadGlobalSignAnchors(
        File(raw + "globalsign_root_r46.pem").inputStream(),
        File(raw + "globalsign_root_e46.pem").inputStream(),
        File(raw + "globalsign_gcc_r46_dv_tls_ca_2025.pem").inputStream(),
    )

    @Test fun bundledRootsMatchPinnedFingerprints() {
        assertEquals(3, anchors().size)
    }

    /** Real *.chmng.ru certificate served since 24.11.2026 must chain to the bundled roots. */
    @Test fun liveChmngCertificateValidatesWithBundledAnchors() {
        val factory = CertificateFactory.getInstance("X.509")
        val leaf = javaClass.classLoader!!.getResourceAsStream("chmng_leaf_2026.pem")
            .use { factory.generateCertificate(it) as X509Certificate }
        val issuing = File(raw + "globalsign_gcc_r46_dv_tls_ca_2025.pem").inputStream()
            .use { factory.generateCertificate(it) as X509Certificate }
        val r46Only = anchors().filter { it.trustedCert.subjectX500Principal.name.contains("Root R46") }.toSet()
        val params = PKIXParameters(r46Only).apply {
            isRevocationEnabled = false
            date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse("2026-12-01")
        }
        CertPathValidator.getInstance("PKIX").validate(factory.generateCertPath(listOf(leaf, issuing)), params)
        assertTrue(MintsifryTrust.matchesHost(leaf, "luganskgaz.chmng.ru"))
        assertTrue(MintsifryTrust.matchesHost(leaf, "www.chmng.ru"))
    }
}
