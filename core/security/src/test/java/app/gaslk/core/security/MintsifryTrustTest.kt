package app.gaslk.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

class MintsifryTrustTest {
    private val root = File("src/main/res/raw/russian_trusted_root_ca.pem")
    private val sub = File("src/main/res/raw/russian_trusted_sub_ca.pem")

    @Test fun bundledRootMatchesPinnedFingerprintAndSubChainsToIt() {
        val anchors = MintsifryTrust.loadAnchors(root.inputStream(), sub.inputStream())
        assertEquals(2, anchors.size)
    }

    @Test fun subCaIsSignedByRoot() {
        val factory = CertificateFactory.getInstance("X.509")
        val rootCert = factory.generateCertificate(root.inputStream()) as X509Certificate
        val subCert = factory.generateCertificate(sub.inputStream()) as X509Certificate
        subCert.verify(rootCert.publicKey)
        assertEquals(rootCert.subjectX500Principal, subCert.issuerX500Principal)
    }

    @Test fun trustIsLimitedToRussianZones() {
        assertTrue(MintsifryTrust.isAllowedHost("securepayments.sberbank.ru"))
        assertTrue(MintsifryTrust.isAllowedHost("qr.nspk.ru."))
        assertTrue(MintsifryTrust.isAllowedHost("пример.рф"))
        assertTrue(MintsifryTrust.isAllowedHost("site.su"))
        assertFalse(MintsifryTrust.isAllowedHost("google.com"))
        assertFalse(MintsifryTrust.isAllowedHost("sberbank.ru.evil.com"))
        assertFalse(MintsifryTrust.isAllowedHost("evilru"))
        assertFalse(MintsifryTrust.isAllowedHost(null))
    }

    @Test fun wildcardMatchesOneLabelOnly() {
        assertTrue(MintsifryTrust.hostMatches("*.sberbank.ru", "online.sberbank.ru"))
        assertFalse(MintsifryTrust.hostMatches("*.sberbank.ru", "a.b.sberbank.ru"))
        assertFalse(MintsifryTrust.hostMatches("*.sberbank.ru", "sberbank.ru"))
        assertTrue(MintsifryTrust.hostMatches("sberbank.ru", "sberbank.ru"))
    }

    @Test fun nonRussianHostIsNeverTrustedEvenWithValidChain() {
        val anchors = MintsifryTrust.loadAnchors(root.inputStream(), sub.inputStream())
        val subCert = CertificateFactory.getInstance("X.509").generateCertificate(sub.inputStream()) as X509Certificate
        assertFalse(MintsifryTrust.isTrusted(anchors, listOf(subCert), "example.com"))
    }
}
