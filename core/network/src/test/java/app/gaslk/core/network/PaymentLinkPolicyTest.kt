package app.gaslk.core.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentLinkPolicyTest {
    @Test fun allowsPublicHttps() = assertTrue(PaymentLinkPolicy.isAllowed("https://qr.nspk.ru/example"))
    @Test fun allowsSbpScheme() = assertTrue(PaymentLinkPolicy.isAllowed("sbp:pay?token=example"))
    @Test fun blocksCleartext() = assertFalse(PaymentLinkPolicy.isAllowed("http://example.com/pay"))
    @Test fun blocksLocalhost() = assertFalse(PaymentLinkPolicy.isAllowed("https://localhost/pay"))
    @Test fun blocksPrivateIpv4() = assertFalse(PaymentLinkPolicy.isAllowed("https://192.168.1.10/pay"))
    @Test fun blocksCredentialsInUrl() = assertFalse(PaymentLinkPolicy.isAllowed("https://user:pass@example.com/pay"))
}
