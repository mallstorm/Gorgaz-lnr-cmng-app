package app.gaslk.feature.payments

import app.gaslk.feature.payments.PaymentNavigationPolicy.Action
import org.junit.Assert.assertEquals
import org.junit.Test

class PaymentNavigationPolicyTest {
    @Test fun bankPagesStayInside() =
        assertEquals(Action.LOAD_IN_PAGE, PaymentNavigationPolicy.classify("https://securepayments.sberbank.ru/payment/merchants/x"))

    @Test fun threeDsOnAnyHttpsHostStaysInside() =
        assertEquals(Action.LOAD_IN_PAGE, PaymentNavigationPolicy.classify("https://acs.examplebank.com/3ds"))

    @Test fun merchantReturnClosesThePage() =
        assertEquals(Action.RETURN_TO_APP, PaymentNavigationPolicy.classify("https://luganskgaz.chmng.ru/lk/profile.php?paid=1"))

    @Test fun merchantHostedPageIsNotClosedBeforeLeavingIt() =
        assertEquals(Action.LOAD_IN_PAGE, PaymentNavigationPolicy.classify("https://luganskgaz.chmng.ru/pay/step2", leftMerchant = false))

    @Test fun sbpAndBankLinksGoToBankApps() {
        assertEquals(Action.OPEN_EXTERNAL, PaymentNavigationPolicy.classify("bank100000000111://qr.nspk.ru/AD10006M"))
        assertEquals(Action.OPEN_EXTERNAL, PaymentNavigationPolicy.classify("intent://qr.nspk.ru/AD1#Intent;scheme=https;package=ru.sberbankmobile;end"))
    }

    @Test fun unsafeSchemesAreBlocked() {
        assertEquals(Action.BLOCK, PaymentNavigationPolicy.classify("http://example.ru/pay"))
        assertEquals(Action.BLOCK, PaymentNavigationPolicy.classify("javascript:alert(1)"))
        assertEquals(Action.BLOCK, PaymentNavigationPolicy.classify("file:///data/data/app.gaslk/x"))
    }
}
