@file:Suppress("DEPRECATION")

package com.redstar.redefinebili.player

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsetsController
import android.view.WindowManager

/** Let the actual player draw under the icons. Never paint a scrim over an edge-to-edge frame. */
internal class PlayerStatusBar(private val window: Window, private val shadow: View? = null) {
    private val decor = window.decorView
    private var background: ColorDrawable? = null
    private var toolbarShade: ToolbarShade? = null
    private data class StatusBar(val color: Int, val contrast: Boolean, val light: Boolean)
    private var original: StatusBar? = null
    private var appliedLight = false
    private var colorView: View? = null
    val isApplied: Boolean get() = original != null

    fun show(
        backgroundHeight: Int = 0,
        color: Int = Color.TRANSPARENT,
        edgeInset: Int = 0,
        light: Boolean = false,
    ): Boolean {
        // Rotation can leave the large window's translucent flag on a flush portrait layout.
        // Don't clear the flag (which re-dispatches insets), or opt unverified players into it.
        if (edgeInset == 0 && window.attributes.flags and WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS != 0) return false
        if (Build.VERSION.SDK_INT >= 30 && window.insetsController == null) return false
        // Legacy background-only support is limited to the empty band above the player.
        if (backgroundHeight > 0) {
            val fill = background ?: ColorDrawable(color).also { background = it; decor.overlay.add(it) }
            if (fill.color != color) fill.color = color
            fill.setBounds(0, 0, decor.width, backgroundHeight)
        } else clearFill()
        if (original == null) {
            val bars = StatusBar(window.statusBarColor,
                Build.VERSION.SDK_INT >= 29 && window.isStatusBarContrastEnforced, lightAppearance())
            original = bars
            appliedLight = bars.light
            if (bars.color != Color.TRANSPARENT) window.statusBarColor = Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= 29 && bars.contrast) window.isStatusBarContrastEnforced = false
        }
        if (appliedLight != light) {
            setLightAppearance(light)
            appliedLight = light
        }
        if (edgeInset > 0) {
            clearStatusBackground(edgeInset)
            if (shadow != null && toolbarShade?.ownsBackground() != true) toolbarShade = ToolbarShade.hide(shadow)
        }
        return true
    }

    private fun clearFill() {
        val fill = background ?: return
        decor.overlay.remove(fill)
        background = null
    }

    // DecorView can keep a black color view above a flush SurfaceView after rotation, even
    // with a transparent statusBarColor (notably with FLAG_TRANSLUCENT_STATUS). Only suppress
    // that plain, noninteractive framework layer. The status icons belong to SystemUI.
    private fun clearStatusBackground(inset: Int) {
        val frame = decor as? ViewGroup ?: return
        val previous = colorView
        if (previous != null && previous.parent !== frame) restoreStatusBackground()
        for (i in 0 until frame.childCount) {
            val view = frame.getChildAt(i)
            if (view.id != android.R.id.statusBarBackground || view.javaClass != View::class.java ||
                view.isClickable || view.isLongClickable || view.isFocusable || view.top != 0 ||
                view.height !in 1..inset || view.width != decor.width || view.visibility != View.VISIBLE ||
                view.background !is ColorDrawable) continue
            if (view.alpha == 1f) {
                colorView = view
                view.alpha = 0f
            }
            return
        }
        restoreStatusBackground()
    }

    private fun restoreStatusBackground() {
        val view = colorView ?: return
        colorView = null
        if (view.alpha == 0f) view.alpha = 1f
    }

    fun restore(fullscreen: Boolean) {
        val bars = original ?: return
        original = null
        toolbarShade?.restore()
        toolbarShade = null
        clearFill()
        restoreStatusBackground()
        // The host's fullscreen window owns its transparent bars, including during a swipe.
        if (fullscreen) return
        if (bars.color != Color.TRANSPARENT && window.statusBarColor == Color.TRANSPARENT) {
            window.statusBarColor = bars.color
        }
        if (Build.VERSION.SDK_INT >= 29 && bars.contrast && !window.isStatusBarContrastEnforced) {
            window.isStatusBarContrastEnforced = true
        }
        if (bars.light != appliedLight && lightAppearance() == appliedLight) setLightAppearance(bars.light)
    }

    private fun lightAppearance(): Boolean = if (Build.VERSION.SDK_INT >= 30) {
        val flags = window.insetsController?.systemBarsAppearance ?: 0
        flags and WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS != 0
    } else {
        decor.systemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR != 0
    }

    private fun setLightAppearance(light: Boolean) {
        if (Build.VERSION.SDK_INT >= 30) {
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            window.insetsController?.setSystemBarsAppearance(if (light) mask else 0, mask)
        } else {
            val mask = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            val flags = decor.systemUiVisibility
            decor.systemUiVisibility = if (light) flags or mask else flags and mask.inv()
        }
    }
}
