package com.redstar.redefinebili.navigation

import android.graphics.Outline
import android.graphics.drawable.ColorDrawable
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.MarginLayoutParams
import android.view.ViewOutlineProvider
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RelativeLayout
import com.redstar.redefinebili.Options
import com.redstar.redefinebili.SafeArea
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Keep the host's measurement, badges, selection and input dispatch. Compose fills its wrapper;
 * the native TabHost has a taller transparent area for skins ABOVE the bottom-aligned row.
 */
internal class HostDock(
    private val bar: ViewGroup,
    private val content: ViewGroup,
    private val nativeRow: LinearLayout? = null,
    private val followingId: Int = 0,
    private val mallId: Int = 0,
    private val mallBodyId: Int = 0,
    private val mallHeaderId: Int = 0,
    private val reduceMotion: () -> Boolean = { false },
) : DockTouchDelegate, DockTouchTarget {
    private var slide: DockSlide? = null
    private val accessibility get() = bar.context.getSystemService(AccessibilityManager::class.java)
    private val location = IntArray(2)
    private var state: Baseline? = null
    private var refused = false
    private val density = bar.resources.displayMetrics.density
    private var probeSig: String? = null
    private val outline = object : ViewOutlineProvider() {
        override fun getOutline(view: View, out: Outline) {
            val h = (nativeRow?.height ?: view.height).coerceAtMost(view.height)
            out.setRoundRect(0, view.height - h, view.width, view.height, h / 2f)
        }
    }

    fun update(options: Options, safe: SafeArea, inset: Int): Boolean {
        probe(bar.parent as? ViewGroup, bar.layoutParams as? MarginLayoutParams, state,
            nativeRow?.height ?: bar.height, nativeRow?.childCount ?: 6, inset, options)
        if (refused || !bar.isLaidOut || bar.isLayoutRequested || !content.isLaidOut) return false
        val parent = bar.parent as? ViewGroup ?: return reject()
        val lp = bar.layoutParams as? MarginLayoutParams ?: return reject()
        val base = state
        val height = nativeRow?.height ?: bar.height
        val count = nativeRow?.childCount ?: 6 // Conservative upper bound for virtual Compose tabs.
        // A tab can hide/repopulate the native row or activate a full-width skin. These are
        // page states, not evidence that the coordinator ignores our layout parameters.
        if (nativeRow != null) {
            if (!nativeRow.isShown || !nativeRow.isLaidOut || count == 0 ||
                bar.getChildAt(0)?.visibility != View.GONE) return unavailable()
            // Switching pages can request only a body remeasure; the bar itself need not move.
            if (content.isLayoutRequested) return false
            // The previous side margins may still be applied on the first narrow-window layout.
            if (bar.width < count * dp(48)) return unavailable()
        }
        val plan = planDock(parent.width, count, density, height, base?.margin ?: lp.bottomMargin, inset,
            options.margin, options.compact) ?: return unavailable()
        val required = height + plan.bottom + dp(4)
        if (nativeRow != null && content.paddingBottom < height &&
            (content.paddingBottom != 0 || !matchesFullPage(parent, required))
        ) return unavailable()
        if (parent !== content.parent || (lp.width != ViewGroup.LayoutParams.MATCH_PARENT &&
                lp.width != base?.ownedWidth) ||
            lp.isMarginRelative || bar.scaleX != 1f || bar.scaleY != 1f ||
            // 44 dp covers fixed-pixel host rows on higher-density screens; 56 dp stays the ceiling.
            height !in dp(44)..dp(56) || bar.height !in height..dp(80) ||
            bar.resources.configuration.fontScale > 1.3f || !matchesRow()
        ) return reject()
        val applyBar = base == null || !base.ownsBar(lp)
        if (base == null) {
            // The Compose row can finish measuring before the host applies its first tab's
            // bottom reservation. Wait for the next layout instead of disabling this window.
            if (nativeRow == null && content.paddingBottom < height) return false
            if (lp.leftMargin != 0 || lp.rightMargin != 0 || lp.bottomMargin < 0 ||
                bar.width != parent.width || abs(parent.height - bar.bottom - lp.bottomMargin) > 1
            ) return reject()
            if (nativeRow != null) {
                val body = content.layoutParams as? MarginLayoutParams ?: return reject()
                if (body.height != ViewGroup.LayoutParams.MATCH_PARENT || body.bottomMargin != 0 ||
                    content.height != parent.height) return reject()
            }
        } else if (nativeRow == null) {
            // The tab can replace its content padding without replacing the floating bar.
            // Never capture our own bottom margin (+8dp), outline or offset as a new baseline.
            if (applyBar && !base.reconcileCompose(lp)) return reject()
        } else if (applyBar ||
            (if (base.wide) abs(bar.width - base.ownedWidth) > 1
            else abs(bar.width + 2 * base.side - parent.width) > 1) ||
            !base.ownsBody() || content.height != parent.height - base.delta
        ) return reject()

        val current = base ?: Baseline(lp).also { state = it }
        // Do not grow a fixed host row to match the taller standalone preview.
        val side = if (options.compact) minOf(plan.side, dp(8)) else plan.side
        val bottom = plan.bottom
        val placement = placement(parent, safe, count)
        val wide = placement?.moves == true
        if (applyBar || current.side != side || current.bottom != bottom || current.wide != wide ||
            (wide && (current.ownedWidth != placement!!.width || current.ownedLeft != placement.left))
        ) {
            current.side = side
            current.bottom = bottom
            current.wide = wide
            current.placement = placement
            bar.outlineProvider = outline
            bar.clipToOutline = true
            bar.elevation = current.raised
            if (wide) {
                current.ownedWidth = placement!!.width
                current.ownedLeft = placement.left
                lp.width = placement.width
                lp.leftMargin = placement.left
                lp.rightMargin = 0
            } else {
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT
                lp.leftMargin = side
                lp.rightMargin = side
                if (bar.translationX == current.ownTranslation) bar.translationX = 0f
                current.ownTranslation = 0f
            }
            lp.bottomMargin = bottom
            bar.layoutParams = lp
        } else if (current.placement !== placement) {
            current.placement = placement
        }
        follow(wide)
        if (current.body != null) {
            // Native tabs share one body. Home supplies row-height padding; following and mall do
            // not. Always subtract the active page's padding, never our previous margin.
            val delta = (required - content.paddingBottom).coerceAtLeast(0)
            if (current.delta != delta) {
                current.delta = delta
                current.body.bottomMargin = delta
                content.layoutParams = current.body
            }
        } else {
            // Home, Following and Mine can supply different reservations. Restore the active
            // tab's own padding, not the first tab's or the value written by our last pass.
            if (content.paddingBottom != current.reserved) current.padding = content.paddingBottom
            current.reserved = maxOf(current.padding, required)
            setReserve(current.reserved)
        }
        return true
    }

    /** Safe insets are window-relative; the row is placed inside the parent's padded space. */
    private fun placement(parent: ViewGroup, safe: SafeArea, count: Int): DockPlacement? {
        val decor = bar.rootView
        parent.getLocationInWindow(location)
        val parentX = location[0]
        decor.getLocationInWindow(location)
        val decorX = location[0]
        val leftInset = (safe.left - decorX - parentX - parent.paddingLeft).coerceAtLeast(0)
        val rightInset = (safe.right - (decorX + decor.width - parentX - parent.width) - parent.paddingRight)
            .coerceAtLeast(0)
        val inner = parent.width - parent.paddingLeft - parent.paddingRight
        return dockPlacement(inner, decor.height, density, count,
            bar.resources.configuration.fontScale, leftInset, rightInset)
    }

    private fun follow(wide: Boolean) {
        val current = state ?: return
        if (wide && slide == null) {
            slide = DockSlide(
                density,
                target = { this },
                placement = { state?.placement },
                canFollow = { canFollow() },
                reduceMotion = reduceMotion,
            )
        }
        slide?.sync()
    }

    private fun canFollow(): Boolean {
        val decor = bar.rootView
        return decor.hasWindowFocus() && accessibility?.isTouchExplorationEnabled != true &&
            bar.isShown && bar.alpha > 0f && state?.wide == true
    }

    override fun beforeTouch(event: MotionEvent) {
        slide?.beforeTouch(event.actionMasked, event.rawX, event.rawY)
    }

    override fun afterTouch() {
        slide?.afterTouch()
    }

    override fun offset(): Float = state?.let { bar.translationX + (it.placement?.left ?: 0) } ?: 0f

    override fun place(x: Float) {
        val current = state ?: return
        // The host may have written its own offset; then we stop moving it.
        if (bar.translationX != current.ownTranslation) return
        val next = x - (current.placement?.left ?: 0)
        if (current.ownTranslation == next) return
        current.ownTranslation = next
        bar.translationX = next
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

    fun restore() {
        val previous = state ?: return
        slide?.release()
        slide = null
        state = null
        if (bar.outlineProvider === outline) {
            bar.outlineProvider = previous.provider
            if (bar.clipToOutline) bar.clipToOutline = previous.clipped
        }
        if (bar.elevation == previous.raised) bar.elevation = previous.elevation
        val body = previous.body
        if (body != null) {
            if (content.layoutParams === body && body.bottomMargin == previous.delta && previous.delta != 0) {
                body.bottomMargin = 0
                content.layoutParams = body
            }
        } else if (content.paddingBottom == previous.reserved) setReserve(previous.padding)
        val lp = previous.lp
        if (bar.layoutParams !== lp) return
        if (bar.translationX == previous.ownTranslation && previous.ownTranslation != 0f) bar.translationX = 0f
        if (previous.wide) {
            if (lp.width == previous.ownedWidth) lp.width = ViewGroup.LayoutParams.MATCH_PARENT
            if (lp.leftMargin == previous.ownedLeft) lp.leftMargin = 0
            if (lp.rightMargin == 0 && previous.ownedLeft != 0) lp.rightMargin = 0
        }
        if (lp.bottomMargin == previous.bottom) lp.bottomMargin = previous.margin
        if (lp.leftMargin == previous.side) lp.leftMargin = 0
        if (lp.rightMargin == previous.side) lp.rightMargin = 0
        bar.layoutParams = lp
    }

    private fun unavailable(): Boolean {
        restore()
        return false
    }

    private fun reject(): Boolean {
        refused = true
        return unavailable()
    }

    private fun dp(value: Int) = (value * density).roundToInt()

    private fun probe(
        parent: ViewGroup?, lp: MarginLayoutParams?, base: Baseline?, height: Int, count: Int, inset: Int, options: Options,
    ) {
        val sig = "ref=$refused barLaid=${bar.isLaidOut} barReq=${bar.isLayoutRequested} cLaid=${content.isLaidOut} " +
            "barW=${bar.width} barH=${bar.height} barB=${bar.bottom} lpW=${lp?.width} lpL=${lp?.leftMargin} lpR=${lp?.rightMargin} " +
            "lpB=${lp?.bottomMargin} margRel=${lp?.isMarginRelative} parW=${parent?.width} parH=${parent?.height} " +
            "cPad=${content.paddingBottom} cReq=${content.isLayoutRequested} scale=${bar.scaleX}/${bar.scaleY} " +
            "font=${bar.resources.configuration.fontScale} h=$height n=$count native=${nativeRow != null} " +
            "base=${base != null} inset=$inset marg=${options.margin} compact=${options.compact} float=${options.floating}"
        if (probeSig != sig) { probeSig = sig; Log.d("RedefineBili", "dock probe: $sig") }
    }

    // A zero padding alone is ambiguous. Only inset known full-height, top-aligned pages.
    // Ignore hidden fragments with stale bounds; overlays are not tabs.
    private fun matchesFullPage(parent: ViewGroup, required: Int): Boolean {
        if (content !is FrameLayout || !content.isShown || content.top != 0 || content.left != 0 ||
            content.width != parent.width || !content.matrix.isIdentity || content.scrollY != 0
        ) return false
        var active: View? = null
        for (i in 0 until content.childCount) {
            val child = content.getChildAt(i)
            if (child.visibility != View.VISIBLE) continue
            if (active != null) return false
            active = child
        }
        val page = active as? ViewGroup ?: return false
        if (page.id <= 0 || !page.isLaidOut || !page.matrix.isIdentity || page.alpha <= 0f ||
            page.layoutParams.width != ViewGroup.LayoutParams.MATCH_PARENT ||
            page.layoutParams.height != ViewGroup.LayoutParams.MATCH_PARENT ||
            page.left != 0 || page.top != 0 || page.width != content.width || page.height != content.height
        ) return false
        val toolbar: View
        val fragment: FrameLayout
        when {
            page.id == followingId && page is LinearLayout -> {
                if (page.orientation != LinearLayout.VERTICAL || page.childCount != 2) return false
                toolbar = page.getChildAt(0)
                fragment = page.getChildAt(1) as? FrameLayout ?: return false
            }
            page.id == mallId && page is RelativeLayout -> {
                // The mall has full-size decoration and a tips layer with the same bounds as
                // base_view. Do not infer its viewport by position or search outside this root.
                toolbar = page.directChild(mallHeaderId) as? ViewGroup ?: return false
                fragment = page.directChild(mallBodyId) as? FrameLayout ?: return false
            }
            else -> return false
        }
        return toolbar.visibility == View.VISIBLE && toolbar.top == 0 && toolbar.height > 0 &&
            toolbar.left == 0 && toolbar.width == page.width &&
            parent.height - required >= toolbar.height + dp(48) &&
            fragment.visibility == View.VISIBLE && fragment.top == toolbar.bottom && fragment.height > 0 &&
            fragment.left == 0 && fragment.width == page.width && fragment.bottom == page.height
    }

    private fun ViewGroup.directChild(id: Int): View? {
        if (id <= 0) return null
        var match: View? = null
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.id != id) continue
            if (match != null) return null
            match = child
        }
        return match
    }

    private fun matchesRow(): Boolean {
        val row = nativeRow ?: return bar.childCount == 1 && bar.getChildAt(0).width == bar.width
        val stack = row.parent as? LinearLayout ?: return false
        if (bar.childCount != 2 || bar.getChildAt(1) !== stack ||
            bar.background != null || stack.background != null || row.background !is ColorDrawable ||
            stack.childCount != 2 || stack.getChildAt(1) !== row || row.childCount !in 3..6 ||
            stack.width != bar.width || row.width != bar.width || stack.bottom != bar.height || row.bottom != stack.height ||
            !stack.matrix.isIdentity || !row.matrix.isIdentity || row.scrollX != 0 || row.scrollY != 0
        ) return false
        val minSize = dp(48)
        for (i in 0 until row.childCount) {
            val item = row.getChildAt(i)
            if (item.visibility != View.VISIBLE || !item.isClickable || !item.matrix.isIdentity ||
                item.width < minSize || item.height != row.height || item.top != 0 ||
                item.left < 0 || item.right > row.width) return false
        }
        return true
    }

    private fun setReserve(px: Int) {
        if (content.paddingBottom == px) return
        if (content.isPaddingRelative) content.setPaddingRelative(content.paddingStart, content.paddingTop, content.paddingEnd, px)
        else content.setPadding(content.paddingLeft, content.paddingTop, content.paddingRight, px)
    }

    private inner class Baseline(var lp: MarginLayoutParams) {
        val elevation = bar.elevation
        val raised = maxOf(elevation, dp(4).toFloat())
        val provider: ViewOutlineProvider? = bar.outlineProvider
        val clipped = bar.clipToOutline
        val margin = lp.bottomMargin
        var padding = content.paddingBottom
        val body = if (nativeRow != null) content.layoutParams as MarginLayoutParams else null
        var side = 0
        var bottom = 0
        var reserved = padding
        var delta = 0
        var wide = false
        var ownedWidth = 0
        var ownedLeft = 0
        var ownTranslation = 0f
        var placement: DockPlacement? = null
        private val appliedLeft get() = if (wide) ownedLeft else side
        private val appliedRight get() = if (wide) 0 else side

        // Recomposition can copy the params or reset some fields to their original values.
        // Reuse the same vertical anchor and only reclaim fields we recognize.
        fun reconcileCompose(params: MarginLayoutParams): Boolean {
            if ((params.leftMargin != 0 && params.leftMargin != appliedLeft) ||
                (params.rightMargin != 0 && params.rightMargin != appliedRight) ||
                (params.bottomMargin != bottom && params.bottomMargin != margin) ||
                (bar.outlineProvider !== outline && bar.outlineProvider !== provider) ||
                (bar.elevation != raised && bar.elevation != elevation) ||
                (bar.translationX != ownTranslation && bar.translationX != 0f)) return false
            ownTranslation = bar.translationX
            lp = params
            return true
        }

        fun ownsBar(params: MarginLayoutParams) = params === lp &&
            lp.leftMargin == appliedLeft && lp.rightMargin == appliedRight &&
            lp.bottomMargin == bottom && bar.outlineProvider === outline &&
            bar.clipToOutline && bar.elevation == raised && bar.translationX == ownTranslation &&
            (if (wide) lp.width == ownedWidth else lp.width == ViewGroup.LayoutParams.MATCH_PARENT)

        fun ownsBody() = body != null && content.layoutParams === body &&
            body.bottomMargin == delta && body.height == ViewGroup.LayoutParams.MATCH_PARENT
    }
}
