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
    @Test fun allowsSberAcquiringSubdomain() = assertTrue(PaymentLinkPolicy.isAllowed("https://securepayments.sberbank.ru/payment/merchants/x"))
    @Test fun allowsBankDeepLink() = assertTrue(PaymentLinkPolicy.isAllowed("bank100000000111://qr.nspk.ru/AD10006M"))
    @Test fun blocksUnknownPublicHost() = assertFalse(PaymentLinkPolicy.isAllowed("https://example.com/pay"))
    @Test fun blocksLookAlikeHost() = assertFalse(PaymentLinkPolicy.isAllowed("https://sberbank.ru.evil.example/pay"))
    @Test fun blocksSuffixTrick() = assertFalse(PaymentLinkPolicy.isAllowed("https://evilsberbank.ru/pay"))
    @Test fun blocksNonDefaultPort() = assertFalse(PaymentLinkPolicy.isAllowed("https://qr.nspk.ru:8443/pay"))
}
