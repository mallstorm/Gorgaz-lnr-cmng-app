package app.gaslk.core.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

/** Gas price entered by the user, valid from [effectiveFrom] until the next entry. */
data class TariffPeriod(
    val effectiveFrom: LocalDate,
    /** Price of one cubic metre in kopecks (exact, no floating point). */
    val kopecksPerM3: Long,
) {
    val rublesPerM3: BigDecimal get() = BigDecimal.valueOf(kopecksPerM3, 2)
}

/**
 * Pure tariff arithmetic. Costs are computed in BigDecimal and rounded to kopecks half-up,
 * e.g. 20 m³ × 7,90 ₽ = 158,00 ₽.
 */
object TariffCalculator {
    /** Price valid on [date]: the latest period that started on or before it. */
    fun priceOn(periods: List<TariffPeriod>, date: LocalDate): TariffPeriod? =
        periods.filter { !it.effectiveFrom.isAfter(date) }.maxByOrNull { it.effectiveFrom }

    fun cost(volumeM3: Double, tariff: TariffPeriod): BigDecimal =
        BigDecimal.valueOf(volumeM3)
            .multiply(tariff.rublesPerM3)
            .setScale(2, RoundingMode.HALF_UP)

    fun cost(periods: List<TariffPeriod>, volumeM3: Double, date: LocalDate): BigDecimal? {
        if (volumeM3 < 0.0) return null
        val tariff = priceOn(periods, date) ?: return null
        return cost(volumeM3, tariff)
    }

    /** Parses "7,90", "7.9", "7" into kopecks; null for empty, negative or > 3 decimals. */
    fun parseRubles(raw: String): Long? {
        val text = raw.trim().replace(" ", "").replace(',', '.')
        if (!text.matches(Regex("\\d{1,6}(?:\\.\\d{1,2})?"))) return null
        val kopecks = BigDecimal(text).movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).toLong()
        return kopecks.takeIf { it > 0 }
    }

    fun formatRubles(value: BigDecimal): String = NumberFormat.getCurrencyInstance(Locale("ru", "RU"))
        .apply { maximumFractionDigits = 2; minimumFractionDigits = 2 }
        .format(value)
        .replace(' ', ' ')

    fun formatPrice(tariff: TariffPeriod): String = formatRubles(tariff.rublesPerM3) + "/м³"
}
