@file:Suppress("DEPRECATION")

package com.redstar.redefinebili.player

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowInsetsController
import android.view.WindowManager

/** The status icons are window-wide, but the contrast gradient belongs to the video pane only. */
internal class PlayerStatusBar(private val window: Window) {
    private val decor = window.decorView
    private val background = ColorDrawable()
    private val shade = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(0xA6000000.toInt(), 0x9F000000.toInt(), 0x99000000.toInt(), 0x90000000.toInt(), 0),
    )
    private data class StatusBar(val color: Int, val contrast: Boolean, val light: Boolean)
    private var original: StatusBar? = null
    val isApplied: Boolean get() = original != null

    fun show(
        left: Int,
        right: Int,
        shadeBottom: Int,
        backgroundHeight: Int = 0,
        color: Int = Color.TRANSPARENT,
        split: Boolean = false,
    ): Boolean {
        // The legacy large layout already draws behind a translucent status bar. Do not clear
        // its layout flag: that would re-dispatch insets and move both panes.
        if (!split && window.attributes.flags and WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS != 0) return false
        if (Build.VERSION.SDK_INT >= 30 && window.insetsController == null) return false
        if (background.color != color) background.color = color
        background.setBounds(left, 0, right, backgroundHeight)
        shade.setBounds(left, 0, right, shadeBottom)
        if (original != null) return true
        val bars = StatusBar(window.statusBarColor,
            Build.VERSION.SDK_INT >= 29 && window.isStatusBarContrastEnforced, lightAppearance())
        original = bars
        // Drawables add no touch targets or accessibility nodes.
        decor.overlay.add(background)
        decor.overlay.add(shade)
        if (bars.color != Color.TRANSPARENT) window.statusBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 29 && bars.contrast) window.isStatusBarContrastEnforced = false
        if (bars.light) setLightAppearance(false)
        return true
    }

    fun restore(fullscreen: Boolean) {
        val bars = original ?: return
        original = null
        decor.overlay.remove(shade)
        decor.overlay.remove(background)
        // The host's fullscreen window owns its transparent bars, including during a swipe.
        if (fullscreen) return
        if (bars.color != Color.TRANSPARENT && window.statusBarColor == Color.TRANSPARENT) {
            window.statusBarColor = bars.color
        }
        if (Build.VERSION.SDK_INT >= 29 && bars.contrast && !window.isStatusBarContrastEnforced) {
            window.isStatusBarContrastEnforced = true
        }
        if (bars.light && !lightAppearance()) setLightAppearance(true)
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
