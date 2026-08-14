package app.gaslk.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadingRulesTest {
    @Test fun equalReadingIsAllowed() {
        assertNull(ReadingRules.validate(12345.0, 12345.0))
    }

    @Test fun lowerReadingIsRejected() {
        assertEquals(ReadingValidationError.LOWER_THAN_PREVIOUS, ReadingRules.validate(12345.0, 12344.0))
    }

    @Test fun missingReadingIsRejected() {
        assertEquals(ReadingValidationError.EMPTY, ReadingRules.validate(12345.0, null))
    }
}
