package app.gaslk.core.network

import app.gaslk.core.model.DashboardSnapshot
import kotlin.math.abs

object ReadingMutationVerifier {
    fun reflected(snapshot: DashboardSnapshot, meterOperationKey: String, submittedValue: Double): Boolean {
        val meter = snapshot.meters.firstOrNull { it.operationKey == meterOperationKey }
        val meterValue = meter?.lastReading
        if (meterValue != null && (meterValue > submittedValue || abs(meterValue - submittedValue) < 0.000001)) return true

        return snapshot.readings.any { reading ->
            val value = reading.value
            value != null && abs(value - submittedValue) < 0.000001
        }
    }
}
