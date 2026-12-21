package com.redstar.redefinebili.navigation

import android.content.Intent
import android.graphics.Color
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RelativeLayout
import androidx.test.platform.app.InstrumentationRegistry
import com.redstar.redefinebili.Options
import com.redstar.redefinebili.SafeArea
import com.redstar.redefinebili.demo.DemoActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

/** A single native host persists as its tabs change. No third-party activities or settings. */
class HostDockTransitionTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private fun dp(n: Int) = (context.resources.displayMetrics.density * n).roundToInt()

    private fun ui(block: () -> Unit) {
        var error: Throwable? = null
        instrumentation.runOnMainSync { error = runCatching(block).exceptionOrNull() }
        error?.let { throw it }
        instrumentation.waitForIdleSync()
    }

    private inner class Fixture(page: DemoActivity) {
        val parent = FrameLayout(page)
        val body = FrameLayout(page).apply { setPadding(0, 0, 0, dp(48)) }
        val host = FrameLayout(page).apply { minimumHeight = dp(63) }
        val skin = View(page).apply { visibility = View.GONE }
        val row = LinearLayout(page).apply { setBackgroundColor(Color.WHITE) }
        val followingId = View.generateViewId()
        val mallId = View.generateViewId()
        val mallBodyId = View.generateViewId()
        val mallHeaderId = View.generateViewId()
        val dock = HostDock(host, body, row, followingId, mallId, mallBodyId, mallHeaderId)

        init {
            parent.addView(body, -1, -1)
            host.addView(skin, -1, dp(52))
            val stack = LinearLayout(page).apply { orientation = LinearLayout.VERTICAL }
            stack.addView(View(page), -1, 1)
            repeat(5) { index ->
                val tab = View(page).apply { isClickable = true; isSelected = index == 0 }
                row.addView(tab, LinearLayout.LayoutParams(0, -1, 1f))
            }
            stack.addView(row, -1, dp(48))
            host.addView(stack, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
            parent.addView(host, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
            page.setContentView(parent)
        }

        fun update() = dock.update(Options(), SafeArea(), 0)

        fun addFollowing() = LinearLayout(body.context).apply {
            id = followingId
            orientation = LinearLayout.VERTICAL
            addView(View(context), -1, dp(92))
            addView(FrameLayout(context), LinearLayout.LayoutParams(-1, 0, 1f))
            body.addView(this, -1, -1)
            body.setPadding(0, 0, 0, 0)
        }
    }

    private fun withHost(test: Fixture.() -> Unit) {
        val page = instrumentation.startActivitySync(
            Intent(context, DemoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        ) as DemoActivity
        try {
            lateinit var fixture: Fixture
            ui { fixture = Fixture(page) }
            fixture.test()
        } finally {
            ui { page.finish() }
        }
    }

    @Test fun transientHiddenRowAndSkinDoNotPoisonTheNextTab() = withHost {
        val selected = row.getChildAt(1)
        ui { assertTrue(update()) }
        ui {
            assertEquals(dp(16), host.left)
            row.visibility = View.INVISIBLE
        }
        ui { assertFalse(update()) }
        ui {
            assertEquals(View.INVISIBLE, row.visibility)
            assertFalse(host.clipToOutline)
            assertEquals(parent.height, body.height)
            row.getChildAt(0).isSelected = false
            selected.isSelected = true
            row.visibility = View.VISIBLE
        }
        ui { assertTrue(update()) }
        ui {
            assertTrue(host.clipToOutline)
            assertEquals(dp(16), host.left)
            skin.visibility = View.VISIBLE
        }
        ui { assertFalse(update()) }
        ui {
            assertTrue(skin.isShown)
            assertEquals(0, host.left)
            skin.visibility = View.GONE
        }
        ui { assertTrue(update()) }
        ui {
            assertTrue(update())
            assertTrue(selected.isSelected)
            assertSame(selected, row.getChildAt(1))
            assertEquals(dp(16), host.left)
            assertEquals(dp(8) + dp(4), parent.height - body.height)
            dock.restore()
        }
    }

    @Test fun coordinatorOverrideIsNotRetriedOrOverwritten() = withHost {
        ui { assertTrue(update()) }
        ui {
            val layout = body.layoutParams as FrameLayout.LayoutParams
            layout.bottomMargin = dp(28)
            body.layoutParams = layout
        }
        ui { assertFalse(update()) }
        ui {
            assertEquals(dp(28), parent.height - body.height)
            assertEquals(0, host.left)
            val layout = body.layoutParams as FrameLayout.LayoutParams
            layout.bottomMargin = 0
            body.layoutParams = layout
        }
        ui { assertFalse(update()) }
    }

    @Test fun homeFollowingHomeUsesOnlyTheActiveReservationAndKeepsTouchDispatch() = withHost {
        lateinit var following: LinearLayout
        lateinit var home: FrameLayout
        val tab = row.getChildAt(1)
        val gap = dp(8) + dp(4)
        var clicks = 0
        ui {
            home = FrameLayout(body.context)
            body.addView(home, -1, -1)
            tab.setOnClickListener { clicks++ }
        }
        ui { assertTrue(update()) }
        ui {
            assertEquals(gap, parent.height - body.height)
            home.visibility = View.GONE // Its stale bounds must not count towards the next page.
            following = addFollowing()
            row.getChildAt(0).isSelected = false
            tab.isSelected = true
        }
        ui { assertTrue(update()) }
        ui {
            repeat(30) { assertTrue(update()) }
            assertEquals(0, body.paddingBottom)
            assertEquals(dp(48) + gap, parent.height - body.height)
            assertEquals(body.height, following.height)
            assertEquals(following.height, following.getChildAt(1).bottom)
            val y = host.bottom - row.height
            assertEquals(dp(4), y - body.bottom)
            assertEquals(dp(16), host.left)
            assertSame(tab, row.getChildAt(1))
            assertTrue(tab.isSelected)
            val time = SystemClock.uptimeMillis()
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val event = MotionEvent.obtain(time, time, action, host.left + tab.left + tab.width / 2f,
                    y + tab.height / 2f, 0)
                try { assertTrue(parent.dispatchTouchEvent(event)) } finally { event.recycle() }
            }
        }
        ui {
            assertEquals(1, clicks)
            following.visibility = View.GONE
            home.visibility = View.VISIBLE
            body.setPadding(0, 0, 0, dp(48))
            tab.isSelected = false
            row.getChildAt(0).isSelected = true
        }
        ui { assertTrue(update()) }
        ui {
            assertEquals(gap, parent.height - body.height)
            assertEquals(body.height - dp(48), home.height)
            assertEquals(dp(16), host.left)
            assertTrue(row.getChildAt(0).isSelected)
            dock.restore()
        }
        ui {
            assertEquals(dp(48), body.paddingBottom)
            assertEquals(parent.height, body.height)
            assertEquals(0, host.left)
        }
    }

    @Test fun zeroPaddingNeedsAMeasuredKnownPageWithNoCompetingOverlay() = withHost {
        lateinit var following: LinearLayout
        lateinit var overlay: View
        ui { following = addFollowing().apply { id = View.generateViewId() } }
        ui {
            assertFalse(update())
            following.id = followingId
            overlay = View(body.context)
            body.addView(overlay, -1, dp(48))
        }
        ui {
            assertFalse(update())
            overlay.visibility = View.GONE
            following.layoutParams = FrameLayout.LayoutParams(-1, dp(168))
        }
        ui {
            assertFalse(update())
            following.layoutParams = FrameLayout.LayoutParams(-1, -1)
        }
        ui { assertTrue(dock.update(Options(), SafeArea(), dp(24))) }
        ui {
            assertEquals(dp(48) + dp(24) + dp(8) + dp(4), parent.height - body.height)
            dock.restore()
        }
        ui {
            assertEquals(0, body.paddingBottom)
            assertEquals(parent.height, body.height)
            assertEquals(0, host.left)
        }
    }

    @Test fun mallReservesItsActualBodyNotTheOverlappingTipsLayer() = withHost {
        lateinit var mall: RelativeLayout
        lateinit var viewport: FrameLayout
        val headerHeight = dp(92)
        ui {
            addFollowing().visibility = View.GONE
            mall = RelativeLayout(body.context).apply { id = mallId }
            mall.addView(LinearLayout(body.context), -1, -1) // Decoration behind content.
            viewport = FrameLayout(body.context).apply { id = mallBodyId }
            mall.addView(viewport, RelativeLayout.LayoutParams(-1, -1).apply { topMargin = headerHeight })
            mall.addView(LinearLayout(body.context), RelativeLayout.LayoutParams(-1, -1).apply {
                topMargin = headerHeight // The tips layer must not stand in for a missing viewport.
            })
            mall.addView(LinearLayout(body.context).apply { id = mallHeaderId }, -1, headerHeight)
            body.addView(mall, -1, -1)
        }
        ui { assertTrue(update()) }
        ui {
            assertTrue(update())
            assertEquals(dp(16), host.left)
            assertEquals(dp(48) + dp(8) + dp(4), parent.height - body.height)
            assertEquals(0, body.paddingBottom)
            assertEquals(headerHeight, viewport.top)
            assertEquals(body.height, viewport.bottom)
            viewport.visibility = View.GONE
        }
        ui { assertFalse(update()) }
        ui {
            assertEquals(0, host.left)
            assertEquals(parent.height, body.height)
            viewport.visibility = View.VISIBLE
            viewport.layoutParams = RelativeLayout.LayoutParams(-1, -1).apply { topMargin = headerHeight + 1 }
        }
        ui {
            assertFalse(update())
            viewport.layoutParams = RelativeLayout.LayoutParams(-1, -1).apply { topMargin = headerHeight }
        }
        ui { assertTrue(update()) }
        ui { dock.restore() }
    }

    @Test fun narrowWindowRecoversAfterNativeTouchTargetsFitAgain() = withHost {
        val minimum = dp(48) * row.childCount
        ui {
            addFollowing()
            parent.layoutParams = parent.layoutParams.apply { width = minimum - 1 }
        }
        ui {
            assertFalse(update())
            assertEquals(parent.height, body.height)
            parent.layoutParams = parent.layoutParams.apply { width = minimum + 2 * dp(8) }
        }
        ui { assertTrue(update()) }
        ui {
            assertTrue(update())
            assertEquals(dp(8), host.left)
            repeat(row.childCount) { assertEquals(dp(48), row.getChildAt(it).width) }
            dock.restore()
        }
    }
}
