package com.redstar.redefinebili.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerLayoutTest {
    @Test fun fullscreenDoesNotDependOnTheVisibilityOfSystemBars() {
        assertTrue(isFullscreenMode("VERTICAL_FULLSCREEN"))
        assertTrue(isFullscreenMode("LANDSCAPE_FULLSCREEN"))
        assertFalse(isFullscreenMode("THUMB"))
        assertFalse(isFullscreenMode("UNKNOWN"))
        assertFalse(isFullscreenMode(null))
    }

    @Test fun flushPlayerMovesOnlyTheControlRow() {
        assertEquals(PlayerLayout(0, 40, 30), playerLayout(30, 0, 200, 0, 52, 0))
        assertEquals(PlayerLayout(0, 40, 18), playerLayout(30, 0, 200, 12, 52, 0))
        assertEquals(PlayerLayout(0, 40, 0), playerLayout(30, 0, 200, 36, 52, 0))
    }

    @Test fun singleStatusGapExtendsTheBackgroundWithoutMovingContent() {
        assertEquals(PlayerLayout(30, 40, 0), playerLayout(30, 30, 200, 30, 52, 0))
        assertEquals(PlayerLayout(29, 40, 1), playerLayout(30, 29, 200, 29, 52, 0))
        assertEquals(PlayerLayout(31, 40, 0), playerLayout(30, 31, 200, 31, 52, 0))
    }

    @Test fun siblingAppBarCanStartAboveTheVideoButMustHaveRoomForTouches() {
        val expected = PlayerLayout(30, 40, 30)
        assertEquals(expected, playerLayout(30, 30, 82, 0, 52, 0, sibling = true))
        assertEquals(expected, playerLayout(30, 30, 82, 30, 52, 30, sibling = true))
        assertNull(playerLayout(30, 30, 81, 0, 52, 0, sibling = true))
    }

    @Test fun relayoutAndInsetChangesUseTheUnmodifiedBaseline() {
        var offset = 0
        val original = 12
        for (inset in listOf(30, 30, 40, 40, 30, 10, 10, 30)) {
            val layout = requireNotNull(playerLayout(inset, 0, 200, original + offset, 52, offset))
            offset = layout.controlsOffset
            assertEquals(maxOf(original, inset), original + offset)
        }
        // The host adds its own margin on a subsequent layout while the translation is active.
        assertEquals(0, playerLayout(30, 30, 200, 30 + offset, 52, offset)?.controlsOffset)
    }

    @Test fun rejectScrolledPlayersHeadersAndMissingInsets() {
        for (top in listOf(-1, 1, 15, 28, 32, 60)) {
            assertNull(playerLayout(30, top, 200, maxOf(0, top), 52, 0))
        }
        assertNull(playerLayout(0, 0, 200, 0, 52, 0))
        assertNull(playerLayout(-1, 0, 200, 0, 52, 0))
    }

    @Test fun doNotClipOrDisplaceAFullHeightLayer() {
        assertNull(playerLayout(30, 0, 200, 0, 200, 0))
        assertNull(playerLayout(30, 30, 200, 28, 52, 0))
        assertNull(playerLayout(30, 0, 81, 0, 52, 0))
        assertEquals(30, playerLayout(30, 0, 82, 0, 52, 0)?.controlsOffset)
        assertNull(playerLayout(30, 0, 200, 0, 0, 0))
        assertNull(playerLayout(30, 0, 200, 10, 52, 15))
    }
}
