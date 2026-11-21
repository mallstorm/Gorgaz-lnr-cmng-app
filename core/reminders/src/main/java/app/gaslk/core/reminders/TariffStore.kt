package app.gaslk.core.reminders

import android.content.Context
import app.gaslk.core.model.TariffCalculator
import app.gaslk.core.model.TariffPeriod
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/**
 * User-entered gas prices with their start dates. Prices change over time, so every entry keeps
 * its own "valid from" date and old readings are priced with the tariff of their own date.
 */
class TariffStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("gaslk_tariff_v1", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())

    val periods: StateFlow<List<TariffPeriod>> = state.asStateFlow()

    fun current(today: LocalDate = LocalDate.now()): TariffPeriod? = TariffCalculator.priceOn(state.value, today)

    /** Adds a price, replacing an existing entry with the same start date. */
    fun put(period: TariffPeriod) {
        val next = (state.value.filterNot { it.effectiveFrom == period.effectiveFrom } + period)
            .sortedByDescending { it.effectiveFrom }
            .take(MAX_ENTRIES)
        write(next)
    }

    fun remove(effectiveFrom: LocalDate) = write(state.value.filterNot { it.effectiveFrom == effectiveFrom })

    private fun write(value: List<TariffPeriod>) {
        prefs.edit().putString(KEY, value.joinToString(";") { "${it.effectiveFrom}=${it.kopecksPerM3}" }).apply()
        state.value = value
    }

    private fun read(): List<TariffPeriod> = prefs.getString(KEY, null).orEmpty()
        .split(';')
        .mapNotNull { entry ->
            val (date, kopecks) = entry.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
            val from = runCatching { LocalDate.parse(date) }.getOrNull() ?: return@mapNotNull null
            val price = kopecks.toLongOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            TariffPeriod(from, price)
        }
        .sortedByDescending { it.effectiveFrom }

    private companion object {
        const val KEY = "periods"
        const val MAX_ENTRIES = 24
    }
}
