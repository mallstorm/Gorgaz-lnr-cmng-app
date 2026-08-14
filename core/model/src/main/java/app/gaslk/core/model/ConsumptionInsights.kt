package app.gaslk.core.model

import kotlin.math.abs

data class ConsumptionInsights(
    val samples: Int,
    val total: Double,
    val average: Double,
    val peak: Double,
    val latest: Double?,
    val previous: Double?,
    val changePercent: Double?,
)

object ConsumptionInsightsCalculator {
    /**
     * Calculates lightweight client-side statistics from already received meter history.
     * Only non-negative consumption values are considered; no tariff or billing inference is made.
     */
    fun calculate(readings: List<MeterReading>): ConsumptionInsights? {
        val values = readings.mapNotNull { it.consumption?.takeIf { value -> value >= 0.0 } }
        if (values.isEmpty()) return null

        val latest = values.getOrNull(0)
        val previous = values.getOrNull(1)
        val change = if (latest != null && previous != null && abs(previous) > 0.000001) {
            (latest - previous) / previous * 100.0
        } else {
            null
        }

        return ConsumptionInsights(
            samples = values.size,
            total = values.sum(),
            average = values.average(),
            peak = values.maxOrNull() ?: 0.0,
            latest = latest,
            previous = previous,
            changePercent = change,
        )
    }
}
