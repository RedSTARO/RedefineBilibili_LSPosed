package com.redstar.redefinebili.player

import android.graphics.drawable.GradientDrawable
import android.view.View

/** Match only the Theseus toolbar shadow. Never hide the toolbar, buttons or lower seek bar. */
internal class ToolbarShade private constructor(
    val owner: View,
    private val gradient: GradientDrawable,
    private val alpha: Int,
) {
    fun ownsBackground() = owner.background === gradient && gradient.alpha == 0

    fun restore() {
        if (ownsBackground()) gradient.alpha = alpha
    }

    companion object {
        private val stops = intArrayOf(0x99000000.toInt(), 0x3c000000, 0)

        fun hide(view: View?): ToolbarShade? {
            if (view == null || view.javaClass != View::class.java || view.isClickable || view.isLongClickable) return null
            val gradient = view.background as? GradientDrawable ?: return null
            if (gradient.orientation != GradientDrawable.Orientation.TOP_BOTTOM || !stops.contentEquals(gradient.colors) ||
                gradient.alpha == 0 || gradient.colorFilter != null) return null
            val saved = ToolbarShade(view, gradient, gradient.alpha)
            gradient.mutate().alpha = 0
            return saved
        }
    }
}
