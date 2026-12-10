package com.example

import com.example.game.model.GameCatalog
import com.example.game.ui.applySteeringCurve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AppShellAndControlsTest {

    @Test
    fun mobileSteeringCurveAppliesDeadzoneAndSmoothFullLock() {
        // Center deadzone ignores thumb jitter up to 6%
        assertEquals(0f, applySteeringCurve(0f), 1e-5f)
        assertEquals(0f, applySteeringCurve(0.05f), 1e-5f)
        assertEquals(0f, applySteeringCurve(-0.06f), 1e-5f)

        // Mid-range steering is progressive (softer than linear for trail precision)
        val mid = applySteeringCurve(0.5f)
        assertTrue("Mid steering should be positive & progressive, got $mid", mid > 0.2f && mid < 0.5f)

        // Symmetric left/right response
        assertEquals(-mid, applySteeringCurve(-0.5f), 1e-5f)

        // Full lock reaches +/- 1.0 cleanly and clamps out-of-range drags
        assertEquals(1f, applySteeringCurve(1f), 1e-5f)
        assertEquals(-1f, applySteeringCurve(-1.5f), 1e-5f)
    }

    @Test
    fun offlineSinglePlayerCatalogAndPaintsLoadLocallyWithoutNetwork() {
        assertTrue(GameCatalog.vehicles.size >= 3)
        assertTrue(GameCatalog.paintOptions.size >= 4)
        for (v in GameCatalog.vehicles) {
            assertTrue(v.name.isNotBlank())
            assertTrue(abs(v.wheelRadius) > 0.2f)
        }
    }
}
