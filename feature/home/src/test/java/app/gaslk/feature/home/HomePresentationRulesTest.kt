package app.gaslk.feature.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomePresentationRulesTest {
    @Test fun accountStaysMaskedButCopyPayloadKeepsFullValue() {
        val account = "123456786212"
        assertEquals("••••••••6212", HomePresentationRules.maskAccount(account))
        assertEquals(account, HomePresentationRules.accountCopyPayload(account))
        assertEquals(1_000L, HomePresentationRules.ACCOUNT_COPY_DELAY_MS)
    }

    @Test fun blankAccountCannotBeCopied() {
        assertNull(HomePresentationRules.accountCopyPayload("   "))
    }

    @Test fun compactAddressRemovesOnlyRedundantRegionPrefix() {
        val source = "294414, Луганская Народная Республика, Краснодонский р-н, с. Верхнесинельниково, ул. 60 лет Октября, д. 12"
        assertEquals(
            "Краснодонский р-н, с. Верхнесинельниково, ул. 60 лет Октября, д. 12",
            HomePresentationRules.compactAddress(source),
        )
    }
}
