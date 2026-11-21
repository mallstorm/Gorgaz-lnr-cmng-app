package app.gaslk.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Test

class AdaptiveScaleTest {
    @Test fun regularPhoneIsUntouched() {
        val r = AdaptiveScale.adapt(density = 2.75f, fontScale = 1.0f, smallestWidthDp = 392)
        assertEquals(2.75f, r.density, 0.0001f)
        assertEquals(1.0f, r.fontScale, 0.0001f)
    }

    @Test fun zoomedDisplayIsRestoredToReferenceWidth() {
        // 1080 px phone with "Display size: large" reports 320 dp.
        val r = AdaptiveScale.adapt(density = 3.375f, fontScale = 1.0f, smallestWidthDp = 320)
        assertEquals(360f, 320 * 3.375f / r.density, 0.5f)
    }

    @Test fun densityIsNeverReducedBelowFloor() {
        val r = AdaptiveScale.adapt(density = 4.0f, fontScale = 1.0f, smallestWidthDp = 200)
        assertEquals(4.0f * AdaptiveScale.MIN_DENSITY_RATIO, r.density, 0.0001f)
    }

    @Test fun hugeFontIsCapped() {
        val r = AdaptiveScale.adapt(density = 2.75f, fontScale = 1.5f, smallestWidthDp = 392)
        assertEquals(AdaptiveScale.MAX_FONT_SCALE, r.fontScale, 0.0001f)
    }

    @Test fun smallFontIsKept() {
        val r = AdaptiveScale.adapt(density = 2.75f, fontScale = 0.85f, smallestWidthDp = 392)
        assertEquals(0.85f, r.fontScale, 0.0001f)
    }

    @Test fun compactUserScaleShrinksUniformly() {
        val r = AdaptiveScale.adapt(density = 2.75f, fontScale = 1.0f, smallestWidthDp = 392, userScale = 0.9f)
        assertEquals(2.475f, r.density, 0.0001f)
        assertEquals(1.0f, r.fontScale, 0.0001f)
    }

    @Test fun userScaleIsBounded() {
        val r = AdaptiveScale.adapt(density = 2.0f, fontScale = 1.0f, smallestWidthDp = 400, userScale = 0.5f)
        assertEquals(2.0f * 0.85f, r.density, 0.0001f)
    }
}
