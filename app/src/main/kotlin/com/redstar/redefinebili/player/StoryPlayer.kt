package com.redstar.redefinebili.player

import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import com.redstar.redefinebili.LOG_TAG
import com.redstar.redefinebili.SafeArea

/**
 * StoryFloatLayerService already narrows the pager and updates the video viewport as the
 * sheet opens. The rendering surface itself can stay full width. Move their common parent
 * so the picture, controls, danmaku and touch targets stay together; never resize the surface.
 */
internal class StoryPlayer private constructor(
    private val decor: View,
    private val root: FrameLayout,
    private val page: FrameLayout,
    private val video: FrameLayout,
    private val pager: ViewGroup,
    private val overlay: FrameLayout,
    private val pane: FrameLayout,
    private val tabsId: Int,
    private val commentsId: Int,
) {
    private var pageX = 0f
    private var paneX = 0f
    private var originalPaneX = 0f
    private var reported = false

    val attached: Boolean get() = root.rootView === decor && page.parent === root && overlay.parent === root &&
        video.parent === page && pager.parent === page && pane.parent === overlay

    fun update(safe: SafeArea) {
        // The right container is present even when closed. Other sheets (collections, web,
        // etc.) reuse it too. Only follow an actual introduction/comments split.
        if (!attached || !page.ready() || !pane.ready() || !pager.ready() || !overlay.ready() ||
            !root.matrix.isIdentity || !overlay.matrix.isIdentity || !pager.matrix.isIdentity ||
            !page.canTranslate() || !pane.canTranslate() || page.left != 0 || overlay.left != 0 ||
            page.width != root.width || overlay.width != root.width || pane.width >= root.width ||
            pane.right != overlay.width - overlay.paddingRight || pane.childCount == 0 || !hasComments()) {
            restore()
            return
        }
        if (page.translationX != pageX && page.translationX != 0f) return restore()
        // The host may already translate the pane to avoid a side navigation bar. Keep that
        // reservation and restore it only if the host hasn't taken back the transform.
        val baseline = when (val x = pane.translationX) {
            paneX -> originalPaneX
            0f, -safe.right.toFloat() -> x
            else -> return restore()
        }
        val revealed = pane.right + baseline - pager.right
        if (revealed <= 0f || revealed > pane.width || pager.left < 0) return restore()

        // Work in untransformed coordinates. During an opening/closing drag the sheet's
        // content is offset inside the right container; shift just the revealed distance.
        originalPaneX = baseline
        pageX = revealed
        paneX = baseline - pager.width
        if (page.translationX != pageX) page.translationX = pageX
        if (pane.translationX != paneX) pane.translationX = paneX
        if (!reported && revealed == pane.width.toFloat()) {
            reported = true
            Log.d(LOG_TAG, "Story split: left=${pane.width} right=${pager.width}")
        }
    }

    private fun hasComments(): Boolean {
        val tabs = pane.findViewById<View>(tabsId) ?: return false
        val dialog = tabs.parent as? ViewGroup ?: return false
        return dialog.isShown && dialog.findViewById<View>(commentsId)?.parent === dialog
    }

    private fun View.ready() = isShown && alpha > 0f && width > 0 && height > 0

    private fun View.canTranslate() = translationY == 0f && scaleX == 1f && scaleY == 1f &&
        rotation == 0f && rotationX == 0f && rotationY == 0f && scrollX == 0

    fun restore() {
        if (pageX != 0f && page.translationX == pageX) page.translationX = 0f
        if (paneX != 0f && pane.translationX == paneX) pane.translationX = originalPaneX
        pageX = 0f
        paneX = 0f
        originalPaneX = 0f
    }

    companion object {
        fun bind(window: Window, id: (String) -> Int): StoryPlayer? {
            fun ViewGroup.child(name: String): View? {
                val key = id(name).takeIf { it > 0 } ?: return null
                return (0 until childCount).firstOrNull { getChildAt(it).id == key }?.let(::getChildAt)
            }
            val key = id("story_activity_root").takeIf { it > 0 } ?: return null
            val root = window.findViewById<View>(key) as? FrameLayout ?: return null
            // Navigation backgrounds and like animations are independent root siblings.
            val page = root.child("story_page_container") as? FrameLayout ?: return null
            val overlay = root.child("fl_root_container") as? FrameLayout ?: return null
            val video = page.child("video_view") as? FrameLayout ?: return null
            val pager = page.child("story_view_pager") as? ViewGroup ?: return null
            val pane = overlay.child("fl_right_side_container") as? FrameLayout ?: return null
            val tabs = id("story_bottom_tab_layout").takeIf { it > 0 } ?: return null
            val comments = id("story_bottom_pager").takeIf { it > 0 } ?: return null
            if (page === overlay || video === pager || root.indexOfChild(page) >= root.indexOfChild(overlay)) return null
            return StoryPlayer(window.decorView, root, page, video, pager, overlay, pane, tabs, comments)
        }
    }
}
