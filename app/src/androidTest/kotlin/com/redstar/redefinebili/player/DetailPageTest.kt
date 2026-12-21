package com.redstar.redefinebili.player

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.FrameLayout.LayoutParams as Frame
import androidx.test.platform.app.InstrumentationRegistry
import com.bilibili.cron.SurfaceInternalView
import com.redstar.redefinebili.Options
import com.redstar.redefinebili.demo.PlayerActivity
import com.redstar.redefinebili.preferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Only the debug app runs. The renderer and controls are geometry fixtures, not a real player. */
class DetailPageTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun ui(block: () -> Unit) {
        var failure: Throwable? = null
        instrumentation.runOnMainSync { failure = runCatching(block).exceptionOrNull() }
        failure?.let { throw it }
        instrumentation.waitForIdleSync()
    }

    private fun page(usePadding: Boolean, test: Fixture.() -> Unit) {
        val context = instrumentation.targetContext
        val saved = Options.read(context.preferences())
        var page: Activity? = null
        try {
            ui { Options(immersive = false).save(context.preferences()) }
            val activity = instrumentation.startActivitySync(
                Intent(context, PlayerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            page = activity
            instrumentation.waitForIdleSync()
            lateinit var fixture: Fixture
            ui { fixture = Fixture(activity, usePadding) }
            try { fixture.test() } finally { ui { fixture.controller.restore() } }
        } finally {
            ui { page?.finish(); saved.save(context.preferences()) }
        }
    }

    private class Fixture(page: Activity, usePadding: Boolean) {
        val content = page.findViewById<FrameLayout>(android.R.id.content)!!
        val inset = (48 * page.resources.displayMetrics.density).toInt()
        val pictureHeight = page.window.decorView.width * 9 / 16
        val root = FrameLayout(page)
        val picture = SurfaceInternalView(page)
        val controls = FrameLayout(page).apply { id = View.generateViewId() }
        val seek = View(page).apply { isClickable = true }
        val top = View(page).apply { visibility = View.INVISIBLE; isClickable = true }
        val shadow = View(page)
        val round = FrameLayout(page)
        val overlay = FrameLayout(page)
        val controller: ImmersivePlayer

        init {
            content.setBackgroundColor(Color.BLACK)
            val area = FrameLayout(page)
            val video = FrameLayout(page)
            val header = FrameLayout(page)
            val collapsing = FrameLayout(page)
            val renderFrame = FrameLayout(page).apply { isFocusable = true }
            renderFrame.addView(picture, -1, -1)
            video.addView(renderFrame, -1, pictureHeight)
            video.addView(controls, -1, pictureHeight)
            controls.addView(seek, Frame(-1, inset, Gravity.BOTTOM))
            area.addView(video, -1, -1)
            header.addView(collapsing, -1, -1)
            collapsing.addView(shadow, -1, inset + 20)
            collapsing.addView(top, -1, inset + 10)
            root.addView(area, -1, -1)
            root.addView(header, -1, pictureHeight)
            root.addView(round, Frame(-1, -1).apply { topMargin = pictureHeight })
            root.addView(overlay, -1, -1)
            page.setContentView(root, Frame(-1, -1).apply { topMargin = if (usePadding) 0 else inset })
            if (usePadding) content.setPaddingRelative(0, inset, 0, 0)
            controller = ImmersivePlayer(page.window, area, top, DetailViews(video, round, overlay, controls.id, shadow))
        }

        fun update() = controller.update(inset, backgroundOnly = top.visibility == View.INVISIBLE)

        fun checkPositions(origin: Int) {
            val xy = IntArray(2)
            fun y(view: View): Int { view.getLocationInWindow(xy); return xy[1] }
            assertEquals(origin, y(picture))
            assertEquals(origin, y(controls))
            assertEquals(pictureHeight, picture.height)
            assertEquals(pictureHeight, controls.height)
            assertEquals(origin + pictureHeight, y(seek) + seek.height)
            assertEquals(origin + pictureHeight, y(round))
            assertEquals(content.height, y(round) + round.height)
            assertEquals(inset, y(top))
            assertEquals(inset, y(shadow))
        }
    }

    @Test fun oneMarginMovesTheWholePageNotTheToolbar() = page(usePadding = false) {
        ui {
            checkPositions(inset)
            assertFalse(update()) // The request itself is not evidence of a measured frame.
            assertFalse(controller.isVideoEdgeToEdge)
        }
        ui {
            assertTrue(update())
            assertTrue(controller.isVideoEdgeToEdge)
            assertEquals(View.INVISIBLE, top.visibility)
            checkPositions(0)
            top.visibility = View.VISIBLE
        }
        ui {
            repeat(30) { assertTrue(update()); checkPositions(0) }
            controller.restore()
            controller.restore()
            assertFalse(controller.isVideoEdgeToEdge)
        }
        ui { checkPositions(inset) }
    }

    @Test fun compositedSurfaceShowsThroughTheStatusAreaOnlyWhileEnabled() = page(usePadding = false) {
        val x = picture.width / 3
        val inStatus = inset * 4 / 5
        val inPicture = inset + pictureHeight / 2
        val automation = instrumentation.uiAutomation
        fun isGreen(color: Int) = Color.green(color) > 48 && Color.red(color) < 20 && Color.blue(color) < 20
        fun assertFrame(inHeader: Boolean) {
            // The surface producer and its compositor run separately from the View traversal.
            // Never keep or export the screenshot: only compare two pixels of this local fixture.
            repeat(25) {
                val bitmap = automation.takeScreenshot()
                if (bitmap != null) {
                    val matches = try {
                        isGreen(bitmap.getPixel(x, inPicture)) && isGreen(bitmap.getPixel(x, inStatus)) == inHeader
                    } finally { bitmap.recycle() }
                    if (matches) return
                }
                SystemClock.sleep(40)
            }
            throw AssertionError("Test frame visibility under the status area should be $inHeader")
        }
        assertFrame(false)
        ui { assertFalse(update()) }
        ui { assertTrue(update()); checkPositions(0) }
        assertFrame(true)
        ui { controller.restore() }
        assertFrame(false)
    }

    @Test fun paddingRestoresOnPendingCancellationAndLaterUnknownControls() = page(usePadding = true) {
        ui {
            assertFalse(update())
            assertEquals(0, content.paddingTop)
            assertFalse(update()) // The owner, rather than the page, has a pending traversal.
            assertEquals(0, content.paddingTop)
            controller.restore()
            assertEquals(inset, content.paddingTop)
        }
        ui { assertFalse(update()) }
        ui {
            assertTrue(update())
            checkPositions(0)
            overlay.addView(View(root.context).apply { isClickable = true }, inset, inset)
        }
        ui {
            assertFalse(update())
            assertFalse(controller.isVideoEdgeToEdge)
            assertEquals(inset, content.paddingTop)
        }
        ui { checkPositions(inset) }
    }

    @Test fun hostRewriteWinsAndIsNotRetried() = page(usePadding = false) {
        ui { assertFalse(update()) }
        ui {
            assertTrue(update())
            val margin = root.layoutParams as Frame
            margin.topMargin = inset + 8
            root.layoutParams = margin
        }
        ui {
            assertFalse(update())
            assertEquals(inset + 8, root.top)
            val margin = root.layoutParams as Frame
            margin.topMargin = inset
            root.layoutParams = margin
        }
        ui {
            assertFalse(update())
            assertEquals(inset, (root.layoutParams as Frame).topMargin)
            checkPositions(inset)
        }
    }

    @Test fun insetMigratingFromContentToRootIsNotRestoredTwice() = page(usePadding = true) {
        ui {
            assertFalse(update())
            assertEquals(0, content.paddingTop)
            val margin = root.layoutParams as Frame
            margin.topMargin = inset
            root.layoutParams = margin
            controller.restore() // Inset already moved; geometry still represents the previous pass.
            assertEquals(0, content.paddingTop)
        }
        ui { checkPositions(inset) }
    }

    @Test fun insetMigratingFromRootToContentIsNotRestoredTwice() = page(usePadding = false) {
        ui { assertFalse(update()) }
        ui {
            assertTrue(update())
            content.setPadding(0, inset, 0, 0)
        }
        ui {
            assertFalse(update())
            assertEquals(0, (root.layoutParams as Frame).topMargin)
            assertEquals(inset, content.paddingTop)
            checkPositions(inset)
        }
    }
}
