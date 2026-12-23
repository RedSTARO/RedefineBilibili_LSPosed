package com.redstar.redefinebili

import android.app.Activity
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import com.redstar.redefinebili.navigation.DockTouchDelegate
import com.redstar.redefinebili.navigation.FloatingDock
import com.redstar.redefinebili.player.ImmersivePlayer

internal fun attachDemoDock(page: Activity, bar: ViewGroup): DockTouchDelegate {
    val dock = FloatingDock(bar)
    WindowBinding(page, object : PageViews {
        override fun update(options: Options, safe: SafeArea) {
            if (!options.floating || safe.ime || !bar.isShown) return restore()
            val items = (0 until bar.childCount).map(bar::getChildAt).filter { it.isShown }
            val selected = items.singleOrNull { it.isSelected } ?: return restore()
            dock.update(items, selected, bar.remainingBottom(safe), options.margin, options.compact,
                options.reduceMotion, safe.left, safe.right)
        }

        override fun restore() = dock.restore()
    }).start()
    return dock
}

internal fun attachDemoPlayer(page: Activity, player: ViewGroup, controls: View) {
    WindowBinding(page, object : PageViews {
        private val immersive = ImmersivePlayer(page.window, player, controls)
        private val originalShade = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x99000000.toInt(), 0))
        override fun update(options: Options, safe: SafeArea) {
            val full = player.tag == "fullscreen"
            val background = if (full && !options.clearFullscreenShade) originalShade else null
            if (controls.background !== background) controls.background = background
            if (options.immersive && !full && page.canImmerse(safe)) immersive.update(safe.top)
            else immersive.restore()
        }

        override fun restore() {
            if (controls.background === originalShade) controls.background = null
            immersive.restore()
        }
    }).start()
}
