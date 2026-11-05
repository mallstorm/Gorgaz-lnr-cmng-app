package app.gaslk.feature.readings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadingInputTest {
    @Test fun keepsOnlyOneSeparator() = assertEquals("12,34", ReadingInput.sanitize("12.3.4"))
    @Test fun limitsFractionToThreeDigits() = assertEquals("1,234", ReadingInput.sanitize("1,23456"))
    @Test fun prefixesLeadingSeparator() = assertEquals("0,5", ReadingInput.sanitize(",5"))
    @Test fun dropsLetters() = assertEquals("732", ReadingInput.sanitize("7a3b2"))
    @Test fun parsesTrailingSeparator() = assertEquals(12.0, ReadingInput.parse("12,")!!, 0.0)
    @Test fun emptyIsNull() = assertNull(ReadingInput.parse(""))
    @Test fun formatsWithoutFloatingNoise() = assertEquals("0,3", ReadingInput.format(0.1 + 0.2))
    @Test fun formatsIntegers() = assertEquals("732", ReadingInput.format(732.0))
    @Test fun exactDifference() = assertEquals("3,4", ReadingInput.format(ReadingInput.difference(123.4, 120.0)))
}
