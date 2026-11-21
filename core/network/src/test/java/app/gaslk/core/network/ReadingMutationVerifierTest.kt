package app.gaslk.core.network

import app.gaslk.core.model.*
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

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
    @Test fun newerUnrelatedMeterValueDoesNotConfirm() = assertFalse(ReadingMutationVerifier.reflected(snapshot(124.0), "meter-1", 123.4))

    @Test fun unchangedValueIsNotConfirmedByTheOldMeterReading() = assertFalse(
        ReadingMutationVerifier.reflected(snapshot(123.4), "meter-1", 123.4, previousValue = 123.4),
    )

    @Test fun oldHistoryRowWithSameValueDoesNotConfirm() {
        val today = LocalDate.of(2026, 11, 20)
        val old = MeterReading("Счётчик", LocalDate.of(2026, 6, 20), 123.4, null)
        assertFalse(ReadingMutationVerifier.reflected(snapshot(120.0, listOf(old)), "meter-1", 123.4, 120.0, today))
    }

    @Test fun recentHistoryRowConfirms() {
        val today = LocalDate.of(2026, 11, 20)
        val fresh = MeterReading("Счётчик", today, 123.4, 3.4)
        assertTrue(ReadingMutationVerifier.reflected(snapshot(120.0, listOf(fresh)), "meter-1", 123.4, 120.0, today))
    }
    @Test fun historyCanConfirm() = assertTrue(
        ReadingMutationVerifier.reflected(
            snapshot(120.0, listOf(MeterReading("Счётчик", null, 123.4, null))),
            "meter-1",
            123.4,
        ),
    )
    @Test fun staleSnapshotDoesNotConfirm() = assertFalse(ReadingMutationVerifier.reflected(snapshot(120.0), "meter-1", 123.4))
}
