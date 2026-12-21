package com.redstar.redefinebili.navigation

import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewGroup.MarginLayoutParams
import android.view.accessibility.AccessibilityManager
import kotlin.math.roundToInt

/** Route A: resize the host row itself, leaving its item views and event dispatch intact. */
internal class FloatingDock(private val bar: ViewGroup) : DockTouchDelegate, DockTouchTarget {
    private var active: Session? = null
    private var slide: DockSlide? = null
    private var reducedMotion = false
    private val density get() = bar.resources.displayMetrics.density
    private val accessibility get() = bar.context.getSystemService(AccessibilityManager::class.java)
    private val location = IntArray(2)

    fun update(
        items: List<View>,
        selected: View,
        bottomInsetPx: Int,
        sideMarginDp: Int,
        compact: Boolean,
        reduceMotion: Boolean,
        safeLeft: Int = 0,
        safeRight: Int = 0,
    ): Boolean {
        reducedMotion = reduceMotion
        if (!applyLayout(items, selected, bottomInsetPx, sideMarginDp, compact, safeLeft, safeRight)) {
            restore()
            return false
        }
        return true
    }

    fun restore() {
        slide?.release()
        slide = null
        val session = active ?: return
        active = null
        session.restore()
    }

    override fun beforeTouch(event: MotionEvent) {
        slide?.beforeTouch(event.actionMasked, event.rawX, event.rawY)
    }

    override fun afterTouch() {
        slide?.afterTouch()
    }

    override fun offset(): Float = active?.offset() ?: 0f

    override fun place(x: Float) {
        active?.place(x)
    }

    override fun hit(x: Float, y: Float): Boolean {
        if (!bar.isShown || bar.alpha <= 0f) return false
        bar.getLocationOnScreen(location)
        return x >= location[0] && x < location[0] + bar.width && y >= location[1] && y < location[1] + bar.height
    }

    override fun halfAt(x: Float, y: Float): Boolean? {
        val decor = bar.rootView
        if (!decor.isLaidOut) return null
        decor.getLocationOnScreen(location)
        val windowY = y - location[1]
        if (windowY < 0f || windowY >= decor.height) return null
        return halfAt(decor.width, x - location[0])
    }

    private fun canFollow(): Boolean {
        val decor = bar.rootView
        return decor.hasWindowFocus() && accessibility?.isTouchExplorationEnabled != true &&
            bar.isShown && bar.alpha > 0f && active?.placement?.moves == true
    }

    private fun applyLayout(
        items: List<View>, selected: View, inset: Int, margin: Int, compact: Boolean, safeLeft: Int, safeRight: Int,
    ): Boolean {
        val parent = bar.parent as? ViewGroup ?: return false
        val params = bar.layoutParams as? MarginLayoutParams ?: return false
        if (!bar.isShown || !bar.isLaidOut || bar.backgroundTintList != null ||
            bar.scaleX != 1f || bar.scaleY != 1f || bar.rotation != 0f || bar.rotationX != 0f || bar.rotationY != 0f ||
            params.height <= 0 && params.height != WRAP_CONTENT ||
            params.leftMargin < 0 || params.rightMargin < 0 || items.size !in 2..6
        ) return false
        val current = active
        if (current != null) {
            if (!current.ownsLayout(parent, params)) return false
        } else if (params.width != 0 && params.width != MATCH_PARENT) {
            return false
        }
        val session = current ?: Session(parent, params, inset)
        val width = parent.width - parent.paddingLeft - parent.paddingRight
        if (!bar.isLayoutRequested && bar.width != session.laidOutWidth(width, params)) return false
        val plan = planDock(
            width - session.originalSides - bar.paddingLeft - bar.paddingRight,
            items.size, density, session.originalHeight, session.originalBottom, inset, margin, compact,
        ) ?: return false
        if (plan.height + plan.bottom + params.topMargin > parent.height - parent.paddingTop - parent.paddingBottom) {
            return false
        }
        val minimum = (48 * density).roundToInt()
        // During a narrow-window transition the old (wider) margins may still be in effect.
        // Allow the next measure to expand the slots, then require the full minimum again.
        val widening = session.reclaimsSpace(plan)
        var x = -1f
        var lastLeft = 0
        var lastRight = 0
        var direction = 0
        for ((index, item) in items.withIndex()) {
            if (item.width <= 0 || item.width < minimum && !widening || item.height < minimum) return false
            val left = itemLeft(item) ?: return false
            val right = left + item.width
            if (index > 0) {
                val step = when {
                    lastRight <= left -> 1
                    lastLeft >= right -> -1
                    else -> return false
                }
                if (direction != 0 && direction != step) return false
                direction = step
            }
            lastLeft = left
            lastRight = right
            if (item === selected) x = (left + right) / 2f
        }
        if (x < 0f) return false
        val placement = placement(parent, safeLeft, safeRight, items.size)
        active = session
        session.apply(plan, placement, selected, x)
        follow(placement)
        return true
    }

    /** Safe insets are window-relative; the row is placed inside the parent's padded space. */
    private fun placement(parent: ViewGroup, safeLeft: Int, safeRight: Int, count: Int): DockPlacement? {
        val decor = bar.rootView
        parent.getLocationInWindow(location)
        val parentX = location[0]
        decor.getLocationInWindow(location)
        val decorX = location[0]
        val leftInset = (safeLeft - decorX - parentX - parent.paddingLeft).coerceAtLeast(0)
        val rightInset = (safeRight - (decorX + decor.width - parentX - parent.width) - parent.paddingRight)
            .coerceAtLeast(0)
        val inner = parent.width - parent.paddingLeft - parent.paddingRight
        return dockPlacement(inner, decor.height, density, count, bar.resources.configuration.fontScale, leftInset, rightInset)
    }

    private fun follow(placement: DockPlacement?) {
        val session = active ?: return
        if (placement?.moves == true && slide == null) {
            slide = DockSlide(
                density,
                target = { this },
                placement = { session.placement },
                canFollow = { canFollow() },
                reduceMotion = { reducedMotion },
            )
        }
        slide?.sync()
    }

    // Validate the entire touch path. A visible child outside its parent can still miss taps.
    private fun itemLeft(item: View): Int? {
        if (item === bar) return null
        var node = item
        var x = 0
        var y = 0
        while (node !== bar) {
            val container = node.parent as? ViewGroup ?: return null
            if (node.visibility != View.VISIBLE || node.scaleX != 1f || node.scaleY != 1f ||
                node.rotation != 0f || node.rotationX != 0f || node.rotationY != 0f
            ) return null
            x += node.x.roundToInt() - container.scrollX
            y += node.y.roundToInt() - container.scrollY
            if (x < 0 || y < 0 || x + item.width > container.width || y + item.height > container.height) return null
            if (container.clipToPadding && (x < container.paddingLeft || y < container.paddingTop ||
                    x + item.width > container.width - container.paddingRight ||
                    y + item.height > container.height - container.paddingBottom)
            ) return null
            node = container
        }
        return x
    }

    private inner class Session(val parent: ViewGroup, val params: MarginLayoutParams, inset: Int) {
        private val relative = params.isMarginRelative
        private var start: Int
            get() = if (relative) params.marginStart else params.leftMargin
            set(value) { if (relative) params.marginStart = value else params.leftMargin = value }
        private var end: Int
            get() = if (relative) params.marginEnd else params.rightMargin
            set(value) { if (relative) params.marginEnd = value else params.rightMargin = value }
        private val oldStart = start
        private val oldEnd = end
        val originalSides = oldStart + oldEnd
        val originalBottom = params.bottomMargin
        private val oldHeight = params.height
        private val oldWidth = params.width
        private val oldMinimum = bar.minimumHeight
        private val oldPadding = bar.paddingBottom
        private val oldTranslation = bar.translationX
        private val removed = occupiedInset(oldPadding, inset)
        val originalHeight = if (oldHeight == WRAP_CONTENT) (oldMinimum - removed).coerceAtLeast(0)
            else oldHeight - removed
        private val oldElevation = bar.elevation
        private val raised = maxOf(oldElevation, 4f * density)
        private val original = bar.background
        private val color = (original as? ColorDrawable)?.color?.takeIf { Color.alpha(it) == 255 }
        private val dark = color?.let { Color.luminance(it) < 0.3f }
            ?: (bar.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES)
        private val surface = DockSurface(density, color ?: if (dark) 0xff222126.toInt() else Color.WHITE, dark)
        private var applied: DockPlan? = null
        var placement: DockPlacement? = null
            private set
        private var selection: View? = null
        private var ownTranslation = oldTranslation
        private var wide = false

        fun laidOutWidth(width: Int, lp: MarginLayoutParams) = if (wide) lp.width else width - lp.leftMargin - lp.rightMargin

        fun reclaimsSpace(plan: DockPlan) = plan.side < (applied?.side ?: 0)

        fun ownsLayout(owner: ViewGroup, lp: MarginLayoutParams): Boolean {
            val plan = applied ?: return false
            val placed = placement
            if (owner !== parent || lp !== params || lp.isMarginRelative != relative ||
                bar.background !== surface || bar.elevation != raised ||
                bar.translationX != ownTranslation || bar.paddingBottom != oldPadding - removed
            ) return false
            val height = if (oldHeight == WRAP_CONTENT) lp.height == WRAP_CONTENT && bar.minimumHeight == plan.height
            else lp.height == plan.height
            if (placed == null) {
                return start == oldStart + plan.side && end == oldEnd + plan.side &&
                    lp.bottomMargin == plan.bottom && height && lp.width == oldWidth
            }
            return start == placed.left && end == 0 && lp.width == placed.width &&
                lp.bottomMargin == plan.bottom && height
        }

        fun offset(): Float = bar.translationX + (placement?.left ?: 0)

        fun place(x: Float) {
            // The host may have written its own offset; then we stop moving it.
            if (bar.translationX != ownTranslation) return
            val next = x - (placement?.left ?: 0)
            if (ownTranslation == next) return
            ownTranslation = next
            bar.translationX = next
        }

        fun apply(plan: DockPlan, placement: DockPlacement?, selected: View, x: Float) {
            val previous = applied
            val previousPlacement = this.placement
            applied = plan
            this.placement = placement
            if (previous == null) {
                bar.background = surface
                bar.elevation = raised
                if (removed > 0) padding(oldPadding - removed)
            }
            val wasWide = wide
            wide = placement != null
            if (wasWide != wide || previousPlacement != placement || previous != plan) {
                if (placement != null) {
                    if (previousPlacement != placement) {
                        start = placement.left
                        end = 0
                        params.width = placement.width
                    }
                    if (wasWide && bar.translationX != ownTranslation) {
                        bar.translationX = oldTranslation
                        ownTranslation = oldTranslation
                    }
                } else {
                    start = oldStart + plan.side
                    end = oldEnd + plan.side
                    if (wasWide) {
                        params.width = oldWidth
                        if (bar.translationX == ownTranslation) bar.translationX = oldTranslation
                        ownTranslation = oldTranslation
                    }
                }
                params.bottomMargin = plan.bottom
                if (oldHeight == WRAP_CONTENT) bar.minimumHeight = plan.height else params.height = plan.height
                bar.layoutParams = params
            }
            surface.select(x, selected.width, previous == plan && selected !== selection, reducedMotion)
            selection = selected
        }

        fun restore() {
            val plan = applied ?: return
            val placed = placement
            // Roll back each field only if the host has not written its own replacement.
            val bottom = if (bar.paddingBottom == oldPadding - removed) oldPadding else bar.paddingBottom
            if (bar.background === surface) bar.background = original
            if (bottom != bar.paddingBottom) padding(bottom)
            if (bar.elevation == raised) bar.elevation = oldElevation
            if (oldHeight == WRAP_CONTENT && bar.minimumHeight == plan.height) bar.minimumHeight = oldMinimum
            if (bar.layoutParams !== params || bar.parent != null && bar.parent !== parent) return
            if (bar.translationX == ownTranslation && ownTranslation != oldTranslation) bar.translationX = oldTranslation
            if (params.isMarginRelative == relative) {
                if (placed != null) {
                    if (start == placed.left) start = oldStart
                    if (end == 0) end = oldEnd
                } else if (start == oldStart + plan.side) start = oldStart
                if (end == oldEnd + plan.side) end = oldEnd
            }
            if (placed != null && params.width == placed.width) params.width = oldWidth
            if (params.bottomMargin == plan.bottom) params.bottomMargin = originalBottom
            if (oldHeight != WRAP_CONTENT && params.height == plan.height) params.height = oldHeight
            bar.layoutParams = params
        }

        private fun padding(bottom: Int) {
            if (bar.isPaddingRelative) bar.setPaddingRelative(bar.paddingStart, bar.paddingTop, bar.paddingEnd, bottom)
            else bar.setPadding(bar.paddingLeft, bar.paddingTop, bar.paddingRight, bottom)
        }
    }
}
