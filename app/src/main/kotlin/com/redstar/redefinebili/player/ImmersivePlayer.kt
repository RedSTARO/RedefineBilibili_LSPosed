package com.redstar.redefinebili.player

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
import android.view.Window

/** One ordinary portrait player, owned by its activity. The caller gates fullscreen and PiP. */
internal class ImmersivePlayer(
    window: Window,
    private val player: ViewGroup,
    private val controls: View,
    detail: DetailViews? = null,
) {
    private val decor = window.decorView
    private val detailPage = detail?.let { DetailPage(decor, player, controls, it) }
    private val location = IntArray(2)
    private val status = PlayerStatusBar(window)
    private var previousOffset = 0
    private var originalTranslation = 0f
    internal val isApplied: Boolean get() = status.isApplied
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
        // A cached Theseus root loses isLaidOut on detach. If the same-sized subtree is
        // reused, Android can skip layout() altogether. Only accept its verified row bounds.
        val rowReady = controls.isLaidOut || (detailPage != null && !controls.isLayoutRequested &&
            controls.measuredWidth == controls.width && controls.measuredHeight == controls.height)
        if (!player.isAttachedToWindow || player.rootView !== decor || !player.isShown ||
            !rowReady || controls.rootView !== decor || controls.width <= 0 ||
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
        val edgeInset = if (detailPage != null && top == 0) topInsetPx else 0
        if (!status.show(0, decor.width, layout.shadeBottom, layout.backgroundHeight, color, edgeInset)) return false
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
        // Do not overwrite changes the host has made during a transition to another mode.
        if (previousOffset != 0 && ownsTranslation()) controls.translationY = originalTranslation
        previousOffset = 0
        status.restore(fullscreen)
    }
}
