package com.redstar.redefinebili.player

import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.MarginLayoutParams
import android.widget.FrameLayout
import android.widget.LinearLayout

/** A valid path may already be edge-to-edge. Null from inspect still means unsupported. */
internal sealed interface PageTop {
    data object Flush : PageTop
}

/** One observed top reservation on the path between this detail page and its window. */
internal class StatusGap private constructor(
    private val root: ViewGroup,
    private val decor: View,
    private val owner: ViewGroup,
    private val margin: FrameLayout.LayoutParams?,
    val inset: Int,
) : PageTop {
    private val params = owner.layoutParams
    private val parent = owner.parent
    val isLayoutRequested: Boolean get() = owner.isLayoutRequested

    fun ownsZero() = owner.layoutParams === params && owner.parent === parent &&
        (margin?.topMargin ?: owner.paddingTop) == 0

    fun sameReservation(other: StatusGap) = owner === other.owner && parent === other.parent &&
        params === other.params && margin === other.margin && inset == other.inset

    fun remove() = setTop(0)

    fun restore() {
        // A replacement LayoutParams, reparent or new inset belongs to the host, not this lease.
        if (!ownsZero()) return
        // AppCompat may consume the next inset on a different layer. Check the actual fields,
        // not coordinates: cancellation can run before the requested layout has taken place.
        var child = root
        var onPath = false
        while (child !== decor) {
            if (child === owner) onPath = true
            val group = child.parent as? ViewGroup ?: return
            val lp = child.layoutParams as? MarginLayoutParams ?: return
            if (lp.topMargin != 0 || group.paddingTop != 0) return
            child = group
        }
        if (onPath) setTop(inset)
    }

    private fun setTop(top: Int) {
        if (margin != null) {
            margin.topMargin = top
            owner.layoutParams = margin
        } else if (owner.isPaddingRelative) {
            owner.setPaddingRelative(owner.paddingStart, top, owner.paddingEnd, owner.paddingBottom)
        } else {
            owner.setPadding(owner.paddingLeft, top, owner.paddingRight, owner.paddingBottom)
        }
    }

    companion object {
        private const val FIT_FRAME = "androidx.appcompat.widget.FitWindowsFrameLayout"

        /**
         * The two observed layouts consume the inset either immediately around the page, or
         * in the framework's fitting LinearLayout. Never guess from screen coordinates alone.
         * Check the entire path again after layout: fitsSystemWindows can write the gap back
         * at a different level, in which case we must not try to remove a second reservation.
         */
        fun inspect(root: ViewGroup, decor: View, inset: Int, current: StatusGap?): PageTop? {
            val content = root.parent as? FrameLayout ?: return null
            if (content.id != android.R.id.content || inset <= 0 ||
                (current != null && (!current.ownsZero() || current.inset != inset))
            ) return null
            var gap: StatusGap? = null
            var child = root
            while (child !== decor) {
                val parent = child.parent as? ViewGroup ?: return null
                val lp = child.layoutParams as? MarginLayoutParams ?: return null
                if (lp.width != MATCH_PARENT || lp.height != MATCH_PARENT || !child.matrix.isIdentity ||
                    !child.isShown || child.left != 0 || child.width != parent.width ||
                    child.bottom != parent.height || child.top != lp.topMargin + parent.paddingTop ||
                    parent.scrollX != 0 || parent.scrollY != 0
                ) return null
                for (i in 0 until parent.childCount) {
                    val sibling = parent.getChildAt(i)
                    if (sibling !== child && sibling.visibility == View.VISIBLE &&
                        !(parent === decor && sibling.id == android.R.id.statusBarBackground)) return null
                }
                if (lp.topMargin != 0) {
                    if (current != null || gap != null || child !== root || lp !is FrameLayout.LayoutParams ||
                        lp.topMargin != inset) return null
                    gap = StatusGap(root, decor, root, lp, inset)
                }
                if (parent.paddingTop != 0) {
                    val framework = parent is LinearLayout && parent.parent === decor &&
                        parent.orientation == LinearLayout.VERTICAL && parent.fitsSystemWindows
                    if (current != null || gap != null || parent.paddingTop != inset ||
                        (parent !== content && parent.javaClass.name != FIT_FRAME && !framework)) return null
                    gap = StatusGap(root, decor, parent, null, inset)
                }
                child = parent
            }
            return current ?: gap ?: PageTop.Flush
        }
    }
}
