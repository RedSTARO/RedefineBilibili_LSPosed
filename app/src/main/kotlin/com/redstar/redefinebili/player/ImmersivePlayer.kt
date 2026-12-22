@file:Suppress("DEPRECATION")

package com.redstar.redefinebili.player

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsetsController
import android.view.WindowManager

/** One ordinary portrait player, owned by its activity. The caller gates fullscreen and PiP. */
internal class ImmersivePlayer(
    private val window: Window,
    private val player: ViewGroup,
    private val controls: View,
    detail: DetailViews? = null,
) {
    private val decor = window.decorView
    private val detailPage = detail?.let { DetailPage(decor, player, controls, it) }
    private val location = IntArray(2)
    private val background = ColorDrawable()
    // White status icons stay readable even over a white frame. The final stop fades into the video.
    private val shade = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(0xA6000000.toInt(), 0x9F000000.toInt(), 0x99000000.toInt(), 0x90000000.toInt(), 0),
    )
    private var previousOffset = 0
    private var originalTranslation = 0f
    private var originalBars: StatusBar? = null
    internal val isApplied: Boolean get() = originalBars != null
    internal val isVideoEdgeToEdge: Boolean get() = detailPage != null && isApplied

    fun update(topInsetPx: Int, backgroundOnly: Boolean = false): Boolean {
        if (detailPage != null) {
            // Theseus can clear the toolbar translation when revealing the controls. Only
            // subtract an offset that is still present in the measured window coordinates.
            // A different host translation must still fail the geometry/ownership checks.
            if (previousOffset != 0 && controls.translationY == originalTranslation) previousOffset = 0
            when (detailPage.measure(topInsetPx, previousOffset)) {
                DetailStage.WAITING -> return false
                DetailStage.UNSUPPORTED -> { restore(); return false }
                // The toolbar may be INVISIBLE during playback. Reserve its safe position before
                // it reappears; never force its visibility or draw a bar over the actual picture.
                DetailStage.EDGE -> {
                    if (applyLayout(topInsetPx, backgroundOnly = false)) return true
                    detailPage.reject()
                }
            }
        } else if (applyLayout(topInsetPx, backgroundOnly)) return true
        restore()
        return false
    }

    private fun applyLayout(topInsetPx: Int, backgroundOnly: Boolean): Boolean {
        if (!player.isAttachedToWindow || player.rootView !== decor || !player.isShown ||
            !controls.isLaidOut || controls.rootView !== decor || controls.width <= 0 ||
            player.width != decor.width || !player.unscaled() || !controls.unscaled() ||
            (previousOffset != 0 && !ownsTranslation())
        ) return false
        player.getLocationInWindow(location)
        if (location[0] != 0) return false
        val top = location[1]
        val bounds = controlsLimit(top) ?: return false
        controls.getLocationInWindow(location)
        // Non-interactive padded toolbars can already be inset by the host. A button's padding,
        // on the other hand, is part of its hit area and must stay below the system icons too.
        val padding = if (controls is ViewGroup && controls.clipToPadding &&
            !controls.isClickable && !controls.isLongClickable && !controls.isFocusable
        ) controls.paddingTop.coerceAtLeast(0) else 0
        val layout = playerLayout(
            topInsetPx, top, bounds.bottom, location[1] + padding, controls.height - padding,
            previousOffset, bounds.sibling,
        ) ?: return false
        if (backgroundOnly && (!bounds.sibling || layout.backgroundHeight == 0 || layout.controlsOffset != 0)) {
            return false
        }
        // Extend only a known, opaque background. Never move, stretch, clip or sample a video surface.
        val color = if (layout.backgroundHeight == 0) Color.TRANSPARENT else {
            val solid = player.background as? ColorDrawable ?: return false
            if (solid.alpha != 255 || solid.colorFilter != null) return false
            solid.color
        }
        if (window.attributes.flags and WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS != 0) return false
        if (Build.VERSION.SDK_INT >= 30 && window.insetsController == null) return false

        if (background.color != color) background.color = color
        background.setBounds(0, 0, decor.width, layout.backgroundHeight)
        shade.setBounds(0, 0, decor.width, layout.shadeBottom)
        if (originalBars == null) {
            val bars = StatusBar(
                window.statusBarColor,
                Build.VERSION.SDK_INT >= 29 && window.isStatusBarContrastEnforced,
                lightAppearance(),
            )
            originalBars = bars
            // Drawable overlays are not views: they add no touch targets or accessibility nodes.
            decor.overlay.add(background)
            decor.overlay.add(shade)
            if (bars.color != Color.TRANSPARENT) window.statusBarColor = Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= 29 && bars.contrast) window.isStatusBarContrastEnforced = false
            if (bars.light) setLightAppearance(false)
        }
        if (previousOffset != layout.controlsOffset) {
            if (previousOffset == 0) originalTranslation = controls.translationY
            previousOffset = layout.controlsOffset
            controls.translationY = originalTranslation + previousOffset
        }
        return true
    }

    private data class ControlsLimit(val bottom: Int, val sibling: Boolean)

    // In Theseus, the toolbar belongs to an AppBarLayout next to video_area. The host adapter
    // verifies their roles; we require a shared parent and room for touches in each ancestor.
    private fun controlsLimit(playerTop: Int): ControlsLimit? {
        var limit = playerTop + player.height
        var parent = controls.parent as? ViewGroup
        while (parent != null) {
            if (!parent.unscaled()) return null
            parent.getLocationInWindow(location)
            val padding = if (parent.clipToPadding) parent.paddingBottom else 0
            limit = minOf(limit, location[1] + parent.height - padding)
            if (parent === player) return ControlsLimit(limit, sibling = false)
            if (parent === player.parent) return ControlsLimit(limit, sibling = true)
            parent = parent.parent as? ViewGroup
        }
        return null
    }

    private fun View.unscaled() = scaleX == 1f && scaleY == 1f && rotation == 0f &&
        rotationX == 0f && rotationY == 0f

    private fun ownsTranslation() = controls.translationY == originalTranslation + previousOffset

    fun restore(fullscreen: Boolean = false) {
        detailPage?.restore(fullscreen) // A remeasure may still be pending, before we touched window flags.
        val bars = originalBars ?: return
        originalBars = null
        // Do not overwrite changes the host has made during a transition to another mode.
        if (previousOffset != 0 && ownsTranslation()) controls.translationY = originalTranslation
        previousOffset = 0
        decor.overlay.remove(shade)
        decor.overlay.remove(background)
        // The host's fullscreen window owns its transparent bars, including during a swipe.
        if (fullscreen) return
        if (bars.color != Color.TRANSPARENT && window.statusBarColor == Color.TRANSPARENT) {
            window.statusBarColor = bars.color
        }
        if (Build.VERSION.SDK_INT >= 29 && bars.contrast && !window.isStatusBarContrastEnforced) {
            window.isStatusBarContrastEnforced = true
        }
        if (bars.light && !lightAppearance()) setLightAppearance(true)
    }

    private data class StatusBar(val color: Int, val contrast: Boolean, val light: Boolean)

    private fun lightAppearance(): Boolean = if (Build.VERSION.SDK_INT >= 30) {
        val flags = window.insetsController?.systemBarsAppearance ?: 0
        flags and WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS != 0
    } else {
        decor.systemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR != 0
    }

    private fun setLightAppearance(light: Boolean) {
        if (Build.VERSION.SDK_INT >= 30) {
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            window.insetsController?.setSystemBarsAppearance(if (light) mask else 0, mask)
        } else {
            val mask = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            val flags = decor.systemUiVisibility
            decor.systemUiVisibility = if (light) flags or mask else flags and mask.inv()
        }
    }
}
