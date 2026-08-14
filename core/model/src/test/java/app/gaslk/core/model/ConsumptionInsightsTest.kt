package app.gaslk.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConsumptionInsightsTest {
    @Test
    fun calculatesSummaryAndLatestChange() {
        val readings = listOf(
            MeterReading("meter", null, 120.0, 30.0),
            MeterReading("meter", null, 90.0, 20.0),
            MeterReading("meter", null, 70.0, 10.0),
        )

        val result = ConsumptionInsightsCalculator.calculate(readings)!!
        assertEquals(3, result.samples)
        assertEquals(60.0, result.total, 0.001)
        assertEquals(20.0, result.average, 0.001)
        assertEquals(30.0, result.peak, 0.001)
        assertEquals(50.0, result.changePercent!!, 0.001)
    }

    @Test
    fun ignoresNegativeConsumptionAndReturnsNullWithoutUsableData() {
        val readings = listOf(MeterReading("meter", null, 10.0, -5.0))
        assertNull(ConsumptionInsightsCalculator.calculate(readings))
    }
}
