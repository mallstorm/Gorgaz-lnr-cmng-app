package app.gaslk.feature.home

import app.gaslk.core.model.GasEquipment
import app.gaslk.core.model.GasMeter
import app.gaslk.core.model.MeterReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MeterPresentationResolverTest {
    @Test fun directMetersHavePriority() {
        val direct = GasMeter("meter-0", "VIZAR", "123456")
        val result = MeterPresentationResolver.resolve(
            meters = listOf(direct),
            equipment = listOf(GasEquipment("Другой счётчик", "Счётчик газа")),
            readings = emptyList(),
        )
        assertEquals(listOf(direct), result)
    }

    @Test fun equipmentMeterRestoresPresentationWhenDedicatedBlockIsMissing() {
        val verification = LocalDate.of(2027, 5, 1)
        val result = MeterPresentationResolver.resolve(
            meters = emptyList(),
            equipment = listOf(
                GasEquipment("VIZAR", "Счётчик газа", verification),
                GasEquipment("Плита", "Газовая плита", null),
            ),
            readings = listOf(
                MeterReading("VIZAR", LocalDate.of(2026, 8, 20), 321.0, 10.0),
            ),
        )
        assertEquals(1, result.size)
        assertEquals("VIZAR", result.single().name)
        assertEquals(verification, result.single().nextVerificationDate)
        assertEquals(321.0, result.single().lastReading ?: -1.0, 0.0)
    }

    @Test fun modelFromSecondEquipmentColumnBecomesDisplayName() {
        val result = MeterPresentationResolver.resolve(
            meters = emptyList(),
            equipment = listOf(GasEquipment("Счётчик газа", "VIZAR")),
            readings = emptyList(),
        )
        assertEquals(1, result.size)
        assertEquals("VIZAR", result.single().name)
    }

    @Test fun readingHistoryIsLastSafeFallbackForCurrentSnapshot() {
        val result = MeterPresentationResolver.resolve(
            meters = emptyList(),
            equipment = emptyList(),
            readings = listOf(
                MeterReading("СГБ G4", LocalDate.of(2026, 7, 20), 100.0, null),
                MeterReading("СГБ G4", LocalDate.of(2026, 8, 20), 115.0, 15.0),
            ),
        )
        assertEquals(1, result.size)
        assertEquals("СГБ G4", result.single().name)
        assertEquals(115.0, result.single().lastReading ?: -1.0, 0.0)
        assertTrue(result.single().operationKey.startsWith("display-history-"))
    }
}
