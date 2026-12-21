package com.redstar.redefinebili

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RelativeLayout
import androidx.test.platform.app.InstrumentationRegistry
import com.redstar.redefinebili.SafeArea
import com.redstar.redefinebili.demo.DemoActivity
import com.redstar.redefinebili.demo.PlayerActivity
import com.redstar.redefinebili.navigation.DockSurface
import com.redstar.redefinebili.navigation.HostDock
import com.redstar.redefinebili.player.ImmersivePlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

/** Uses only this project's debug package. It does not change device settings or start Bilibili. */
class WindowTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val density get() = context.resources.displayMetrics.density
    private fun dp(n: Int) = (density * n).roundToInt()

    private fun ui(block: () -> Unit) {
        var failure: Throwable? = null
        instrumentation.runOnMainSync {
            try { block() } catch (t: Throwable) { failure = t }
        }
        failure?.let { throw it }
        instrumentation.waitForIdleSync()
    }

    private fun withPage(type: Class<out Activity>, run: (Activity) -> Unit) {
        val saved = Options.read(context.preferences())
        ui { Options().save(context.preferences()) }
        val page = instrumentation.startActivitySync(Intent(context, type).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            instrumentation.waitForIdleSync()
            run(page)
        } finally {
            ui { page.finish(); saved.save(context.preferences()) }
        }
    }

    @Test fun originalViewsOwnSelectionAndSurviveSettingsChanges() = withPage(DemoActivity::class.java) { page ->
        val home = page.window.decorView.findViewWithTag<View>("home")
        val bar = home.parent as LinearLayout
        val feed = bar.findViewWithTag<View>("feed")
        val layout = bar.layoutParams as RelativeLayout.LayoutParams
        val original = bar.childCount
        ui {
            assertTrue(bar.background is DockSurface)
            assertEquals(dp(16), layout.leftMargin)
            assertTrue(home.isSelected)
            assertTrue(feed.contentDescription.contains("99"))
            assertTrue(feed.performClick())
        }
        ui {
            assertTrue(feed.isSelected)
            assertFalse(home.isSelected)
            assertFalse(feed.contentDescription.contains("99"))
            Options(floating = false).save(context.preferences())
        }
        ui {
            assertFalse(bar.background is DockSurface)
            assertEquals(0, layout.leftMargin)
            assertEquals(original, bar.childCount)
            assertSame(feed, bar.findViewWithTag<View>("feed"))
            assertTrue(feed.isSelected)
            Options(margin = 24, reduceMotion = true, immersive = false).save(context.preferences())
        }
        ui {
            assertEquals(dp(24), layout.leftMargin)
            assertTrue(bar.background is DockSurface)
            assertTrue(feed.isSelected)
            assertTrue(home.performClick())
            assertTrue(home.isSelected)
            assertTrue(bar.findViewWithTag<View>("publish").isClickable)
        }
    }

    @Test fun singleChildHostReservesOnlyDeltaAndRestores() = withPage(DemoActivity::class.java) { page ->
        lateinit var row: FrameLayout
        lateinit var body: FrameLayout
        lateinit var compose: View
        lateinit var dock: HostDock
        ui {
            val parent = FrameLayout(page)
            body = FrameLayout(page).apply { setPadding(0, 0, 0, dp(48)) }
            parent.addView(body, -1, -1)
            row = FrameLayout(page)
            compose = View(page).apply { setBackgroundColor(Color.WHITE) }
            row.addView(compose, -1, -1)
            parent.addView(row, FrameLayout.LayoutParams(-1, dp(48), Gravity.BOTTOM))
            page.setContentView(parent)
            dock = HostDock(row, body)
        }
        val lp = row.layoutParams as FrameLayout.LayoutParams
        ui { assertTrue(dock.update(Options(), SafeArea(), dp(24))) }
        ui {
            repeat(30) { assertTrue(dock.update(Options(), SafeArea(), dp(24))) }
            assertEquals(dp(16), lp.leftMargin)
            assertEquals(dp(24) + dp(8), lp.bottomMargin)
            assertEquals(dp(48) + lp.bottomMargin + dp(4), body.paddingBottom)
            assertTrue(row.clipToOutline)
            assertSame(compose, row.getChildAt(0))
            assertEquals(1, row.childCount)
            dock.restore()
            dock.restore()
        }
        ui {
            assertEquals(0, lp.leftMargin)
            assertEquals(0, lp.bottomMargin)
            assertEquals(dp(48), body.paddingBottom)
            assertFalse(row.clipToOutline)
            assertTrue(dock.update(Options(), SafeArea(), 0))
            // A new padding supplied by the host supersedes our previous value.
            body.setPadding(0, 0, 0, dp(96))
            dock.restore()
            assertEquals(dp(96), body.paddingBottom)
        }
    }

    @Test fun nativeTabHostUsesTheBottomRowNotItsTransparentSkinArea() = withPage(DemoActivity::class.java) { page ->
        lateinit var host: FrameLayout
        lateinit var row: LinearLayout
        lateinit var body: FrameLayout
        lateinit var dock: HostDock
        ui {
            val parent = FrameLayout(page)
            body = FrameLayout(page).apply { setPadding(0, 0, 0, dp(48)) }
            parent.addView(body, -1, -1)
            host = FrameLayout(page).apply { minimumHeight = dp(63) }
            host.addView(View(page).apply { visibility = View.GONE }, -1, dp(52))
            val stack = LinearLayout(page).apply { orientation = LinearLayout.VERTICAL }
            stack.addView(View(page), -1, 1)
            row = LinearLayout(page).apply { setBackgroundColor(Color.WHITE) }
            repeat(5) { i ->
                val tab = View(page).apply { isClickable = true; isSelected = i == 0 }
                row.addView(tab, LinearLayout.LayoutParams(0, -1, 1f))
            }
            stack.addView(row, -1, dp(48))
            host.addView(stack, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
            parent.addView(host, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
            page.setContentView(parent)
            dock = HostDock(host, body, row)
        }
        val first = row.getChildAt(0)
        ui { assertTrue(dock.update(Options(), SafeArea(), 0)) }
        ui {
            repeat(30) { assertTrue(dock.update(Options(), SafeArea(), 0)) }
            assertEquals(dp(16), host.left)
            assertEquals(body.width - 2 * dp(16), row.width)
            val parent = body.parent as ViewGroup
            assertEquals(parent.height - dp(8), host.bottom)
            assertEquals(dp(48), body.paddingBottom)
            assertEquals(dp(8) + dp(4), parent.height - body.height)
            val outline = Outline()
            host.outlineProvider.getOutline(host, outline)
            val bounds = Rect()
            assertTrue(outline.getRect(bounds))
            assertEquals(Rect(0, host.height - row.height, row.width, host.height), bounds)
            assertEquals(dp(48) / 2f, outline.radius, 0f)
            assertSame(first, row.getChildAt(0))
            assertTrue(first.isSelected)
            assertTrue(first.width >= dp(48))
            // The native profile tab drops the home reservation. Do not keep drawing over it.
            body.setPadding(0, 0, 0, 0)
        }
        ui { assertFalse(dock.update(Options(), SafeArea(), 0)) }
        ui {
            assertEquals(0, host.left)
            assertEquals(0, body.paddingBottom)
            assertEquals((body.parent as ViewGroup).height, body.height)
            body.setPadding(0, 0, 0, dp(48))
        }
        ui { assertTrue(dock.update(Options(), SafeArea(), 0)) }
        ui {
            assertEquals(dp(16), host.left)
            assertEquals(dp(48), body.paddingBottom)
            assertEquals(dp(8) + dp(4), (body.parent as ViewGroup).height - body.height)
            // The host enabled a full-width skin; it must no longer be clipped or inset.
            host.getChildAt(0).visibility = View.VISIBLE
        }
        ui { assertFalse(dock.update(Options(), SafeArea(), 0)) }
        ui {
            assertFalse(host.clipToOutline)
            assertEquals(0, host.left)
            assertEquals(body.width, row.width)
            assertEquals(dp(48), body.paddingBottom)
            assertEquals((body.parent as ViewGroup).height, body.height)
            assertTrue(host.getChildAt(0).isShown)
        }
    }

    @Test fun playerAdjustsControlsOnlyAndReleasesThem() = withPage(PlayerActivity::class.java) { page ->
        lateinit var area: FrameLayout
        lateinit var controls: LinearLayout
        lateinit var controller: ImmersivePlayer
        ui {
            Options(immersive = false).save(context.preferences())
            val parent = FrameLayout(page)
            area = FrameLayout(page).apply { setBackgroundColor(Color.BLACK) }
            parent.addView(area, -1, dp(220))
            controls = LinearLayout(page)
            parent.addView(controls, -1, dp(52)) // Sibling toolbar as in the Theseus layout.
            page.setContentView(parent)
            controller = ImmersivePlayer(page.window, area, controls)
        }
        ui {
            val original = area.background as ColorDrawable
            val frameHeight = area.height
            repeat(30) {
                assertTrue(controller.update(dp(48)))
                assertTrue(controller.update(dp(48)))
                assertEquals(dp(48).toFloat(), controls.translationY, 0f)
                assertEquals(frameHeight, area.height)
                assertEquals(0, area.top)
                assertSame(original, area.background)
                controller.restore()
                assertEquals(0f, controls.translationY, 0f)
            }
            assertFalse(controller.update(dp(48), backgroundOnly = true))
            assertFalse(controller.isApplied)
            assertTrue(controller.update(dp(48)))
            controls.translationY = 17f
            assertFalse(controller.update(dp(48)))
            assertEquals(17f, controls.translationY, 0f)
            assertFalse(controller.update(0))
            assertEquals(2, (area.parent as ViewGroup).childCount)
        }
    }

    @Test fun invisibleDetailToolbarKeepsItsStatusGapWithoutTranslation() = withPage(PlayerActivity::class.java) { page ->
        lateinit var area: FrameLayout
        lateinit var toolbar: View
        lateinit var controller: ImmersivePlayer
        ui {
            Options(immersive = false).save(context.preferences())
            val parent = FrameLayout(page)
            area = FrameLayout(page).apply { setBackgroundColor(Color.BLACK) }
            toolbar = View(page).apply { visibility = View.INVISIBLE }
            parent.addView(area, FrameLayout.LayoutParams(-1, dp(220)).apply { topMargin = dp(48) })
            parent.addView(toolbar, FrameLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(48) })
            page.setContentView(parent)
            controller = ImmersivePlayer(page.window, area, toolbar)
        }
        ui {
            val location = IntArray(2)
            area.getLocationInWindow(location)
            val gap = location[1]
            assertTrue(gap > 0)
            assertTrue(controller.update(gap, backgroundOnly = true))
            assertTrue(controller.isApplied)
            assertEquals(View.INVISIBLE, toolbar.visibility)
            assertEquals(0f, toolbar.translationY, 0f)
            assertEquals(dp(48), area.top)
            controller.restore()
            assertFalse(controller.isApplied)
            area.background = null
            assertFalse(controller.update(gap, backgroundOnly = true))
        }
    }
}
