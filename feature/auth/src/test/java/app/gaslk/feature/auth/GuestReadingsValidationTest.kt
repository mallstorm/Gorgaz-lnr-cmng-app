package app.gaslk.feature.auth

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GuestReadingsValidationTest {
    @Test fun acceptsExactlyTwelveAccountDigits() {
        assertNull(GuestReadingsValidation.account("123456789012"))
        assertNotNull(GuestReadingsValidation.account("12345678901"))
        assertNotNull(GuestReadingsValidation.account("1234567890123"))
    }

    @Test fun acceptsIntegerAndDecimalReadings() {
        assertNull(GuestReadingsValidation.reading("740"))
        assertNull(GuestReadingsValidation.reading("740,5"))
        assertNull(GuestReadingsValidation.reading("740.125"))
        assertNotNull(GuestReadingsValidation.reading("74O"))
        assertNotNull(GuestReadingsValidation.reading("740.1234"))
    }

    @Test fun captchaMustNotBeBlank() {
        assertNull(GuestReadingsValidation.captcha("A7K9"))
        assertNotNull(GuestReadingsValidation.captcha("   "))
    }
}
