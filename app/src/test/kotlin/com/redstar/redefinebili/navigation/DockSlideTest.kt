package com.redstar.redefinebili.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gesture logic only; the animator is injected so no framework classes are needed. */
class DockSlideTest {
    private class Target(private val windowWidth: Int = 1000) : DockTouchTarget {
        var offset = 0f
        val placed = mutableListOf<Float>()
        var onDock = false
        override fun offset() = offset
        override fun place(x: Float) {
            offset = x
            placed.add(x)
        }

        override fun hit(x: Float, y: Float) = onDock

        override fun halfAt(x: Float, y: Float) = halfAt(windowWidth, x)
    }

    private val wide = DockPlacement(420, 24, 300)
    private val narrow = DockPlacement(420, 200, 200)

    private fun slide(
        target: Target,
        placement: () -> DockPlacement?,
        canFollow: () -> Boolean = { true },
        reduceMotion: () -> Boolean = { false },
    ) = DockSlide(1f, { target }, placement, canFollow, reduceMotion, animatorsEnabled = { false })

    @Test fun settlesOnTheRightAndFollowsTheTappedHalf() {
        val target = Target()
        val slide = slide(target, { wide })
        slide.sync()
        assertEquals(300f, target.offset, 0f)
        slide.beforeTouch(0, 100f, 500f)
        assertEquals(24f, target.offset, 0f)
        slide.beforeTouch(0, 900f, 500f)
        assertEquals(300f, target.offset, 0f)
        assertEquals(3, target.placed.size)
    }

    @Test fun tappingTheRowItselfKeepsTheSide() {
        val target = Target().apply { onDock = true }
        val slide = slide(target, { wide })
        slide.sync()
        slide.beforeTouch(0, 100f, 500f)
        assertEquals(300f, target.offset, 0f)
        assertEquals(1, target.placed.size)
    }

    @Test fun unfocusedOrImmersedWindowsKeepTheSide() {
        val target = Target()
        val slide = slide(target, { wide }, canFollow = { false })
        slide.sync()
        slide.beforeTouch(0, 100f, 500f)
        assertEquals(300f, target.offset, 0f)
        assertEquals(1, target.placed.size)
    }

    @Test fun narrowWindowsNeverMove() {
        val target = Target()
        val slide = slide(target, { narrow })
        slide.sync()
        slide.beforeTouch(0, 100f, 500f)
        assertEquals(0f, target.offset, 0f)
        assertTrue(target.placed.isEmpty())
        assertFalse(slide.tracksTaps)
    }

    @Test fun reducedMotionPlacesWithoutAnimating() {
        val target = Target()
        val slide = DockSlide(1f, { target }, { wide }, { true }, { true }, animatorsEnabled = { true })
        slide.sync()
        assertEquals(300f, target.offset, 0f)
        slide.beforeTouch(0, 100f, 500f)
        assertEquals(24f, target.offset, 0f)
    }

    @Test fun afterTouchWithoutAHeldDockIsIdle() {
        val target = Target()
        val slide = slide(target, { wide })
        slide.sync()
        slide.afterTouch()
        assertEquals(300f, target.offset, 0f)
        assertEquals(1, target.placed.size)
    }
}