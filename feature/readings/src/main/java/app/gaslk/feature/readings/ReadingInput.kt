package app.gaslk.feature.readings

import java.math.BigDecimal
import java.math.RoundingMode

/** Input and display rules for meter values (m³, up to three decimals). */
internal object ReadingInput {
    private const val MAX_INTEGER_DIGITS = 8
    private const val MAX_FRACTION_DIGITS = 3

    /** Keeps digits and a single decimal separator; limits integer and fraction length. */
    fun sanitize(raw: String): String {
        val builder = StringBuilder()
        var separatorSeen = false
        var integerDigits = 0
        var fractionDigits = 0
        for (ch in raw) {
            when {
                ch.isDigit() && !separatorSeen && integerDigits < MAX_INTEGER_DIGITS -> {
                    builder.append(ch); integerDigits++
                }
                ch.isDigit() && separatorSeen && fractionDigits < MAX_FRACTION_DIGITS -> {
                    builder.append(ch); fractionDigits++
                }
                (ch == ',' || ch == '.') && !separatorSeen -> {
                    if (integerDigits == 0) builder.append('0')
                    builder.append(','); separatorSeen = true
                }
            }
        }
        return builder.toString()
    }

    fun parse(draft: String): Double? = draft.trim().trimEnd(',', '.').replace(',', '.').toDoubleOrNull()

    /** Formats without binary floating-point noise ("123,4", not "123,40000000001"). */
    fun format(value: Double): String = BigDecimal.valueOf(value)
        .setScale(MAX_FRACTION_DIGITS, RoundingMode.HALF_UP)
        .stripTrailingZeros()
        .let { if (it.scale() < 0) it.setScale(0) else it }
        .toPlainString()
        .replace('.', ',')

    fun difference(newValue: Double, previous: Double): Double =
        BigDecimal.valueOf(newValue).subtract(BigDecimal.valueOf(previous)).toDouble()
}
