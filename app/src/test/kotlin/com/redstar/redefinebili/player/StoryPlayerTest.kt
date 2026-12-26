@file:Suppress("DEPRECATION")

package com.redstar.redefinebili.player

import android.app.Activity
import android.graphics.Rect
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.Window
import android.widget.FrameLayout
import com.redstar.redefinebili.HostViews
import com.redstar.redefinebili.Options
import com.redstar.redefinebili.SafeArea
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tv.danmaku.biliplayerimpl.controlcontainer.Config as Screen
import tv.danmaku.biliplayerimpl.controlcontainer.ControlContainer
import tv.danmaku.biliplayerimpl.controlcontainer.Mode

/** Reproduce activity_story_video and the tab dialog attached to its reusable side container. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w860dp-h608dp-land-440dpi")
class StoryPlayerTest {
    private val activity = Robolectric.buildActivity(Activity::class.java)
    private val page = activity.get()
    private val window get() = page.window
    private val decor get() = window.decorView
    private val ids = HashMap<String, Int>()
    private fun key(name: String) = ids.getOrPut(name) { View.generateViewId() }
    private fun frame(name: String) = FrameLayout(page).apply { id = key(name) }
    private val root = frame("story_activity_root")
    private val pageContainer = frame("story_page_container")
    private val video = frame("video_view")
    private val surface = View(page)
    private val pager = frame("story_view_pager")
    private val transport = ControlContainer(page).apply { id = key("control_container") }
    private val overlay = frame("fl_root_container")
    private val pane = frame("fl_right_side_container")
    private val sheet = frame("sheet")
    private val dialog = frame("root")
    private val tabs = frame("story_bottom_tab_layout")
    private val comments = frame("story_bottom_pager")
    private val combo = frame("likeCombo")
    private val right = Options(videoOnRight = true, immersive = false)
    private val safe = SafeArea(top = 140, right = 140, side = 140)
    private lateinit var host: HostViews
    private var width = 2364
    private var height = 1672

    @Before fun setup() {
        page.requestWindowFeature(Window.FEATURE_NO_TITLE)
        activity.setup()
        window.setDecorFitsSystemWindows(false)
        root.addView(pageContainer)
        root.addView(View(page).apply { visibility = View.GONE; id = key("story_landscape_comment_navigation_background") })
        root.addView(overlay)
        root.addView(combo.apply { visibility = View.GONE })
        pageContainer.addView(video)
        video.addView(surface, 1333, MATCH_PARENT)
        pageContainer.addView(pager, 1333, MATCH_PARENT)
        pager.addView(transport)
        pageContainer.addView(frame("story_landscape_comment").apply { visibility = View.GONE })
        overlay.setPadding(0, safe.top, 0, 0)
        overlay.addView(pane, FrameLayout.LayoutParams(1031, MATCH_PARENT, Gravity.RIGHT))
        pane.addView(sheet)
        sheet.addView(dialog)
        dialog.addView(tabs, MATCH_PARENT, 132)
        dialog.addView(comments, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT).apply { topMargin = 132 })
        page.setContentView(root)
        layout()
        host = HostViews(page, HashMap(ids))
    }

    @After fun cleanup() {
        if (::host.isInitialized) host.restore()
        activity.pause().stop().destroy()
    }

    private fun layout() {
        fun exactly(size: Int) = View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY)
        decor.measure(exactly(width), exactly(height))
        decor.layout(0, 0, width, height)
    }

    private fun update(options: Options = right) {
        layout()
        host.update(options, safe)
    }

    private fun bounds(view: View): Rect {
        val xy = IntArray(2)
        view.getLocationInWindow(xy)
        return Rect(xy[0], xy[1], xy[0] + view.width, xy[1] + view.height)
    }

    private fun assertOriginal() {
        assertEquals(0f, pageContainer.translationX, 0f)
        assertEquals(0f, pane.translationX, 0f)
        assertEquals(MATCH_PARENT, video.layoutParams.width)
    }

    @Test fun realFourSiblingLayoutMovesPictureControlsAndTouchesEvenInStoryFullscreen() {
        transport.currentControlContainerConfig = Screen(Mode.VERTICAL_FULLSCREEN, null)
        val params = video.layoutParams
        update()
        repeat(12) { host.update(right, safe) }
        assertEquals(Rect(1031, 0, 2364, 1672), bounds(surface))
        assertEquals(bounds(surface), bounds(transport))
        assertEquals(Rect(0, 140, 1031, 1672), bounds(pane))
        assertEquals(0f, combo.translationX, 0f)
        assertSame(params, video.layoutParams)
        assertEquals(MATCH_PARENT, params.width)
        assertFalse(root.isLayoutRequested)
        var hit: View? = null
        for (view in listOf(transport, tabs, comments)) view.setOnTouchListener { target, _ -> hit = target; true }
        fun tap(x: Int, y: Int, expected: View) {
            hit = null
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val event = MotionEvent.obtain(0, 1, action, x.toFloat(), y.toFloat(), 0)
                decor.dispatchTouchEvent(event)
                event.recycle()
            }
            assertSame(expected, hit)
        }
        tap(100, 190, tabs)
        tap(980, 780, comments)
        tap(2212, 807, transport)
        update(Options())
        assertOriginal()
        tap(1460, 190, tabs)
        tap(1220, 807, transport)
    }

    @Test fun anEmptyHiddenOrUnrelatedSheetAndFullWidthPagerNeverMoveTheVideo() {
        update()
        assertEquals(1031, bounds(pager).left)
        pane.removeView(sheet)
        update()
        assertOriginal()
        pane.addView(frame("collection"))
        update()
        assertOriginal()
        pane.addView(sheet)
        sheet.visibility = View.GONE
        update()
        assertOriginal()
        sheet.visibility = View.VISIBLE
        pager.layoutParams = pager.layoutParams.apply { width = MATCH_PARENT }
        update()
        assertOriginal()
    }

    @Test fun followTheRevealedWidthDuringDragResizeAndCloseWithoutResizingTheHost() {
        for (reveal in listOf(0, 300, 1031, 80, 0)) {
            pager.layoutParams = pager.layoutParams.apply { width = this@StoryPlayerTest.width - reveal }
            layout()
            sheet.offsetLeftAndRight(1031 - reveal - sheet.left)
            host.update(right, safe)
            assertEquals(reveal, bounds(pager).left)
            assertEquals(width, bounds(pager).right)
            if (reveal > 0) assertEquals(0, bounds(sheet).left)
            assertEquals(MATCH_PARENT, video.layoutParams.width)
        }
        assertOriginal()
        width = 2048
        pane.layoutParams = pane.layoutParams.apply { width = 750 }
        pager.layoutParams = pager.layoutParams.apply { width = 1298 }
        update()
        assertEquals(Rect(750, 0, 2048, 1672), bounds(transport))
        assertEquals(Rect(0, 140, 750, 1672), bounds(pane))
        width = 1672
        height = 2364
        update()
        assertOriginal()
    }

    @Test fun respectHostOffsetsAndRebindAfterPageReplacement() {
        pane.translationX = -safe.right.toFloat()
        pager.layoutParams = pager.layoutParams.apply { width = 1333 - safe.right }
        update()
        assertEquals(0, bounds(pane).left)
        assertEquals(1031, bounds(transport).left)
        assertEquals(2364 - safe.right, bounds(transport).right)
        host.restore()
        assertEquals(-safe.right.toFloat(), pane.translationX, 0f)
        update()
        pane.translationX = 17f
        update()
        assertEquals(0f, pageContainer.translationX, 0f)
        assertEquals(17f, pane.translationX, 0f)
        pane.translationX = 0f
        pager.layoutParams = pager.layoutParams.apply { width = 1333 }
        update()
        assertEquals(1031, bounds(pager).left)
        page.setContentView(frame("unknown"))
        update()
        assertOriginal()
        page.setContentView(root)
        update()
        assertEquals(1031, bounds(pager).left)
        pageContainer.translationX = 9f
        host.restore()
        assertEquals(9f, pageContainer.translationX, 0f)
        assertEquals(0f, pane.translationX, 0f)
    }

    @Test fun missingIdsWrongParentsAndUnrecognizedGeometryAreNotGuessed() {
        assertNull(StoryPlayer.bind(window) { 0 })
        overlay.removeView(pane)
        root.addView(pane)
        update()
        assertOriginal()
        root.removeView(pane)
        overlay.addView(pane)
        pageContainer.scaleX = 0.5f
        update()
        assertOriginal()
        pageContainer.scaleX = 1f
        pager.layoutParams = pager.layoutParams.apply { width = 222 }
        update()
        assertOriginal()
    }
}
