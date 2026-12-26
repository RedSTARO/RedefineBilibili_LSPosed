package com.redstar.redefinebili.navigation

import android.app.Activity
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.Window
import android.widget.FrameLayout
import com.redstar.redefinebili.Options
import com.redstar.redefinebili.SafeArea
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The single-child Compose wrapper persists when the host switches tabs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w608dp-h860dp-port-440dpi")
class HostDockTest {
    private val activity = Robolectric.buildActivity(Activity::class.java)
    private val page = activity.get()
    private val parent = FrameLayout(page)
    private val body = FrameLayout(page)
    private val bar = FrameLayout(page)
    private val row = View(page)
    private val params get() = bar.layoutParams as FrameLayout.LayoutParams
    private lateinit var dock: HostDock
    private val originalProvider = bar.outlineProvider
    private val height = 2364
    private val rowHeight = 140
    private val gap = 22 // 8 dp, the exact distance the row climbed per layout at 440 dpi.

    @Before fun setup() {
        page.requestWindowFeature(Window.FEATURE_NO_TITLE)
        activity.setup()
        body.setPadding(0, 0, 0, rowHeight)
        parent.addView(body, MATCH_PARENT, MATCH_PARENT)
        bar.addView(row, MATCH_PARENT, MATCH_PARENT)
        parent.addView(bar, FrameLayout.LayoutParams(MATCH_PARENT, rowHeight, Gravity.BOTTOM))
        page.setContentView(parent)
        dock = HostDock(bar, body, reduceMotion = { true })
        layout()
    }

    @After fun cleanup() {
        if (::dock.isInitialized) dock.restore()
        activity.pause().stop().destroy()
    }

    private fun layout(width: Int = 1672) {
        fun exact(px: Int) = View.MeasureSpec.makeMeasureSpec(px, View.MeasureSpec.EXACTLY)
        val decor = page.window.decorView
        decor.measure(exact(1672), exact(height))
        decor.layout(0, 0, 1672, height)
        parent.measure(exact(width), exact(height))
        parent.layout(0, 0, width, height)
    }

    private fun update(inset: Int = 0, width: Int = 1672) {
        assertTrue(dock.update(Options(), SafeArea(bottom = inset), inset))
        layout(width)
    }

    private fun tap(fraction: Float) {
        val time = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(time, time, action, bar.x + bar.width * fraction, bar.y + rowHeight / 2f, 0)
            try {
                dock.beforeTouch(event)
                assertTrue(parent.dispatchTouchEvent(event))
                if (action == MotionEvent.ACTION_UP) dock.afterTouch()
            } finally { event.recycle() }
        }
        shadowOf(Looper.getMainLooper()).idle()
        layout()
    }

    @Test fun aMeasuredRowMayReceiveItsFirstContentReservationLater() {
        body.setPadding(0, 0, 0, 0)
        layout()
        repeat(4) { assertFalse(dock.update(Options(), SafeArea(), 0)) }
        assertEquals(0, params.bottomMargin)
        assertEquals(0, body.paddingBottom)
        assertFalse(bar.clipToOutline)
        assertFalse(bar.isLayoutRequested)
        body.setPadding(0, 0, 0, rowHeight)
        layout()
        update()
        assertEquals(gap, params.bottomMargin)
        assertEquals(173, body.paddingBottom)
        dock.restore()
        assertEquals(rowHeight, body.paddingBottom)
    }

    @Test fun followingMineHomeNeverRebaseOnTheFloatingMargin() {
        val pages = listOf(0, 0, rowHeight)
        var clicks = 0
        row.setOnClickListener { body.setPadding(0, 0, 0, pages[clicks++]) }
        update()
        assertEquals(970, bar.width)
        assertEquals(669f, bar.x, 0f)
        for (tab in listOf(0.3f, 0.9f, 0.1f)) {
            tap(tab)
            repeat(120) { frame ->
                update()
                assertEquals("tab=$tab frame=$frame", height - gap, bar.bottom)
                assertEquals(669f, bar.x, 0f)
                assertEquals(173, body.paddingBottom)
                assertEquals(height - 173, body.height - body.paddingBottom)
            }
        }
        assertEquals(3, clicks)
        dock.restore()
        layout()
        assertEquals(rowHeight, body.paddingBottom)
        assertEquals(0, params.bottomMargin)
        assertEquals(0f, bar.translationX, 0f)
        assertEquals(MATCH_PARENT, params.width)
        assertSame(originalProvider, bar.outlineProvider)
        assertFalse(bar.clipToOutline)
    }

    @Test fun repeatedHostPaddingAndLayoutParamCopiesKeepTheOriginalVerticalAnchor() {
        params.bottomMargin = 17
        bar.layoutParams = params
        layout()
        update()
        repeat(32) { i ->
            bar.layoutParams = FrameLayout.LayoutParams(params)
            body.setPaddingRelative(8, 12, 16, if (i % 2 == 0) rowHeight else 0)
            layout()
            update()
        }
        repeat(10) { update() }
        assertEquals(17 + gap, params.bottomMargin)
        assertEquals(height - 17 - gap, bar.bottom)
        assertEquals(190, body.paddingBottom)
        assertEquals(669f, bar.x, 0f)
        assertFalse(bar.isLayoutRequested)
        dock.restore()
        assertEquals(17, params.bottomMargin)
        assertEquals(0, body.paddingBottom)
        assertEquals(8, body.paddingStart)
        assertEquals(12, body.paddingTop)
        assertEquals(16, body.paddingEnd)
        assertEquals(0f, bar.translationX, 0f)
    }

    @Test fun insetsAndPagePaddingCanChangeIndependentlyOnNarrowWindows() {
        val width = 1080
        layout(width)
        update(66, width)
        body.setPadding(0, 0, 0, 0)
        layout(width)
        repeat(8) { update(66, width) }
        assertEquals(66 + gap, params.bottomMargin)
        update(0, width)
        assertEquals(gap, params.bottomMargin)
        assertEquals(173, body.paddingBottom)
        body.setPadding(0, 0, 0, 280)
        layout(width)
        repeat(8) { update(0, width) }
        assertEquals(280, body.paddingBottom)
        dock.restore()
        assertEquals(280, body.paddingBottom)
        assertEquals(0, params.bottomMargin)
    }

    @Test fun hostCanResetTheWrapperWithoutLosingItsOriginalBounds() {
        update()
        repeat(3) {
            bar.layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, rowHeight, Gravity.BOTTOM)
            bar.translationX = 0f
            bar.outlineProvider = originalProvider
            bar.clipToOutline = false
            bar.elevation = 0f
            layout()
            update()
            assertEquals(height - gap, bar.bottom)
            assertEquals(669f, bar.x, 0f)
            assertTrue(bar.clipToOutline)
        }
        val customMargin = 96
        params.bottomMargin = customMargin
        bar.layoutParams = params
        layout()
        assertFalse(dock.update(Options(), SafeArea(), 0))
        layout()
        assertEquals(customMargin, params.bottomMargin)
        assertEquals(0f, bar.translationX, 0f)
        assertSame(originalProvider, bar.outlineProvider)
    }
}
