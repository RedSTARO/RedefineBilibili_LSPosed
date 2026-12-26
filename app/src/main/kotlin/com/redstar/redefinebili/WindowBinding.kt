@file:Suppress("DEPRECATION")

package com.redstar.redefinebili

import android.app.Activity
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.LinearLayout
import com.redstar.redefinebili.navigation.DockTouchDelegate
import com.redstar.redefinebili.navigation.HostDock
import com.redstar.redefinebili.player.DetailViews
import com.redstar.redefinebili.player.FullscreenPlayer
import com.redstar.redefinebili.player.ImmersivePlayer
import com.redstar.redefinebili.player.SplitPlayer
import com.redstar.redefinebili.player.StoryPlayer

internal const val LOG_TAG = "RedefineBili"

internal inline fun <T> optional(operation: String, action: () -> T): T? {
    try {
        return action()
    } catch (e: Throwable) {
        if (e !is Exception && e !is LinkageError) throw e
        Log.w(LOG_TAG, "$operation unavailable: ${e.javaClass.simpleName}")
        return null
    }
}

internal interface PageViews {
    fun update(options: Options, safe: SafeArea)
    fun restore()
}

/** One binding per resumed window. These callbacks observe the host; none consume its Insets. */
internal class WindowBinding(
    private val page: Activity,
    private val views: PageViews,
) :
    ViewTreeObserver.OnGlobalLayoutListener, ViewTreeObserver.OnWindowFocusChangeListener,
    View.OnAttachStateChangeListener, SharedPreferences.OnSharedPreferenceChangeListener {
    private val decor = page.window.decorView
    private val prefs = page.preferences()
    private var settings = Options.read(prefs)
    private var running = false

    fun start() {
        if (running) return
        running = true
        decor.addOnAttachStateChangeListener(this)
        decor.viewTreeObserver.addOnGlobalLayoutListener(this)
        decor.viewTreeObserver.addOnWindowFocusChangeListener(this)
        prefs.registerOnSharedPreferenceChangeListener(this)
        if (decor.isLaidOut) onGlobalLayout()
    }

    fun stop() {
        if (!running) return
        running = false
        decor.removeOnAttachStateChangeListener(this)
        decor.viewTreeObserver.takeIf { it.isAlive }?.run {
            removeOnGlobalLayoutListener(this@WindowBinding)
            removeOnWindowFocusChangeListener(this@WindowBinding)
        }
        prefs.unregisterOnSharedPreferenceChangeListener(this)
        views.restore()
    }

    /** The floating row can follow a landing finger only while this binding is live. */
    internal fun touchDelegate(): DockTouchDelegate? = (views as? HostViews)?.touchDelegate()

    override fun onViewAttachedToWindow(v: View) = Unit
    override fun onViewDetachedFromWindow(v: View) {
        optional("detach") { stop() }
    }
    override fun onWindowFocusChanged(focused: Boolean) {
        if (focused) onGlobalLayout()
    }

    override fun onSharedPreferenceChanged(prefs: SharedPreferences, key: String?) {
        optional("preferences") {
            val fresh = Options.read(prefs)
            if (fresh != settings) {
                settings = fresh
                onGlobalLayout()
            }
        }
    }

    override fun onGlobalLayout() {
        if (!running || !decor.isAttachedToWindow || !decor.isLaidOut) return
        optional("layout") {
            try {
                val insets = decor.rootWindowInsets
                if (page.isDestroyed || page.isFinishing || page.isInPictureInPictureMode || insets == null) {
                    views.restore()
                } else {
                    views.update(settings, page.safeArea(insets))
                }
            } catch (e: Throwable) {
                stop() // A bad layout must not trigger a retry on every layout pass.
                throw e
            }
        }
    }
}

private fun Activity.safeArea(insets: WindowInsets): SafeArea {
    val cut = insets.displayCutout
    val left = cut?.safeInsetLeft ?: 0
    val right = cut?.safeInsetRight ?: 0
    val top = cut?.safeInsetTop ?: 0
    val bottom = cut?.safeInsetBottom ?: 0
    if (Build.VERSION.SDK_INT >= 30) {
        val status = WindowInsets.Type.statusBars()
        val nav = insets.getInsets(WindowInsets.Type.navigationBars() or WindowInsets.Type.mandatorySystemGestures())
        return SafeArea(maxOf(top, insets.getInsets(status).top), maxOf(bottom, nav.bottom),
            maxOf(left, right, nav.left, nav.right), insets.isVisible(WindowInsets.Type.ime()), insets.isVisible(status),
            maxOf(left, nav.left), maxOf(right, nav.right))
    }
    val hidden = window.decorView.systemUiVisibility and View.SYSTEM_UI_FLAG_FULLSCREEN != 0 ||
        window.attributes.flags and WindowManager.LayoutParams.FLAG_FULLSCREEN != 0
    return SafeArea(maxOf(top, insets.stableInsetTop), maxOf(bottom, insets.stableInsetBottom),
        maxOf(left, right, insets.stableInsetLeft, insets.stableInsetRight),
        insets.systemWindowInsetBottom > insets.stableInsetBottom + 80 * resources.displayMetrics.density, !hidden,
        maxOf(left, insets.stableInsetLeft), maxOf(right, insets.stableInsetRight))
}

internal fun View.remainingBottom(safe: SafeArea): Int {
    val parent = parent as? ViewGroup ?: return safe.bottom
    val xy = IntArray(2)
    parent.getLocationInWindow(xy)
    return remainingInset(safe.bottom, rootView.height, xy[1] + parent.height - parent.paddingBottom)
}

internal fun Activity.canImmerse(safe: SafeArea): Boolean {
    val decor = window.decorView
    return safe.statusVisible && safe.top > 0 && safe.side == 0 && decor.width < decor.height &&
        !safe.ime && !isInMultiWindowMode && !isInPictureInPictureMode
}

/** Match a small, observed hierarchy, not a translated label, virtual node or adapter position. */
internal class HostViews(
    private val page: Activity,
    private val ids: MutableMap<String, Int> = HashMap(),
) : PageViews {
    private val decor = page.window.decorView
    private val home = page.javaClass.name == MAIN
    private var dock: HostDock? = null
    private var player: ImmersivePlayer? = null
    private var split: SplitPlayer? = null
    private var story: StoryPlayer? = null
    private var reportedVideoEdge = false
    internal val immersiveActive: Boolean get() = player?.isApplied == true || split?.isApplied == true
    internal val videoEdgeActive: Boolean get() = player?.isVideoEdgeToEdge == true || split?.isApplied == true
    private var primary: ViewGroup? = null
    private var secondary: View? = null
    private var attempts = 0
    private val fullscreen = if (!home) {
        FullscreenPlayer(decor, id("control_container"), id("bbplayer_fullscreen_back"), ::detailShadow)
    } else null
    private var options: Options? = null
    private var rowInfo = "unresolved"
    private var stall: String? = null

    private fun noteStall(signature: String) {
        if (stall != signature) {
            stall = signature
            Log.d(LOG_TAG, "dock inactive: $signature")
        }
    }

    internal fun touchDelegate(): DockTouchDelegate? = if (home) dock else null

    @Suppress("DiscouragedApi")
    private fun id(name: String): Int = ids.getOrPut(name) { page.resources.getIdentifier(name, "id", BILI) }

    private fun find(name: String, root: View = decor): View? {
        val id = id(name)
        return if (id == 0) null else root.findViewById(id)
    }

    // theseus_united_video_details also places a 65dp gradient *beside* the ordinary toolbar.
    // It can outlive that toolbar during a transition, independently of the fullscreen widget.
    private fun detailShadow(): View? {
        val panel = find("collapsing_toolbar") as? ViewGroup ?: return null
        if (panel.javaClass.name != "com.bilibili.ship.theseus.united.widget.LockableCollapsingToolbarLayout") return null
        val row = find("nav_top_bar", panel) ?: return null
        if (row.parent !== panel || row.javaClass.name != "com.bilibili.ship.theseus.united.widget.TouchAwareToolbar") return null
        return find("shadow", panel)?.takeIf { it.parent === panel }
    }

    private fun resolveDock() {
        val parent = find("coordinatorLayout") as? ViewGroup ?: return
        val body = find("content", parent) as? ViewGroup ?: return
        if (body.parent !== parent) return
        val compose = find("tab_host", parent) as? ViewGroup
        val native = find("bottom_navigation", parent) as? ViewGroup
        val bar: ViewGroup
        val row: LinearLayout?
        if (compose?.parent === parent) {
            if (native?.parent === parent ||
                compose.javaClass.name != "tv.danmaku.bili.home.components.bottomtab.WindowAwareComposeView" ||
                compose.childCount != 1 ||
                compose.getChildAt(0).javaClass.name != "androidx.compose.ui.platform.AndroidComposeView") return
            bar = compose
            row = null
        } else {
            bar = native ?: return
            if (bar.parent !== parent || bar.javaClass.name != "com.bilibili.lib.homepage.widget.TabHost" ||
                bar.childCount != 2 || bar.getChildAt(0) !== find("tab_background", bar)) return
            val stack = bar.getChildAt(1) as? LinearLayout ?: return
            if (stack.orientation != LinearLayout.VERTICAL || stack.childCount != 2 ||
                stack.getChildAt(0) !== find("bottom_tab_divider", stack)) return
            // "container" is a common id. Only resolve it inside this specific TabHost.
            row = stack.getChildAt(1) as? LinearLayout ?: return
            if (row !== find("container", stack) || row.orientation != LinearLayout.HORIZONTAL) return
        }
        primary = bar
        secondary = body
        rowInfo = if (row != null) "row=${row.height}x${row.width} skin=${bar.getChildAt(0)?.visibility} count=${row.childCount}"
        else "compose=${bar.childCount} h=${bar.height}"
        dock = if (row == null) HostDock(bar, body, reduceMotion = { options?.reduceMotion == true }) else HostDock(
            bar, body, row,
            followingId = id("following_home_container"),
            mallId = id("mall_fragment_root_view"),
            mallBodyId = id("base_view"),
            mallHeaderId = id("app_bar"),
            reduceMotion = { options?.reduceMotion == true },
        )
    }

    private fun resolve() {
        // Only retry while the initial fragment is attaching. Once bound, use the actual views.
        if (attempts++ >= 24) return
        if (home) {
            resolveDock()
        } else {
            val area = find("video_area") as? ViewGroup ?: return
            val parent = area.parent as? ViewGroup ?: return
            val header = find("appbar", parent) as? ViewGroup ?: return
            val collapsing = find("collapsing_toolbar", header) as? ViewGroup ?: return
            val row = find("nav_top_bar", collapsing) ?: return
            val video = find("video_container", area) as? ViewGroup ?: return
            if (parent.javaClass.name != "com.bilibili.ship.theseus.united.widget.TheseusAncestorLayout" ||
                row.javaClass.name != "com.bilibili.ship.theseus.united.widget.TouchAwareToolbar" ||
                video.parent !== area || row.parent !== collapsing || collapsing.parent !== header ||
                header.parent !== parent) return
            primary = area
            secondary = row
            val round = find("round_container", parent) as? ViewGroup
            val overlay = find("fl_root_container", parent) as? ViewGroup
            val controlId = id("control_container")
            val detail = if (controlId != 0 && round?.parent === parent &&
                round.javaClass.name == "com.bilibili.playerbizcommonv2.view.RoundFrameLayout" &&
                overlay?.parent === parent) {
                DetailViews(video, round, overlay, controlId, find("shadow", collapsing)?.takeIf { it.parent === collapsing })
            } else null
            player = ImmersivePlayer(page.window, area, row, detail = detail)
        }
    }

    override fun update(options: Options, safe: SafeArea) {
        this.options = options
        val wide = !home && decor.width > decor.height &&
            !page.isInMultiWindowMode && !page.isInPictureInPictureMode
        // A story can report a fullscreen player mode even while its comment sheet is
        // docked. Handle the verified story layout independently of Theseus fullscreen.
        if (story?.attached == false) {
            story?.restore()
            story = null
        }
        val fullscreenActive = fullscreen?.update(options.clearFullscreenShade) == true
        if (wide && options.videoOnRight) {
            if (story == null && split?.attached != true) story = StoryPlayer.bind(page.window, ::id)
            story?.let {
                split?.restore()
                split = null
                player?.restore(fullscreen = fullscreenActive)
                it.update(safe)
                return
            }
        } else story?.restore()
        // Check the actual mode before the portrait/insets gate: swiping down in vertical
        // fullscreen makes the status icons visible, but must never reinstall the inline shade.
        if (fullscreenActive) {
            player?.restore(fullscreen = true)
            split?.restore(fullscreen = true)
            return
        }
        // Theseus swaps two cached setContentView roots on fold/unfold. Rebind the actual
        // large layout independently of the portrait resolver's initial attachment budget.
        if (split?.attached == false) {
            split?.restore()
            split = null
            attempts = 0
        }
        if (wide && (options.immersive || options.videoOnRight)) {
            player?.restore()
            // The host can reuse the very same portrait views on the next rotation.
            // A rejected or stale geometry from the old window must not follow them.
            player = null
            primary = null
            secondary = null
            if (split == null) split = SplitPlayer.bind(page.window, ::id)
            split?.update(options, safe)
            attempts = 0
            return
        }
        if (if (home) !options.floating || safe.ime || safe.side > 0 else !options.immersive || !page.canImmerse(safe)) {
            restore()
            return
        }
        split?.restore()
        if (primary != null && (primary?.rootView !== decor || secondary?.rootView !== decor)) {
            restore()
            primary = null
            secondary = null
            dock = null
            player = null
            attempts = 0
        }
        if (primary == null) resolve()
        val container = primary ?: return
        if (!container.isShown || container.alpha == 0f || container.translationY != 0f) {
            restore()
            return
        }
        if (home) {
            val applied = dock?.update(options, safe, container.remainingBottom(safe)) == true
            if (applied) stall = null else {
                val lp = container.layoutParams as? android.view.ViewGroup.MarginLayoutParams
                noteStall("resolved=${dock != null} $rowInfo bar=${container.width}x${container.height} " +
                    "margin=${lp?.leftMargin}/${lp?.rightMargin}/${lp?.bottomMargin} " +
                    "pad=${(secondary as? View)?.paddingBottom} side=${safe.side} ime=${safe.ime} floating=${options.floating}")
            }
        } else {
            // The standard detail toolbar and its parent scroll out of the way on collapse.
            val toolbar = secondary ?: return
            val header = toolbar.parent?.parent as? View
            // A measured but auto-hidden toolbar still needs its safe position when revealed.
            val hiddenRow = toolbar.visibility == View.INVISIBLE &&
                (toolbar.parent as? View)?.isShown == true
            if ((!toolbar.isShown && !hiddenRow) || toolbar.height <= 0 || header?.top != 0) restore()
            else {
                player?.update(safe.top, backgroundOnly = hiddenRow)
                if (videoEdgeActive && !reportedVideoEdge) {
                    reportedVideoEdge = true
                    Log.d(LOG_TAG, "Ordinary video surface reaches window top")
                }
            }
        }
    }

    override fun restore() {
        dock?.restore()
        fullscreen?.restore()
        player?.restore()
        split?.restore()
        story?.restore()
    }
}
