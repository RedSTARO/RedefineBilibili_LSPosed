package com.redstar.redefinebili.player

import android.util.Log
import android.view.View
import android.view.ViewGroup
import kotlin.math.abs
import kotlin.math.roundToInt

/** Only supplied by the adapter recognizing the 9.24 Theseus phone page. */
internal class DetailViews(
    val video: ViewGroup,
    val round: ViewGroup,
    val overlay: ViewGroup,
    val controlId: Int,
    val shadow: View? = null,
)

internal enum class DetailStage { WAITING, EDGE, UNSUPPORTED }

/**
 * Change one reservation above the *entire* page. The host still measures its own render,
 * transport, comments and overlay layers. Do not claim success until all have relaid out.
 */
internal class DetailPage(
    private val decor: View,
    private val area: ViewGroup,
    private val toolbar: View,
    private val views: DetailViews,
) {
    private val root = area.parent as ViewGroup
    private val collapsing = toolbar.parent as ViewGroup
    private val header = collapsing.parent as ViewGroup
    private val xy = IntArray(2)
    private var gap: StatusGap? = null
    private var allowInsetReplay = false
    private var refused = false
    private val maxControlExtension = (51 * decor.resources.displayMetrics.density).roundToInt()
    private var lastAlignedHeight = 0
    private var resizePending = false
    private var renderer: View? = null
    private var transport: View? = null
    private var shadowOffset = 0
    private var budget = 0
    private val reported = HashSet<String>()

    fun measure(inset: Int, previousOffset: Int): DetailStage {
        if (refused || inset <= 0) return DetailStage.UNSUPPORTED
        val previous = gap
        val lease = previous?.takeIf { it.ownsZero() }
        if (previous != null && lease == null && !allowInsetReplay) return reject("host retook top spacing")
        root.getLocationInWindow(xy)
        val origin = xy[1]
        if (lease != null && previousOffset == 0 && origin == inset &&
            (root.isLayoutRequested || lease.isLayoutRequested)
        ) {
            return DetailStage.WAITING
        }
        // On a foldable the host can swap back to a full-height portrait root while the
        // status background remains black. In that case there is no top space to remove.
        if (xy[0] != 0 || (origin != 0 && (lease != null || origin != inset)) ||
            root.bottom != (root.parent as? View)?.height || root.height + origin != decor.height ||
            root.childCount != 4 || root.getChildAt(0) !== area || root.getChildAt(1) !== header ||
            root.getChildAt(2) !== views.round || root.getChildAt(3) !== views.overlay ||
            views.video.parent !== area || toolbar.parent !== collapsing || collapsing.parent !== header ||
            !area.fills(root.height) || !views.video.fills(root.height) || !views.overlay.fills(root.height) ||
            !header.fills(header.height) || !collapsing.fills(header.height) ||
            toolbar.translationY != previousOffset.toFloat() || toolbar.top != 0 || toolbar.left != 0 ||
            toolbar.width != decor.width || toolbar.height <= 0 || toolbar.height + inset > header.height ||
            !views.round.fills(root.height - header.height, header.height)
        ) return reject("page geometry") {
            " origin=$origin inset=$inset root=${root.height} decor=${decor.height} " +
                "header=${header.top},${header.height} round=${views.round.top},${views.round.height} " +
                "children=${root.childCount} toolbar=${toolbar.top},${toolbar.translationY}"
        }
        val source = StatusGap.inspect(root, decor, inset, lease) ?: return reject("unsupported top spacing") {
            generateSequence(root as View) { it.parent as? View }.take(8).joinToString("; ", " ") {
                val lp = it.layoutParams as? ViewGroup.MarginLayoutParams
                "${it.javaClass.simpleName}:top=${it.top},h=${it.height},p=${it.paddingTop},lp=${lp?.height}/${lp?.topMargin}"
            }
        }
        if (lease == null && previous != null) {
            // Leaving fullscreen can fit the same status bar a second time. Accept just one
            // fully remeasured replay, never a new owner, LayoutParams or inset.
            if (source !is StatusGap || !source.sameReservation(previous)) return reject("host replaced top spacing")
            allowInsetReplay = false
        }
        if (transport?.rootView !== decor || renderer?.rootView !== decor) {
            // Player internals arrive asynchronously, after the host has already laid out its tabs.
            transport = views.video.findViewById<View>(views.controlId) ?: return waiting("transport")
            budget = 80
            renderer = findRenderer(views.video) ?: return waiting("renderer")
        }
        // Theseus recomputes the height cap from the new root height. For a tall clip the
        // header can grow by exactly the reclaimed inset, keeping the comments in place.
        // Validate the current viewport, not the previous frame's height or media ratio.
        if (!alignedControls(origin) || !alignedPicture(origin)) {
            // The header and the player layers are driven by separate layout callbacks. If
            // one still has the last verified height, allow one traversal to catch up.
            if (lease != null && !resizePending && lastAlignedHeight != header.height &&
                (transport?.height == lastAlignedHeight || renderer?.height == lastAlignedHeight)) {
                resizePending = true
                root.requestLayout()
                return DetailStage.WAITING
            }
            return reject("viewport geometry") { path(renderer) + path(transport) }
        }
        lastAlignedHeight = header.height
        resizePending = false
        budget = 128
        if (unsafeTop(area, inset) || unsafeTop(header, inset) || unsafeTop(views.overlay, inset)) {
            return reject("unsafe top control")
        }
        val shadow = views.shadow
        // The sibling gradient can be reset independently of the toolbar on reveal.
        if (shadow?.translationY == 0f) shadowOffset = 0
        if (shadow != null && (shadow.parent !== collapsing || shadow.isClickable || shadow.isLongClickable ||
                shadow.translationY != shadowOffset.toFloat() || shadow.top != 0 || shadow.width != decor.width ||
                shadow.height < toolbar.height || shadow.height + inset > header.height)) return reject("shadow geometry")

        if (source is StatusGap && lease == null) {
            gap = source
            source.remove()
            return DetailStage.WAITING
        }
        if (shadow != null && shadowOffset != inset) {
            shadowOffset = inset
            shadow.translationY = inset.toFloat()
        }
        return DetailStage.EDGE
    }

    private fun View.fills(h: Int, y: Int = 0) = isShown && h > 0 && left == 0 && top == y &&
        height == h && width == decor.width && matrix.isIdentity && scrollX == 0 && scrollY == 0

    private fun findRenderer(view: View): View? {
        if (--budget < 0 || view.visibility != View.VISIBLE) return null
        if (view.javaClass.name == "com.bilibili.cron.SurfaceInternalView") return view
        if (view is ViewGroup) for (i in 0 until view.childCount) {
            if (budget <= 0) break
            findRenderer(view.getChildAt(i))?.let { return it }
        }
        return null
    }

    private fun alignedControls(origin: Int): Boolean {
        val view = transport ?: return false
        if (view.width != decor.width || view.height != header.height || !view.isShown) return false
        return anchored(view, origin)
    }

    private fun alignedPicture(origin: Int): Boolean {
        val picture = renderer ?: return false
        if (!picture.isShown || picture.width <= 0 || picture.height <= 0 || !picture.matrix.isIdentity) return false
        // LayerControl may include a bottom action strip absent from LayerRender. A fitted
        // surface can also be centered *inside* the render frame. Never remove that spacing.
        val frame = picture.parent as? ViewGroup ?: return false
        val bounds = if (frame.width == decor.width && header.height - frame.height in 0..maxControlExtension) {
            if (picture.width > frame.width || picture.height > frame.height ||
                (picture.width != frame.width && picture.height != frame.height) ||
                abs(picture.left + picture.right - frame.width) > 1 ||
                abs(picture.top + picture.bottom - frame.height) > 1) return false
            frame
        } else {
            // Some versions attach the surface directly to the full-height player.
            if (picture.width != decor.width || header.height - picture.height !in 0..maxControlExtension) return false
            picture
        }
        return anchored(bounds, origin)
    }

    private fun anchored(view: View, origin: Int): Boolean {
        var node: View = view
        while (node !== views.video) {
            if (!node.matrix.isIdentity || node.width < view.width || node.height < view.height ||
                node.left != 0 || node.top != 0 || node.scrollY != 0 || node.scrollX != 0) return false
            node = node.parent as? View ?: return false
        }
        view.getLocationInWindow(xy)
        return xy[0] == 0 && xy[1] == origin
    }

    private fun isPlayerFocusContainer(view: View): Boolean {
        if (view !is ViewGroup || view.width != decor.width) return false
        if (view.childCount == 1 && view.getChildAt(0) === renderer &&
            header.height - view.height in 0..maxControlExtension) return true

        // On return from fullscreen the player itself can keep focus. Match the full-size
        // parent of the measured controls only if it also contains the aligned surface.
        if (view.parent !== views.video || transport?.parent !== view || !view.fills(views.video.height)) return false
        var parent = renderer?.parent
        while (parent != null && parent !== views.video) {
            if (parent === view) return true
            parent = parent.parent
        }
        return false
    }

    // Only scan the small top band. The potentially large comments/list subtree is never visited.
    // Unrecognized interactive overlays must not acquire targets under status icons or the cutout.
    private fun unsafeTop(view: View, remaining: Int): Boolean {
        if (--budget < 0) return true
        if (view === toolbar || view.width == 0 || view.height == 0 ||
            view.visibility != View.VISIBLE || view.y >= remaining) return false
        // Exempt focus only, never click actions or the container's children.
        if (view.isClickable || view.isLongClickable || (view.isFocusable && !isPlayerFocusContainer(view))) {
            if (!playerOverlay(view)) {
                trace("top control", view.javaClass.simpleName) { path(view) }
                return true
            }
        }
        if (view is ViewGroup) {
            val limit = remaining - view.y.toInt() + view.scrollY
            for (i in 0 until view.childCount) if (unsafeTop(view.getChildAt(i), limit)) return true
        }
        return false
    }

    // One generic match for the player's own transient UI: the long-press speed chip,
    // its locked toast and the paused page are attached to the player without owning
    // its render/transport layers. Tearing the whole immersion down for any of them
    // flickers the status band on every gesture. Overlays that own the player layers,
    // or sit in the page chrome beside the player, still compete with the icons.
    private fun playerOverlay(view: View): Boolean {
        if (ownsPlayerLayers(view)) return false
        var node: View? = view.parent as? View
        while (node != null && node !== decor) {
            if (node === views.video) return true
            node = node.parent as? View
        }
        return false
    }

    private fun ownsPlayerLayers(view: View): Boolean {
        if (view === renderer || view === transport) return true
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) if (ownsPlayerLayers(view.getChildAt(i))) return true
        }
        return false
    }

    private fun waiting(part: String): DetailStage {
        trace("waiting for $part") { "" }
        return DetailStage.WAITING
    }

    private fun path(view: View?): String = generateSequence(view) { it.parent as? View }.take(8)
        .joinToString("; ", " ") {
            "${it.javaClass.simpleName}:${it.left},${it.top},${it.width}x${it.height} identity=${it.matrix.isIdentity}"
        }

    private inline fun trace(reason: String, qualifier: String = "", describe: () -> String) {
        val key = "$reason:$qualifier:${gap != null}"
        if (reported.size < 16 && reported.add(key)) {
            Log.d("RedefineBili", "Ordinary detail: $reason (relayout=${gap != null})${describe()}")
        }
    }

    fun reject(reason: String = "window or toolbar", describe: () -> String = { "" }): DetailStage {
        trace(reason, describe = describe)
        // If a requested remeasure broke viewport alignment, or the host took the gap back,
        // do not enter an apply / restore layout loop. Initial incomplete trees can still settle.
        if (gap != null) refused = true
        return DetailStage.UNSUPPORTED
    }

    fun restore(fullscreen: Boolean = false) {
        val previous = gap
        if (fullscreen || previous != null) allowInsetReplay = fullscreen
        gap = null
        lastAlignedHeight = 0
        resizePending = false
        renderer = null
        transport = null
        val shadow = views.shadow
        if (shadow != null && shadowOffset != 0 && shadow.translationY == shadowOffset.toFloat()) {
            shadow.translationY = 0f
        }
        shadowOffset = 0
        // In fullscreen the host itself requests zero spacing. Reinstating the portrait
        // reservation here would put a status-height black strip above the picture.
        if (!fullscreen) previous?.restore()
    }
}
