package app.gaslk.core.network

import app.gaslk.core.model.DashboardSnapshot
import java.time.LocalDate
import kotlin.math.abs

/**
 * Confirms that a server-acknowledged reading is visible in a freshly loaded page.
 *
 * Only evidence that belongs to the submitted value counts. A meter value that was already equal
 * to the submitted one before the operation (zero consumption) or an old history row with the same
 * number proves nothing, so such matches must be dated recently.
 */
object ReadingMutationVerifier {
    private const val EPSILON = 0.000_5
    private const val HISTORY_WINDOW_DAYS = 3L

    fun reflected(
        snapshot: DashboardSnapshot,
        meterOperationKey: String,
        submittedValue: Double,
        previousValue: Double? = null,
        today: LocalDate = LocalDate.now(),
    ): Boolean {
        val meter = snapshot.meters.firstOrNull { it.operationKey == meterOperationKey }
        val valueChanged = previousValue == null || abs(previousValue - submittedValue) >= EPSILON
        val meterValue = meter?.lastReading
        if (valueChanged && meterValue != null && abs(meterValue - submittedValue) < EPSILON) return true

        val earliest = today.minusDays(HISTORY_WINDOW_DAYS)
        return snapshot.readings.any { reading ->
            val value = reading.value ?: return@any false
            if (abs(value - submittedValue) >= EPSILON) return@any false
            val sameMeter = meter == null || reading.meterName.isBlank() ||
                reading.meterName.contains(meter.name, ignoreCase = true) ||
                meter.name.contains(reading.meterName, ignoreCase = true) ||
                (!meter.serialNumber.isNullOrBlank() && reading.meterName.contains(meter.serialNumber!!))
            val date = reading.date
            sameMeter && (if (date == null) valueChanged else !date.isBefore(earliest))
        }
    }
}
