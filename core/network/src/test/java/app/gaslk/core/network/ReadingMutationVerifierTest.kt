package app.gaslk.core.network

import app.gaslk.core.model.*
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingMutationVerifierTest {
    private fun snapshot(last: Double?, history: List<MeterReading> = emptyList()) = DashboardSnapshot(
        profile = UserProfile(accountNumber = "masked"),
        balance = Balance(),
        meters = listOf(GasMeter(operationKey = "meter-1", name = "Счётчик", lastReading = last)),
        equipment = emptyList(),
        readings = history,
        receipts = emptyList(),
        serviceCenter = null,
        accounts = emptyList(),
    )

    @Test fun exactMeterValueConfirms() = assertTrue(ReadingMutationVerifier.reflected(snapshot(123.4), "meter-1", 123.4))
    @Test fun newerMeterValueAlsoConfirms() = assertTrue(ReadingMutationVerifier.reflected(snapshot(124.0), "meter-1", 123.4))
    @Test fun historyCanConfirm() = assertTrue(
        ReadingMutationVerifier.reflected(
            snapshot(120.0, listOf(MeterReading("Счётчик", null, 123.4, null))),
            "meter-1",
            123.4,
        ),
    )
    @Test fun staleSnapshotDoesNotConfirm() = assertFalse(ReadingMutationVerifier.reflected(snapshot(120.0), "meter-1", 123.4))
}
