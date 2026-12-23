package com.redstar.redefinebili.player

import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import com.redstar.redefinebili.optional
import java.lang.reflect.Field

/** 9.24 keeps several control layouts around. Use the active one, even while its buttons are hidden. */
internal class FullscreenPlayer(
    private val decor: View,
    private val containerId: Int,
    private val backId: Int,
    private val detailShadow: () -> View? = { null },
) {
    private var controls: ViewGroup? = null
    private var reader: ControlReader? = null
    private var shade: TopShade? = null
    private var toolbar: ToolbarShade? = null
    private var unsupported = false
    private var shadeSupported = true

    fun update(clearShade: Boolean): Boolean {
        if (unsupported || containerId == 0) return false
        val container = controls?.takeIf { it.rootView === decor } ?: run {
            restore()
            controls = null
            val view = decor.findViewById<View>(containerId) as? ViewGroup ?: return false
            if (view.javaClass.name != "tv.danmaku.biliplayerimpl.controlcontainer.ControlContainer") return false
            controls = view
            view
        }
        return optional("player screen mode") {
            val access = reader ?: ControlReader(container.javaClass).also { reader = it }
            val config = access.current.invoke(container)
            val mode = config?.let { access.mode.invoke(it) as? Enum<*> }
            val fullscreen = isFullscreenMode(mode?.name)
            // A missing/changed background must not let the inline status-bar scrim leak
            // back into vertical fullscreen when the system temporarily shows the icons.
            if (!fullscreen || !clearShade) {
                restore()
                return@optional fullscreen
            }
            if (toolbar?.owner?.rootView !== decor) {
                restoreToolbar()
                toolbar = optional("fullscreen detail shadow") { ToolbarShade.hide(detailShadow()) }
            }
            if (shadeSupported) {
                shadeSupported = optional("fullscreen controller") {
                    val active = access.instance.invoke(config) as? ViewGroup
                    if (shade?.owner !== active || active?.parent !== container) {
                        restoreController()
                        if (active != null && active.parent === container && backId != 0 &&
                            active.findViewById<View>(backId) != null
                        ) shade = TopShade.hide(active)
                    }
                    true
                } ?: false
                if (!shadeSupported) restoreController()
            }
            fullscreen
        } ?: run {
            unsupported = true
            restore()
            false
        }
    }

    fun restore() {
        restoreToolbar()
        restoreController()
    }

    private fun restoreToolbar() {
        val previous = toolbar ?: return
        toolbar = null
        optional("restore detail shadow") { previous.restore() }
    }

    private fun restoreController() {
        val previous = shade ?: return
        shade = null
        optional("fullscreen top background") { previous.restore() }
    }

    private class ControlReader(type: Class<*>) {
        val current = type.getMethod("getCurrentControlContainerConfig")
        val mode = current.returnType.getMethod("getScreenModeType")
        val instance by lazy(LazyThreadSafetyMode.NONE) { current.returnType.getMethod("getInstance") }
    }
}

/** Only touch the top drawable. setPanelShadowAlpha would also hide the seek bar background. */
internal class TopShade private constructor(
    val owner: View,
    private val field: Field,
    private val original: BitmapDrawable,
    private val fixedAlpha: Int?,
) {
    fun restore() {
        val current = field.get(owner)
        if (fixedAlpha == null) {
            if (current != null) return // The host installed a new background.
            field.set(owner, original)
        } else {
            if (current !== original || original.alpha != 0) return
            original.alpha = fixedAlpha
        }
        owner.invalidate()
    }

    companion object {
        fun hide(view: View): TopShade? {
            // The Gemini renderer checks d for null before drawing and animating it. The older
            // renderer has a final field e and never animates the drawable alpha itself.
            val key = when (view.javaClass.name) {
                "com.bilibili.playerbizcommonv2.widget.base.PlayerInsetControllerWidget" -> "d"
                "tv.danmaku.bili.ui.videospace.NormalPlayerInsetControllerWidget" -> "e"
                else -> return null
            }
            val field = view.javaClass.getDeclaredField(key)
            if (field.type != Drawable::class.java) return null
            val drawable = field.get(view) as? BitmapDrawable ?: return null
            val alpha = if (key == "e") drawable.alpha else null
            if (alpha == null) field.set(view, null) else drawable.mutate().alpha = 0
            view.invalidate()
            return TopShade(view, field, drawable, alpha)
        }
    }
}
