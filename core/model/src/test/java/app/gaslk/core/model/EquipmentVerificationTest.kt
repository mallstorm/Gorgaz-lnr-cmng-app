package app.gaslk.core.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class EquipmentVerificationTest {
    private val today = LocalDate.of(2026, 8, 15)

    @Test
    fun classifiesVerificationDatesWithoutGuessingMissingDate() {
        assertEquals(VerificationStatus.UNKNOWN, EquipmentVerificationCalculator.status(null, today))
        assertEquals(VerificationStatus.OVERDUE, EquipmentVerificationCalculator.status(today.minusDays(1), today))
        assertEquals(VerificationStatus.DUE_SOON, EquipmentVerificationCalculator.status(today.plusDays(90), today))
        assertEquals(VerificationStatus.VALID, EquipmentVerificationCalculator.status(today.plusDays(91), today))
    }

    @Test
    fun summaryCountsStatusesAndFindsNearestFutureVerification() {
        val items = listOf(
            GasEquipment("A", verificationDate = today.minusDays(5)),
            GasEquipment("B", verificationDate = today.plusDays(20)),
            GasEquipment("C", verificationDate = today.plusDays(200)),
            GasEquipment("D", verificationDate = null),
        )
        val summary = EquipmentVerificationCalculator.summarize(items, today)
        assertEquals(4, summary.total)
        assertEquals(1, summary.overdue)
        assertEquals(1, summary.dueSoon)
        assertEquals(1, summary.valid)
        assertEquals(1, summary.unknown)
        assertEquals(today.plusDays(20), summary.nextVerification)
    }
}
