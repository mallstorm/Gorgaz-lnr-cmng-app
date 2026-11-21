package app.gaslk.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class TariffCalculatorTest {
    private val old = TariffPeriod(LocalDate.of(2026, 1, 1), 610)
    private val new = TariffPeriod(LocalDate.of(2026, 7, 1), 790)
    private val periods = listOf(new, old)

    @Test fun tenCubicMetresAtNewPrice() =
        assertEquals(BigDecimal("79.00"), TariffCalculator.cost(periods, 10.0, LocalDate.of(2026, 11, 20)))

    @Test fun twentyCubicMetresAtNewPrice() =
        assertEquals(BigDecimal("158.00"), TariffCalculator.cost(periods, 20.0, LocalDate.of(2026, 11, 20)))

    @Test fun oldReadingUsesOldPrice() =
        assertEquals(BigDecimal("61.00"), TariffCalculator.cost(periods, 10.0, LocalDate.of(2026, 3, 15)))

    @Test fun priceStartsOnItsDay() =
        assertEquals(new, TariffCalculator.priceOn(periods, LocalDate.of(2026, 7, 1)))

    @Test fun noPriceBeforeFirstEntry() =
        assertNull(TariffCalculator.cost(periods, 10.0, LocalDate.of(2025, 12, 31)))

    @Test fun fractionalVolumeRoundsToKopecks() =
        assertEquals(BigDecimal("9.78"), TariffCalculator.cost(1.2375, new))

    @Test fun parsesRussianDecimal() {
        assertEquals(790L, TariffCalculator.parseRubles("7,90"))
        assertEquals(790L, TariffCalculator.parseRubles("7.9"))
        assertEquals(700L, TariffCalculator.parseRubles("7"))
        assertNull(TariffCalculator.parseRubles("7,905"))
        assertNull(TariffCalculator.parseRubles("-1"))
        assertNull(TariffCalculator.parseRubles(""))
        assertNull(TariffCalculator.parseRubles("0"))
    }
}
