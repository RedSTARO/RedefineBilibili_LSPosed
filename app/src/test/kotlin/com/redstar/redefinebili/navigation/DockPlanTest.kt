package com.redstar.redefinebili.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DockPlanTest {
    @Test fun normalRowUsesOneInsetAndPreservesLargerOriginalMargin() {
        assertEquals(DockPlan(16, 32, 64), planDock(360, 5, 1f, 56, 24, 24, 16, false))
        assertEquals(DockPlan(16, 44, 64), planDock(360, 5, 1f, 56, 36, 24, 16, false))
        assertEquals(DockPlan(16, 32, 64), planDock(360, 5, 1f, 56, 0, 24, 16, false))
    }

    @Test fun narrowRowsTradeMarginsForTouchAreaBeforeFallingBack() {
        assertEquals(16, planDock(320, 6, 1f, 52, 0, 0, 16, false)?.side)
        assertEquals(8, planDock(319, 6, 1f, 52, 0, 0, 16, false)?.side)
        assertEquals(0, planDock(288, 6, 1f, 52, 0, 0, 16, false)?.side)
        assertNull(planDock(287, 6, 1f, 52, 0, 0, 16, false))
        for (n in 3..6) {
            val minimum = 48 * n
            for (w in minimum..420) {
                val plan = requireNotNull(planDock(w, n, 1f, 56, 0, 0, 24, false))
                check(w - plan.side * 2 >= minimum)
            }
        }
    }

    @Test fun compactDoesNotShrinkLargeTextOrLargerOriginalHeight() {
        assertEquals(DockPlan(21, 21, 147), planDock(1080, 5, 2.625f, 126, 0, 0, 8, true))
        assertEquals(DockPlan(0, 8, 96), planDock(360, 4, 1f, 96, 0, 0, 0, true))
        assertEquals(DockPlan(0, 8, 96), planDock(360, 3, 1f, 96, 0, 0, 0, false))
    }

    @Test fun onlyMatchingInsetsMoveOutOfContentPadding() {
        assertEquals(24, occupiedInset(24, 24))
        assertEquals(0, occupiedInset(28, 24))
        assertEquals(0, occupiedInset(16, 24))
        assertEquals(0, occupiedInset(24, 0))
    }

    @Test fun rejectsInvalidOrUnrecognizedLayouts() {
        for (count in listOf(0, 1, 7)) assertNull(planDock(640, count, 1f, 56, 0, 0, 16, false))
        assertNull(planDock(0, 4, 1f, 56, 0, 0, 16, false))
        assertNull(planDock(360, 4, 1f, 56, 0, -1, 16, false))
        assertNull(planDock(360, 4, Float.NaN, 56, 0, 0, 16, false))
        assertNull(planDock(360, 4, 1f, 56, 0, 0, -1, false))
    }
}
