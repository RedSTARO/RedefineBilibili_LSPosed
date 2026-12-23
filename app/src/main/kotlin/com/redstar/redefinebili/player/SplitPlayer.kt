package com.redstar.redefinebili.player

import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.MarginLayoutParams
import android.view.Window
import android.widget.FrameLayout
import com.redstar.redefinebili.Options
import com.redstar.redefinebili.SafeArea

/** 9.24 theseus_united_large_video_details. Both panes are children of a single ConstraintLayout. */
internal class SplitPlayer private constructor(
    window: Window,
    private val content: FrameLayout,
    private val root: ViewGroup,
    private val area: FrameLayout,
    private val video: FrameLayout,
    private val panel: FrameLayout,
    private val toolbar: View,
    private val details: ViewGroup,
    private val overlay: FrameLayout,
) {
    private val decor = window.decorView
    private val status = PlayerStatusBar(window)
    private val xy = IntArray(2)
    private val toolbarFrame = toolbar.layoutParams as? FrameLayout.LayoutParams
    private var toolbarLeft = 0
    private var toolbarRight = 0
    private var videoX = 0f
    private var detailsX = 0f
    private var top: TopSpace? = null
    private var rejected = false
    val isApplied: Boolean get() = status.isApplied
    val attached: Boolean get() = root.parent === content && root.rootView === decor &&
        root.childCount == 4 && root.getChildAt(0) === area && root.getChildAt(1) === panel &&
        root.getChildAt(2) === details && root.getChildAt(3) === overlay &&
        video.parent === area && toolbar.parent === panel

    fun update(options: Options, safe: SafeArea) {
        // The same video_area becomes MATCH_PARENT in fullscreen, sometimes before the
        // controls change mode or the details pane becomes GONE.
        if (!attached || area.layoutParams.width != 0 || !area.isShown || !details.isShown ||
            root.alpha == 0f || area.alpha == 0f || details.alpha == 0f ||
            !root.matrix.isIdentity || root.scrollX != 0 || root.scrollY != 0 ||
            area.width <= 0 || details.width <= 0 || area.left != 0 || area.right != details.left ||
            details.right != root.width || panel.left != area.left || panel.right != area.right ||
            !area.canMove(videoX) || !panel.canMove(videoX) || !details.canMove(detailsX)
        ) {
            restore(fullscreen = area.layoutParams?.width == MATCH_PARENT)
            return
        }

        // Use untransformed bounds every time. Android dispatches touches through the same
        // transform as the picture, toolbar and tabs. No reparenting or mirroring of video.
        videoX = if (options.videoOnRight) details.width.toFloat() else 0f
        detailsX = if (options.videoOnRight) -area.width.toFloat() else 0f
        if (area.translationX != videoX) area.translationX = videoX
        if (panel.translationX != videoX) panel.translationX = videoX
        if (details.translationX != detailsX) details.translationX = detailsX
        root.getLocationInWindow(xy)
        val left = xy[0] + videoX.toInt()
        val right = left + area.width
        // Some foldables lay out the entire width, others have already inset the root.
        // Leave the picture and shadow full-bleed; only inset the toolbar's buttons.
        val leftGap = (safe.left - left - toolbar.paddingLeft).coerceAtLeast(0)
        val rightGap = (safe.right - (decor.width - right) - toolbar.paddingRight).coerceAtLeast(0)
        if (leftGap + rightGap < area.width) setToolbarMargins(leftGap, rightGap)

        if (!options.immersive || safe.ime || !safe.statusVisible || safe.top <= 0) {
            restoreTop(false)
            rejected = false
            return
        }
        if (!rejected) updateTop(safe.top, left, right)
    }

    private fun updateTop(safeTop: Int, left: Int, right: Int) {
        val current = top
        if (current != null && (current.inset != safeTop || current.paddingChanged())) {
            // The host may dispatch the new orientation's padding after attaching the root.
            restoreTop(false)
            return
        }
        if (current != null && root.isLayoutRequested && panel.top == 0) return
        val inset = current?.inset ?: 0
        if (xy[1] != root.top || (current != null && root.top != 0) || root.height <= safeTop || content.childCount != 1 ||
            area.top != 0 || area.bottom != root.height || video.top != 0 || video.left != 0 ||
            video.width != area.width || video.height != area.height || !video.matrix.isIdentity ||
            !panel.fillsBelow(inset) || !details.fillsBelow(0) || !overlay.fillsBelow(inset) ||
            overlay.left != 0 || overlay.width != root.width || !overlay.matrix.isIdentity ||
            (current != null && !current.owned())
        ) {
            // If a measured layout did not honour our margins, don't start a layout loop.
            if (current != null) rejectTop()
            return
        }
        if (current == null) {
            val lp = root.layoutParams as? FrameLayout.LayoutParams ?: return
            if (lp.height != MATCH_PARENT || lp.width != MATCH_PARENT || root.top != content.paddingTop + lp.topMargin) return
            val padded = content.paddingTop == safeTop && lp.topMargin == 0
            val margined = content.paddingTop == 0 && lp.topMargin == safeTop
            val flush = content.paddingTop == 0 && lp.topMargin == 0
            if (!padded && !margined && !flush) return
            val space = TopSpace(safeTop, lp)
            if (!space.available()) return
            top = space
            space.apply()
            return // Only draw the shade once the player actually reaches the edge.
        }
        val fade = minOf(inset / 3, toolbar.height / 4)
        // Android uses one icon color for both panes. Dark comments need no scrim; on a
        // light theme extend the same contrast protection over the adjacent status icons.
        val coverBoth = lightDetails()
        val shadeLeft = if (coverBoth) xy[0] else left
        val shadeRight = if (coverBoth) xy[0] + root.width else right
        if (!status.show(shadeLeft, shadeRight, inset + fade, edgeInset = inset)) rejectTop()
    }

    private fun lightDetails(): Boolean {
        val solid = details.background as? ColorDrawable
        if (solid != null && solid.alpha == 255 && solid.colorFilter == null) return Color.luminance(solid.color) > 0.18f
        return details.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_YES
    }

    private fun setToolbarMargins(left: Int, right: Int) {
        val frame = toolbarFrame ?: return
        if (toolbar.layoutParams !== frame || frame.width != MATCH_PARENT || frame.isMarginRelative) return
        // Each side may be taken back independently by a host layout change.
        var changed = false
        if (frame.leftMargin == toolbarLeft && left != toolbarLeft) {
            frame.leftMargin = left
            toolbarLeft = left
            changed = true
        }
        if (frame.rightMargin == toolbarRight && right != toolbarRight) {
            frame.rightMargin = right
            toolbarRight = right
            changed = true
        }
        if (changed) toolbar.layoutParams = frame
    }

    private fun View.canMove(offset: Float) = (translationX == offset || translationX == 0f) &&
        translationY == 0f && scaleX == 1f && scaleY == 1f && rotation == 0f && rotationX == 0f && rotationY == 0f

    private fun View.fillsBelow(inset: Int) = top == inset && bottom == root.height

    /**
     * Keep the host's system-bar padding intact, including on fullscreen exit and root reuse.
     * Keep the toolbar and popup layer below the status bar. Move the comments inset inside
     * its ConstraintLayout, so the actual themed background, not a copied color, fills the
     * status area. The tab strip, comments, and their touch targets keep their old positions.
     */
    private inner class TopSpace(val inset: Int, private val page: FrameLayout.LayoutParams) {
        private val layers = arrayOf(panel, overlay)
        private val margins = layers.map { it.layoutParams as? MarginLayoutParams }
        private val detailParams = details.layoutParams as? MarginLayoutParams
        private val detailTop = details.paddingTop
        private val originalMargin = page.topMargin
        private val originalPadding = content.paddingTop
        private val clipped = content.clipToPadding && originalPadding != 0

        fun available() = detailParams != null && detailParams.height == MATCH_PARENT && detailParams.topMargin == 0 &&
            margins.all { it != null && it.height == MATCH_PARENT && it.topMargin == 0 }

        private fun setDetailTop(value: Int) = with(details) {
            if (isPaddingRelative) setPaddingRelative(paddingStart, value, paddingEnd, paddingBottom)
            else setPadding(paddingLeft, value, paddingRight, paddingBottom)
        }

        fun apply() {
            if (clipped) content.clipToPadding = false
            if (page.topMargin != -originalPadding) {
                page.topMargin = -originalPadding
                root.layoutParams = page
            }
            setDetailTop(detailTop + inset)
            layers.forEachIndexed { i, view ->
                val lp = checkNotNull(margins[i])
                lp.topMargin = inset
                view.layoutParams = lp
            }
        }

        fun paddingChanged() = content.paddingTop != originalPadding

        fun owned() = (originalPadding == 0 || !content.clipToPadding) &&
            root.layoutParams === page && page.topMargin == -originalPadding &&
            details.layoutParams === detailParams && detailParams?.topMargin == 0 && details.paddingTop == detailTop + inset &&
            layers.indices.all { layers[it].layoutParams === margins[it] && margins[it]?.topMargin == inset }

        fun restore(fullscreen: Boolean) {
            if (clipped && !content.clipToPadding) content.clipToPadding = true
            if (details.paddingTop == detailTop + inset) setDetailTop(detailTop)
            if (root.layoutParams === page && page.topMargin == -originalPadding && page.topMargin != originalMargin &&
                (originalMargin == 0 || (!fullscreen && content.paddingTop == 0))) {
                page.topMargin = originalMargin
                root.layoutParams = page
            }
            layers.forEachIndexed { i, view ->
                val lp = margins[i]
                if (lp != null && view.layoutParams === lp && lp.topMargin == inset) {
                    lp.topMargin = 0
                    view.layoutParams = lp
                }
            }
        }
    }

    private fun rejectTop() {
        rejected = true
        restoreTop(false)
    }

    private fun restoreTop(fullscreen: Boolean) {
        top?.restore(fullscreen)
        top = null
        status.restore(fullscreen)
    }

    fun restore(fullscreen: Boolean = false) {
        restoreTop(fullscreen)
        setToolbarMargins(0, 0)
        if (videoX != 0f && area.translationX == videoX) area.translationX = 0f
        if (videoX != 0f && panel.translationX == videoX) panel.translationX = 0f
        if (detailsX != 0f && details.translationX == detailsX) details.translationX = 0f
        videoX = 0f
        detailsX = 0f
        rejected = false
    }

    companion object {
        fun bind(window: Window, id: (String) -> Int): SplitPlayer? {
            val content = window.findViewById<View>(android.R.id.content) as? FrameLayout ?: return null
            val root = content.getChildAt(0) as? ViewGroup ?: return null
            if (root.id != id("lin_wrapper") || root.id <= 0 || root.childCount != 4 ||
                root.javaClass.name != "androidx.constraintlayout.widget.ConstraintLayout") return null
            val area = root.getChildAt(0) as? FrameLayout ?: return null
            val panel = root.getChildAt(1) as? FrameLayout ?: return null
            val details = root.getChildAt(2) as? ViewGroup ?: return null
            val overlay = root.getChildAt(3) as? FrameLayout ?: return null
            if (area.id != id("video_area") || panel.id != id("coordinator_layout") ||
                details.id != id("content_container") || overlay.id != id("fl_root_container") ||
                details.javaClass.name != "com.bilibili.ship.theseus.united.widget.TouchAwareConstraintLayout") return null
            val video = area.findViewById<View>(id("video_container")) as? FrameLayout ?: return null
            val toolbar = panel.findViewById<View>(id("nav_top_bar")) ?: return null
            if (video.parent !== area || toolbar.parent !== panel ||
                toolbar.javaClass.name != "com.bilibili.magicasakura.widgets.TintToolbar") return null
            return SplitPlayer(window, content, root, area, video, panel, toolbar, details, overlay)
        }
    }
}
