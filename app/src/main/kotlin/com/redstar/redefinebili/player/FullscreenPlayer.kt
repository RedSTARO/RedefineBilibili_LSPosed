package com.redstar.redefinebili.player

import android.view.View
import android.view.ViewGroup
import com.redstar.redefinebili.optional

/** 9.24 keeps several control layouts around. Use the active one, even while its buttons are hidden. */
internal class FullscreenPlayer(
    private val decor: View,
    private val containerId: Int,
) {
    private var controls: ViewGroup? = null
    private var reader: ControlReader? = null
    private var unsupported = false

    fun update(): Boolean {
        if (unsupported || containerId == 0) return false
        val container = controls?.takeIf { it.rootView === decor } ?: run {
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
            isFullscreenMode(mode?.name)
        } ?: run {
            unsupported = true
            false
        }
    }

    private class ControlReader(type: Class<*>) {
        val current = type.getMethod("getCurrentControlContainerConfig")
        val mode = current.returnType.getMethod("getScreenModeType")
    }
}
