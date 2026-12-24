package com.redstar.redefinebili.player

import android.app.Activity
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.Window
import android.widget.FrameLayout
import android.widget.FrameLayout.LayoutParams as Frame
import com.bilibili.cron.SurfaceInternalView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w608dp-h860dp-port-440dpi")
class PortraitPlayerTest {
    private val activity = Robolectric.buildActivity(Activity::class.java)
    private val page = activity.get()
    private val decor get() = page.window.decorView
    private val content get() = page.findViewById<FrameLayout>(android.R.id.content)!!
    private val inset = 140
    private val root = FrameLayout(page)
    private val area = FrameLayout(page)
    private val video = FrameLayout(page)
    private val viewport = FrameLayout(page).apply { isFocusable = true }
    private val render = FrameLayout(page).apply { isFocusable = true }
    private val picture = SurfaceInternalView(page)
    private val controls = FrameLayout(page).apply { id = View.generateViewId() }
    private val header = FrameLayout(page)
    private val collapsing = FrameLayout(page)
    private val row = View(page).apply { isClickable = true; visibility = View.INVISIBLE }
    private val shadow = View(page)
    private val comments = FrameLayout(page)
    private val popup = FrameLayout(page)
    private lateinit var player: ImmersivePlayer

    @Before fun setUp() {
        page.requestWindowFeature(Window.FEATURE_NO_TITLE)
        activity.setup()
        render.addView(picture, Frame(MATCH_PARENT, MATCH_PARENT, Gravity.CENTER))
        viewport.addView(render, MATCH_PARENT, 941)
        viewport.addView(controls, MATCH_PARENT, 941)
        video.addView(viewport)
        area.addView(video)
        collapsing.addView(shadow, MATCH_PARENT, 179)
        collapsing.addView(row, MATCH_PARENT, 154)
        header.addView(collapsing)
        root.addView(area)
        root.addView(header, MATCH_PARENT, 941)
        root.addView(comments, Frame(MATCH_PARENT, MATCH_PARENT).apply { topMargin = 941 })
        root.addView(popup)
        page.setContentView(root)
        content.setPadding(0, inset, 0, 0)
        player = ImmersivePlayer(page.window, area, row, DetailViews(video, comments, popup, controls.id, shadow))
        layout()
    }

    @After fun cleanUp() {
        if (::player.isInitialized) player.restore()
        activity.pause().stop().destroy()
    }

    private fun layout() {
        fun exact(n: Int) = View.MeasureSpec.makeMeasureSpec(n, View.MeasureSpec.EXACTLY)
        decor.measure(exact(1672), exact(2364))
        decor.layout(0, 0, 1672, 2364)
    }

    private fun resize(height: Int, renderHeight: Int = height) {
        header.layoutParams = Frame(MATCH_PARENT, height)
        comments.layoutParams = Frame(MATCH_PARENT, MATCH_PARENT).apply { topMargin = height }
        render.layoutParams = Frame(MATCH_PARENT, renderHeight)
        controls.layoutParams = Frame(MATCH_PARENT, height)
        layout()
    }

    private fun y(view: View): Int = IntArray(2).also(view::getLocationInWindow)[1]

    @Test fun tallerVideoReclaimsStatusHeightWithoutRestoringTheBlackStrip() {
        // At 440dpi the host reserves 432dp (1188px) below a height-limited video.
        resize(1036)
        assertEquals(inset, y(picture))
        assertEquals(1176, y(comments))
        assertFalse(player.update(inset))
        resize(1176)
        repeat(4) {
            assertTrue(player.update(inset))
            assertEquals(0, y(picture))
            assertEquals(0, y(controls))
            assertEquals(1176, y(comments))
            assertEquals(1188, comments.height)
            assertEquals(inset, y(row))
            assertEquals(0, content.paddingTop)
        }
        resize(941)
        assertTrue(player.update(inset))
        assertEquals(0, y(picture))
        assertEquals(941, y(comments))
        player.restore()
        layout()
        assertEquals(inset, y(picture))
    }

    @Test fun centeredSurfaceAndBottomControlExtensionKeepTheirOwnDimensions() {
        picture.layoutParams = Frame(1636, MATCH_PARENT, Gravity.CENTER)
        resize(1176, 1036)
        assertFalse(player.update(inset))
        layout()
        assertTrue(player.update(inset))
        assertEquals(0, y(render))
        assertEquals(0, y(picture))
        assertEquals(18, picture.left)
        assertEquals(1636, picture.width)
        assertEquals(1036, picture.height)
        assertEquals(1176, controls.height)
        assertEquals(1176, y(comments))
        assertEquals(1f, picture.scaleX, 0f)
        assertEquals(1f, picture.scaleY, 0f)
    }

    @Test fun controlLayerMayFollowTheNewHeaderInTheNextLayout() {
        resize(1036)
        assertFalse(player.update(inset))
        header.layoutParams = Frame(MATCH_PARENT, 1176)
        comments.layoutParams = Frame(MATCH_PARENT, MATCH_PARENT).apply { topMargin = 1176 }
        layout()
        assertFalse(player.update(inset))
        assertEquals(0, content.paddingTop)
        resize(1176)
        assertTrue(player.update(inset))
        assertEquals(0, y(picture))
        assertEquals(1176, y(comments))
        assertEquals(inset, y(row))
    }

    @Test fun persistentMismatchedControlsRestoreTheInsetWithoutALayoutLoop() {
        resize(1036)
        assertFalse(player.update(inset))
        header.layoutParams = Frame(MATCH_PARENT, 1176)
        comments.layoutParams = Frame(MATCH_PARENT, MATCH_PARENT).apply { topMargin = 1176 }
        repeat(4) { layout(); assertFalse(player.update(inset)) }
        assertEquals(inset, content.paddingTop)
        assertFalse(root.isLayoutRequested)
    }

    @Test fun transparentStatusAreaDoesNotDrawASecondBackgroundOrGradient() {
        val gradient = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0x99000000.toInt(), 0x3c000000, 0))
        shadow.background = gradient
        layout()
        assertFalse(player.update(inset))
        layout()
        assertTrue(player.update(inset))
        assertTrue(ReflectionHelpers.callInstanceMethod<Boolean>(decor.overlay, "isEmpty"))
        row.visibility = View.VISIBLE
        assertTrue(player.update(inset))
        assertEquals(0, gradient.alpha)
        assertEquals(inset, y(row))
        assertTrue(row.isClickable)
        player.restore()
        assertEquals(255, gradient.alpha)
    }

    @Test fun offCenterPreviewOrControlOverTheStatusAreaIsNotMoved() {
        picture.layoutParams = Frame(400, 200, Gravity.BOTTOM or Gravity.END)
        layout()
        assertFalse(player.update(inset))
        assertEquals(inset, content.paddingTop)
        picture.layoutParams = Frame(1636, MATCH_PARENT, Gravity.CENTER)
        popup.addView(View(page).apply { isClickable = true }, 154, 154)
        layout()
        assertFalse(player.update(inset))
        assertEquals(inset, content.paddingTop)
    }

    @Test fun transientPlayerGestureFeedbackKeepsTheImmersiveLayout() {
        layout()
        assertFalse(player.update(inset)) // Consume the reservation first.
        layout()
        assertTrue(player.update(inset))
        assertEquals(0, y(picture))
        // The host draws the long-press speed chip above the player's own layers.
        // It is feedback for the gesture, not page chrome competing with the icons.
        val chip = FrameLayout(page).apply { isClickable = true; isLongClickable = true }
        video.addView(chip, Frame(241, 95))
        layout()
        assertTrue(player.update(inset))
        assertEquals(0, y(picture))
        assertTrue(player.isVideoEdgeToEdge)
        // Overlays beside the player still refuse and restore the reservation.
        popup.addView(View(page).apply { isClickable = true }, 154, 154)
        layout()
        assertFalse(player.update(inset))
        assertEquals(inset, content.paddingTop)
    }

    @Test fun pausedPageOverlayOnThePlayerKeepsTheImmersiveLayout() {
        layout()
        assertFalse(player.update(inset)) // Consume the reservation first.
        layout()
        assertTrue(player.update(inset))
        assertEquals(0, y(picture))
        // The paused page is drawn over the player itself.
        video.addView(View(page).apply { isClickable = true }, Frame(100, 60))
        layout()
        assertTrue(player.update(inset))
        assertEquals(0, y(picture))
        assertTrue(player.isVideoEdgeToEdge)
        // The same overlay on the page container beside the player still restores.
        popup.addView(View(page).apply { isClickable = true }, Frame(60, 60))
        layout()
        assertFalse(player.update(inset))
        assertEquals(inset, content.paddingTop)
    }

    @Test fun pageChromeBesideThePlayerStillRefusesTheTopBand() {
        layout()
        assertFalse(player.update(inset)) // Consume the reservation first.
        layout()
        assertTrue(player.update(inset))
        assertEquals(0, y(picture))
        // A clickable control in the toolbar column competes with the icons.
        collapsing.addView(View(page).apply { isClickable = true }, Frame(100, 60))
        layout()
        assertFalse(player.update(inset))
        assertEquals(inset, content.paddingTop)
    }
}
