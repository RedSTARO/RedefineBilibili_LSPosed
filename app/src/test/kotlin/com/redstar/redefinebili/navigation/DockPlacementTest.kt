package com.redstar.redefinebili.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DockPlacementTest {
    @Test fun narrowWindowsKeepOneCenteredRow() {
        assertNull(dockPlacement(360, 780, 1f, 5, 1f, 0, 0))
        assertNull(dockPlacement(560, 600, 1f, 5, 1f, 0, 0))
        assertFalse(useWideLayout(599, 1200, 1f))
        assertFalse(useWideLayout(500, 500, 1f))
    }

    @Test fun wideWindowsPinTwoSidesWithRoomToMove() {
        assertEquals(DockPlacement(420, 12, 368), dockPlacement(800, 1280, 1f, 5, 1f, 0, 0))
        assertEquals(DockPlacement(319, 12, 219), dockPlacement(550, 500, 1f, 5, 1f, 0, 0))
        assertTrue(useWideLayout(600, 1200, 1f))
        assertTrue(useWideLayout(530, 500, 1f))
    }

    @Test fun safeInsetsShrinkTheAvailableSpace() {
        assertEquals(DockPlacement(418, 52, 330), dockPlacement(800, 1280, 1f, 5, 1f, 40, 40))
    }

    @Test fun largeTextAndManyTabsKeepFortyEightDpTargets() {
        assertNull(dockPlacement(300, 800, 1f, 6, 1f, 0, 0))
        assertNull(dockPlacement(540, 500, 1f, 6, 1.4f, 0, 0))
        assertNull(dockPlacement(0, 0, 1f, 0, 0f, 0, 0))
        assertNull(dockPlacement(800, 1280, Float.NaN, 5, 1f, 0, 0))
    }

    @Test fun onlyTheLandedHalfChoosesTheSide() {
        assertEquals(false, halfAt(100, 49.9f))
        assertEquals(true, halfAt(100, 50f))
        assertNull(halfAt(100, -1f))
        assertNull(halfAt(100, 100f))
        assertNull(halfAt(0, 5f))
    }
}