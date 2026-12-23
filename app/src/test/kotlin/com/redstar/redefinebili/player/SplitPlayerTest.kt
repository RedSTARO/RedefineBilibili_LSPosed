@file:Suppress("DEPRECATION")

package com.redstar.redefinebili.player

import android.app.Activity
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.MarginLayoutParams
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.constraintlayout.widget.ConstraintLayout.LayoutParams as Constraints
import com.bilibili.cron.SurfaceInternalView
import com.bilibili.magicasakura.widgets.TintToolbar
import com.bilibili.playerbizcommonv2.view.RoundFrameLayout
import com.bilibili.ship.theseus.united.widget.TheseusAncestorLayout
import com.bilibili.ship.theseus.united.widget.TouchAwareConstraintLayout
import com.bilibili.ship.theseus.united.widget.TouchAwareToolbar
import com.redstar.redefinebili.BUILD_924
import com.redstar.redefinebili.HostViews
import com.redstar.redefinebili.Options
import com.redstar.redefinebili.SafeArea
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import tv.danmaku.biliplayerimpl.controlcontainer.Config as Screen
import tv.danmaku.biliplayerimpl.controlcontainer.ControlContainer
import tv.danmaku.biliplayerimpl.controlcontainer.Mode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w860dp-h608dp-land-440dpi")
class SplitPlayerTest {
    private val activity = Robolectric.buildActivity(Activity::class.java)
    private val page = activity.get()
    private val window get() = page.window
    private val decor get() = window.decorView
    private val content get() = window.findViewById<FrameLayout>(android.R.id.content)!!
    private val ids = HashMap<String, Int>()
    private fun key(name: String) = ids.getOrPut(name) { View.generateViewId() }
    private val root = ConstraintLayout(page).apply { id = key("lin_wrapper") }
    private val area = FrameLayout(page).apply { id = key("video_area") }
    private val panel = FrameLayout(page).apply { id = key("coordinator_layout") }
    private val video = FrameLayout(page).apply { id = key("video_container") }
    private val picture = SurfaceView(page)
    private val transport = ControlContainer(page).apply { id = key("control_container") }
    private val toolbar = TintToolbar(page).apply { id = key("nav_top_bar") }
    private val shadow = View(page).apply { id = key("shadow") }
    private val details = TouchAwareConstraintLayout(page).apply { id = key("content_container") }
    private val tabs = View(page).apply { id = key("tabs"); isClickable = true }
    private val overlay = FrameLayout(page).apply { id = key("fl_root_container") }
    private val right = Options(videoOnRight = true)
    private val safe = SafeArea(top = 140, right = 140, side = 140)
    private lateinit var host: HostViews
    private var width = 2364
    private var height = 1672

    @Before fun setup() {
        page.requestWindowFeature(Window.FEATURE_NO_TITLE)
        activity.setup()
        window.setDecorFitsSystemWindows(false)
        layout()
        // Recreate the actual four siblings and the 375dp pane seen on a 440dpi foldable.
        root.addView(area, Constraints(0, MATCH_PARENT).apply {
            leftToLeft = Constraints.PARENT_ID
            rightToLeft = details.id
        })
        root.addView(panel, Constraints(0, MATCH_PARENT).apply {
            leftToLeft = Constraints.PARENT_ID
            rightToRight = area.id
        })
        root.addView(details, Constraints(1031, MATCH_PARENT).apply { rightToRight = Constraints.PARENT_ID })
        details.setBackgroundColor(0xff101010.toInt())
        details.addView(tabs, Constraints(MATCH_PARENT, 105).apply { topToTop = Constraints.PARENT_ID })
        root.addView(overlay, Constraints(MATCH_PARENT, MATCH_PARENT))
        area.addView(video, MATCH_PARENT, MATCH_PARENT)
        video.addView(picture, MATCH_PARENT, MATCH_PARENT)
        video.addView(transport, MATCH_PARENT, MATCH_PARENT)
        panel.addView(shadow, MATCH_PARENT, 179)
        panel.addView(toolbar, MATCH_PARENT, 154)
        page.setContentView(root)
        content.setPadding(0, safe.top, 0, 0)
        layout()
        host = adapter(BUILD_924)
    }

    // These IDs are resources of the host application, not of the module APK.
    private fun adapter(build: Long) = HostViews(page, build, HashMap(ids))

    @After fun cleanup() {
        if (::host.isInitialized) host.restore()
        activity.pause().stop().destroy()
    }

    private fun layout() {
        fun exactly(size: Int) = View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY)
        decor.measure(exactly(width), exactly(height))
        decor.layout(0, 0, width, height)
    }

    private fun update(options: Options = right, insets: SafeArea = safe) {
        host.update(options, insets)
        layout()
        host.update(options, insets)
    }

    private fun bounds(view: View): Rect {
        val xy = IntArray(2)
        view.getLocationInWindow(xy)
        return Rect(xy[0], xy[1], xy[0] + view.width, xy[1] + view.height)
    }

    private fun checkPanes(swapped: Boolean, edge: Boolean) {
        val left = content.paddingLeft
        val right = width - content.paddingRight
        val bottom = height - content.paddingBottom
        val top = content.paddingTop
        val x = if (swapped) left + details.width else left
        val end = if (swapped) right else right - details.width
        val detailX = if (swapped) left else end
        assertEquals(edge, host.videoEdgeActive)
        assertEquals(Rect(x, if (edge) 0 else top, end, bottom), bounds(picture))
        assertEquals(bounds(picture), bounds(transport))
        assertEquals(Rect(x, top, end, bottom), bounds(panel))
        val buttonEnd = if (swapped && content.paddingRight == 0) end - safe.right else end
        assertEquals(Rect(x, top, buttonEnd, top + 154), bounds(toolbar))
        assertEquals(Rect(x, top, end, top + 179), bounds(shadow))
        assertEquals(Rect(detailX, if (edge) 0 else top, detailX + details.width, bottom), bounds(details))
        assertEquals(Rect(detailX, top, detailX + details.width, top + 105), bounds(tabs))
        assertEquals(Rect(left, top, right, bottom), bounds(overlay))
        assertSame(video, picture.parent)
        assertEquals(0, area.layoutParams.width)
    }

    @Test fun foldablePreservesPaneWidthsAndAllFourSettingCombinations() {
        assertEquals(Rect(0, 140, 1333, 1672), bounds(picture))
        assertEquals(Rect(1333, 140, 2364, 1672), bounds(details))
        for (options in listOf(Options(), right, right.copy(immersive = false), Options(immersive = false), right)) {
            update(options)
            checkPanes(options.videoOnRight, options.immersive)
            assertEquals(140, content.paddingTop)
            repeat(12) { host.update(options, safe) }
            assertFalse(root.isLayoutRequested)
        }
        host.restore()
        layout()
        checkPanes(swapped = false, edge = false)
        assertTrue(content.clipToPadding)
    }

    @Test fun tabletUsesActualBoundsAfterResizeAndDoesNotDoubleApplyInsets() {
        width = 2560
        height = 1600
        val tablet = SafeArea(top = 60, left = 80, right = 36, bottom = 96, side = 80)
        content.setPadding(80, 60, 36, 96)
        details.layoutParams = details.layoutParams.apply { width = 750 }
        layout()
        update(right, tablet)
        checkPanes(swapped = true, edge = true)
        width = 2048
        layout()
        update(right, tablet)
        checkPanes(swapped = true, edge = true)
        update(Options(), tablet)
        checkPanes(swapped = false, edge = true)
    }

    @Test fun onlyRemainingSideInsetsMoveTheButtonsAndHostMarginsSurviveRestore() {
        content.setPadding(50, safe.top, 30, 0)
        layout()
        val cutouts = safe.copy(left = 90)
        update(Options(), cutouts)
        assertEquals(90, bounds(toolbar).left)
        assertEquals(50, bounds(picture).left)
        update(right, cutouts)
        assertEquals(width - 140, bounds(toolbar).right)
        assertEquals(width - 30, bounds(picture).right)
        assertEquals(bounds(picture).left, bounds(toolbar).left)
        val frame = toolbar.layoutParams as MarginLayoutParams
        frame.leftMargin = 17
        host.restore()
        assertEquals(17, frame.leftMargin)
        assertEquals(0, frame.rightMargin)
    }

    @Test fun marginInsteadOfPaddingAndCancellationBeforeLayoutAreReversible() {
        content.setPadding(0, 0, 0, 0)
        val margin = root.layoutParams as FrameLayout.LayoutParams
        margin.topMargin = safe.top
        root.layoutParams = margin
        layout()
        host.update(right, safe)
        assertFalse(host.videoEdgeActive)
        assertEquals(0, margin.topMargin)
        host.restore()
        layout()
        assertEquals(safe.top, margin.topMargin)
        assertEquals(safe.top, bounds(details).top)
        update()
        assertTrue(host.videoEdgeActive)
        assertEquals(0, bounds(picture).top)
        assertEquals(safe.top, bounds(toolbar).top)
        assertEquals(0, bounds(details).top)
        assertEquals(safe.top, bounds(tabs).top)
        host.restore()
        layout()
        assertEquals(safe.top, bounds(picture).top)
        assertEquals(safe.top, bounds(details).top)
    }

    @Test fun unrelatedTopSpaceIsNotRemovedAndAnInsetRewriteIsNotFought() {
        content.setPadding(0, 200, 0, 0)
        layout()
        update()
        checkPanes(swapped = true, edge = false)
        content.setPadding(0, safe.top, 0, 0)
        layout()
        update()
        checkPanes(swapped = true, edge = true)
        val viewParams = details.layoutParams as MarginLayoutParams
        viewParams.topMargin = 37
        details.layoutParams = viewParams
        layout()
        update()
        assertFalse(host.videoEdgeActive)
        assertEquals(37, viewParams.topMargin)
        assertEquals(0, (root.layoutParams as MarginLayoutParams).topMargin)
        assertTrue(content.clipToPadding)
        repeat(10) { host.update(right, safe) }
        assertFalse(root.isLayoutRequested)
    }

    @Test fun transformedTouchesGoToDetailsVideoAndToolbarWithoutMirrorOrOverlay() {
        var hit: View? = null
        for (view in listOf(details, transport, toolbar)) {
            view.setOnTouchListener { target, _ -> hit = target; true }
        }
        fun tap(x: Int, y: Int, expected: View) {
            hit = null
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val event = MotionEvent.obtain(0, 1, action, x.toFloat(), y.toFloat(), 0)
                decor.dispatchTouchEvent(event)
                event.recycle()
            }
            assertSame(expected, hit)
        }
        update()
        tap(100, 720, details)
        tap(1100, 720, transport)
        tap(1100, 200, toolbar)
        update(Options())
        tap(100, 200, toolbar)
        tap(100, 720, transport)
        tap(1500, 720, details)
    }

    @Test fun hostToolbarAnimationAndHiddenControlsStayUnderHostControl() {
        window.addFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS)
        update()
        repeat(3) {
            toolbar.visibility = View.INVISIBLE
            toolbar.translationY = -27f
            shadow.alpha = 0f
            update()
            assertTrue(host.immersiveActive)
            assertEquals(-27f, toolbar.translationY, 0f)
            assertEquals(View.INVISIBLE, toolbar.visibility)
            assertEquals(0f, shadow.alpha, 0f)
            toolbar.visibility = View.VISIBLE
            toolbar.translationY = 0f
            shadow.alpha = 1f
            update()
            checkPanes(swapped = true, edge = true)
        }
        assertTrue(window.attributes.flags and WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS != 0)
    }

    @Test fun fullscreenTakesTheWholeWindowEvenBeforeModesOrStatusVisibilityCatchUp() {
        update()
        checkPanes(swapped = true, edge = true)
        area.layoutParams = area.layoutParams.apply { width = MATCH_PARENT }
        content.setPadding(0, 0, 0, 0)
        update()
        assertFalse(host.immersiveActive)
        assertEquals(Rect(0, 0, width, height), bounds(picture))
        assertEquals(0f, panel.translationX, 0f)
        assertEquals(0f, details.translationX, 0f)
        assertTrue(content.clipToPadding)
        details.visibility = View.GONE
        update()
        area.layoutParams = area.layoutParams.apply { width = 0 }
        details.visibility = View.VISIBLE
        content.setPadding(0, safe.top, 0, 0)
        layout()
        update()
        checkPanes(swapped = true, edge = true)
    }

    @Test fun actualFullscreenModePrecedesLayoutAndVisibleSystemBars() {
        update()
        transport.currentControlContainerConfig = Screen(Mode.LANDSCAPE_FULLSCREEN, null)
        update()
        checkPanes(swapped = false, edge = false)
        transport.currentControlContainerConfig = Screen(Mode.THUMB, null)
        update()
        checkPanes(swapped = true, edge = true)
    }

    @Test fun keyboardKeepsTheChosenSideButSuspendsImmersion() {
        update()
        update(right, safe.copy(ime = true))
        checkPanes(swapped = true, edge = false)
        update()
        checkPanes(swapped = true, edge = true)
        update(right, safe.copy(statusVisible = false, top = 0))
        checkPanes(swapped = true, edge = false)
    }

    @Test fun foldingAndReusingTheCachedLargeRootDoesNotRetainOffsets() {
        update()
        val replacement = FrameLayout(page)
        page.setContentView(replacement)
        width = 1168
        height = 1712
        layout()
        update()
        assertEquals(0f, details.translationX, 0f)
        assertEquals(0, details.paddingTop)
        assertEquals(0, (panel.layoutParams as MarginLayoutParams).topMargin)
        assertTrue(content.clipToPadding)
        assertFalse(host.immersiveActive)
        width = 2364
        height = 1672
        page.setContentView(root)
        layout()
        update()
        checkPanes(swapped = true, edge = true)
    }

    @Test fun commentBackgroundReachesBothEdgesWithoutMovingTheTabsOrLosingHostPadding() {
        details.setPaddingRelative(8, 12, 16, 20)
        layout()
        val y = bounds(tabs).top
        for (options in listOf(right, Options(), right)) {
            update(options)
            assertEquals(0, bounds(details).top)
            assertEquals(y, bounds(tabs).top)
            assertEquals(152, details.paddingTop)
            assertEquals(8, details.paddingStart)
            assertEquals(16, details.paddingEnd)
            assertEquals(20, details.paddingBottom)
        }
        host.restore()
        layout()
        assertEquals(12, details.paddingTop)
        assertEquals(y, bounds(tabs).top)
        assertTrue(details.isPaddingRelative)
        details.setBackgroundColor(Color.WHITE)
        update()
        assertEquals(0, bounds(details).top)
        assertEquals(y, bounds(tabs).top)
        details.setPaddingRelative(10, 41, 22, 23)
        host.restore()
        assertEquals(41, details.paddingTop)
    }

    @Test fun flushSplitSurvivesLateSystemPaddingAndStatusBackgroundReplays() {
        val frame = decor as ViewGroup
        val strip = View(page).apply { id = android.R.id.statusBarBackground; setBackgroundColor(Color.BLACK) }
        frame.addView(strip, MATCH_PARENT, safe.top)
        content.setPadding(0, 0, 0, 0)
        layout()
        update()
        assertTrue(host.videoEdgeActive)
        assertEquals(0, bounds(details).top)
        assertEquals(140, bounds(tabs).top)
        assertEquals(140, bounds(toolbar).top)
        assertEquals(0f, strip.alpha, 0f)
        strip.alpha = 1f
        update()
        assertEquals(0f, strip.alpha, 0f)
        content.setPadding(0, safe.top, 0, 0)
        layout()
        update()
        update()
        checkPanes(swapped = true, edge = true)
        assertEquals(0f, strip.alpha, 0f)
        host.restore()
        assertEquals(1f, strip.alpha, 0f)
        layout()
        checkPanes(swapped = false, edge = false)
        strip.isClickable = true
        update()
        assertEquals(1f, strip.alpha, 0f)
        frame.removeView(strip)
    }

    @Test fun neitherPaneGetsAStatusGradientEvenOnALightTheme() {
        val gradient = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0x99000000.toInt(), 0x3c000000, 0)).apply { alpha = 180 }
        shadow.background = gradient
        layout()
        for (options in listOf(Options(), right)) {
            for (color in listOf(Color.WHITE, Color.BLACK)) {
                details.setBackgroundColor(color)
                update(options)
                assertTrue(host.videoEdgeActive)
                assertTrue(ReflectionHelpers.callInstanceMethod<Boolean>(decor.overlay, "isEmpty"))
                assertEquals(0, gradient.alpha)
                assertEquals(0, bounds(details).top)
                assertEquals(safe.top, bounds(toolbar).top)
            }
        }
        host.restore()
        assertEquals(180, gradient.alpha)
    }

    @Test fun sameActivityRotatesFromSplitToAlreadyFlushPortraitAndBack() {
        val phone = TheseusAncestorLayout(page)
        val viewport = FrameLayout(page).apply { id = key("video_area") }
        val container = FrameLayout(page).apply { id = key("video_container") }
        val surface = SurfaceInternalView(page)
        val controls = ControlContainer(page).apply { id = key("control_container") }
        val header = FrameLayout(page).apply { id = key("appbar") }
        val collapsing = FrameLayout(page).apply { id = key("collapsing_toolbar") }
        val row = TouchAwareToolbar(page).apply { id = key("nav_top_bar"); visibility = View.INVISIBLE }
        val gradient = View(page).apply { id = key("shadow") }
        val comments = RoundFrameLayout(page).apply { id = key("round_container") }
        val popup = FrameLayout(page).apply { id = key("fl_root_container") }
        container.addView(surface, MATCH_PARENT, 941)
        container.addView(controls, MATCH_PARENT, 941)
        viewport.addView(container)
        collapsing.addView(gradient, MATCH_PARENT, 179)
        collapsing.addView(row, MATCH_PARENT, 154)
        header.addView(collapsing)
        phone.addView(viewport)
        phone.addView(header, MATCH_PARENT, 941)
        phone.addView(comments, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT).apply { topMargin = 941 })
        phone.addView(popup)
        host = adapter(BUILD_924)
        val portrait = SafeArea(top = 140)
        repeat(3) { pass ->
            update()
            assertTrue(host.videoEdgeActive)
            page.setContentView(phone)
            content.setPadding(0, 0, 0, 0)
            width = 1672
            height = 2364
            layout()
            update(right, portrait)
            assertTrue("portrait pass $pass", host.videoEdgeActive)
            assertEquals(Rect(0, 0, 1672, 941), bounds(surface))
            assertEquals(bounds(surface), bounds(controls))
            assertEquals(140, bounds(row).top)
            assertEquals(140, bounds(gradient).top)
            assertEquals(941, bounds(comments).top)
            row.visibility = View.VISIBLE
            row.translationY = 0f
            update(right, portrait)
            assertEquals(140, bounds(row).top)
            assertEquals(0, content.paddingTop)
            assertFalse(phone.isLayoutRequested)
            if (pass == 1) {
                content.setPadding(0, portrait.top, 0, 0)
                layout()
                update(right, portrait)
                assertTrue(host.videoEdgeActive)
                assertEquals(0, bounds(surface).top)
                assertEquals(140, bounds(row).top)
            }
            row.visibility = View.INVISIBLE
            page.setContentView(root)
            content.setPadding(0, safe.top, 0, 0)
            width = 2364
            height = 1672
            layout()
            update()
            assertEquals(0f, row.translationY, 0f)
            assertEquals(0f, gradient.translationY, 0f)
            checkPanes(swapped = true, edge = true)
        }
    }

    @Test fun unknownOrOlderLayoutIsUntouchedAndHostChangesWinOnRestore() {
        adapter(9_200_300L).update(right, safe)
        checkPanes(swapped = false, edge = false)
        assertNull(SplitPlayer.bind(window) { 0 })
        val extra = View(page)
        root.addView(extra)
        update()
        checkPanes(swapped = false, edge = false)
        root.removeView(extra)
        layout()
        update()
        checkPanes(swapped = true, edge = true)
        val custom = Constraints(details.layoutParams).apply { topMargin = 27 }
        details.layoutParams = custom
        area.translationX = 51f
        window.isStatusBarContrastEnforced = true
        host.restore()
        assertSame(custom, details.layoutParams)
        assertEquals(27, custom.topMargin)
        assertEquals(51f, area.translationX, 0f)
        assertEquals(0f, panel.translationX, 0f)
        assertEquals(0f, details.translationX, 0f)
        assertTrue(window.isStatusBarContrastEnforced)
    }
}
