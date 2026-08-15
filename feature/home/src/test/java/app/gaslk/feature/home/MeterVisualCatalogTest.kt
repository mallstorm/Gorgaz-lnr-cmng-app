package app.gaslk.feature.home

import org.junit.Assert.assertEquals
import org.junit.Test

class MeterVisualCatalogTest {
    @Test fun vizarNameUsesDedicatedVisual() {
        assertEquals(MeterVisualKind.VIZAR, MeterVisualCatalog.resolve("VIZAR"))
        assertEquals(MeterVisualKind.VIZAR, MeterVisualCatalog.resolve("Счётчик ВИЗАР"))
    }

    @Test fun unknownModelUsesGenericVisual() {
        assertEquals(MeterVisualKind.GENERIC, MeterVisualCatalog.resolve("Unknown-42"))
        assertEquals(MeterVisualKind.GENERIC, MeterVisualCatalog.resolve(null))
    }
}
