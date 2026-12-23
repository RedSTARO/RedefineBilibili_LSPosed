package com.redstar.redefinebili.player

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.FrameLayout
import com.bilibili.playerbizcommonv2.widget.base.PlayerInsetControllerWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tv.danmaku.bili.ui.videospace.NormalPlayerInsetControllerWidget
import tv.danmaku.biliplayerimpl.controlcontainer.Config as Screen
import tv.danmaku.biliplayerimpl.controlcontainer.ControlContainer
import tv.danmaku.biliplayerimpl.controlcontainer.Mode.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FullscreenPlayerTest {
    private val context = RuntimeEnvironment.getApplication()
    private val decor = FrameLayout(context)
    private val container = ControlContainer(context).apply { id = View.generateViewId(); decor.addView(this) }
    private val back = View.generateViewId()
    private val player = FullscreenPlayer(decor, container.id, back)
    private fun bitmap() = BitmapDrawable(context.resources, Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888))

    @Test fun onlyActiveTopIsClearedEvenWithHiddenButtonsOrBothControllersCached() {
        val top = bitmap()
        // LEGACY graphics does not give new Paint instances the device's default alpha.
        val bottom = bitmap().apply { alpha = 211 }
        val modern = PlayerInsetControllerWidget(context, top, bottom)
        val oldTop = bitmap().apply { alpha = 124 }
        val legacy = NormalPlayerInsetControllerWidget(context, oldTop, bottom)
        for (widget in listOf(modern, legacy)) {
            widget.addView(View(context).apply { id = back; visibility = View.INVISIBLE })
            container.addView(widget)
        }
        assertFalse(player.update(true))
        repeat(30) {
            container.currentControlContainerConfig = Screen(THUMB, modern)
            assertFalse(player.update(true))
            assertSame(top, modern.d)
            assertEquals(124, oldTop.alpha)
            container.currentControlContainerConfig = Screen(VERTICAL_FULLSCREEN, modern)
            repeat(2) { assertTrue(player.update(true)); assertNull(modern.d) }
            assertEquals(124, oldTop.alpha)
            assertTrue(player.update(false))
            assertSame(top, modern.d)
            assertTrue(player.update(true))
            container.currentControlContainerConfig = Screen(LANDSCAPE_FULLSCREEN, legacy)
            assertTrue(player.update(true))
            assertSame(top, modern.d)
            assertEquals(0, oldTop.alpha)
            assertEquals(211, bottom.alpha)
            assertSame(bottom, modern.e)
            assertSame(bottom, legacy.f)
        }
        player.restore()
        assertEquals(124, oldTop.alpha)
    }

    @Test fun transitionOrUnrecognizedSkinStillBlocksTheInlineShadeWithoutChangingAnyView() {
        val top = bitmap()
        val widget = PlayerInsetControllerWidget(context, top, bitmap())
        container.currentControlContainerConfig = Screen(VERTICAL_FULLSCREEN, null)
        assertTrue(player.update(true))
        container.currentControlContainerConfig = Screen(VERTICAL_FULLSCREEN, widget)
        assertTrue(player.update(true))
        container.addView(widget)
        assertTrue(player.update(true)) // no fullscreen back control
        assertSame(top, widget.d)
        widget.addView(View(context).apply { id = back })
        val skin = ColorDrawable()
        widget.d = skin
        assertTrue(player.update(true))
        assertSame(skin, widget.d)
        widget.d = top
        assertTrue(player.update(true))
        assertNull(widget.d)
        widget.d = skin
        container.currentControlContainerConfig = Screen(MINI, widget)
        assertFalse(player.update(true))
        assertSame(skin, widget.d)
    }

    @Test fun onlyTheKnownDetailGradientIsHiddenWhenTheToolbarLingersInFullscreen() {
        val orientation = GradientDrawable.Orientation.TOP_BOTTOM
        val original = GradientDrawable(orientation, intArrayOf(0x99000000.toInt(), 0x3c000000, 0)).apply { alpha = 168 }
        val other = GradientDrawable(orientation, intArrayOf(0x66000000, 0))
        val view = View(context).apply { background = original; decor.addView(this) }
        val both = FullscreenPlayer(decor, container.id, back) { view }
        container.currentControlContainerConfig = Screen(THUMB, null)
        assertFalse(both.update(true))
        assertEquals(168, original.alpha)
        container.currentControlContainerConfig = Screen(VERTICAL_FULLSCREEN, null)
        assertTrue(both.update(true))
        assertEquals(0, original.alpha)
        assertTrue(both.update(false))
        assertEquals(168, original.alpha)
        assertTrue(both.update(true))
        original.alpha = 102 // The host took it back.
        both.restore()
        assertEquals(102, original.alpha)
        view.background = other
        assertTrue(both.update(true))
        assertEquals(255, other.alpha)
        view.background = original
        assertTrue(both.update(true))
        view.background = other
        both.restore()
        assertSame(other, view.background)
        assertEquals(255, other.alpha)
    }

    @Test fun detachedContainerRestoresTheOwnedBackgroundAndBindsANewPlayer() {
        val top = bitmap()
        val widget = PlayerInsetControllerWidget(context, top, bitmap())
        widget.addView(View(context).apply { id = back })
        container.addView(widget)
        container.currentControlContainerConfig = Screen(VERTICAL_FULLSCREEN, widget)
        assertTrue(player.update(true))
        decor.removeAllViews()
        assertFalse(player.update(true))
        assertSame(top, widget.d)
        decor.addView(ControlContainer(context).apply {
            id = container.id
            currentControlContainerConfig = Screen(LANDSCAPE_FULLSCREEN, null)
        })
        assertTrue(player.update(true))
    }
}
