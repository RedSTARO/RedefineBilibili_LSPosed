@file:Suppress("OVERRIDE_DEPRECATION")

package com.redstar.redefinebili.demo

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.FrameLayout.LayoutParams as Frame
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams as Row
import android.widget.ScrollView
import android.widget.SeekBar
import com.redstar.redefinebili.attachDemoPlayer
import com.redstar.redefinebili.showSettings

/** Offline controls preview; intentionally does not request audio focus or start media playback. */
class PlayerActivity : Activity() {
    private val colors by lazy { Palette(this) }
    private val root by lazy { FrameLayout(this) }
    private val player by lazy { FrameLayout(this) }
    private val controls by lazy { LinearLayout(this) }
    private val transport by lazy { LinearLayout(this) }
    private val details by lazy { ScrollView(this) }
    private val index by lazy { intent.getIntExtra("film", 0).coerceIn(films.indices) }
    private val film get() = films[index]
    private val still by lazy { Scenery(this, index) }
    private val seek by lazy { SeekBar(this) }
    private val play by lazy { action(Glyph.PLAY, "播放预览", Color.WHITE) { playback(!running) } }
    private val expand by lazy { action(Glyph.EXPAND, "进入全屏", Color.WHITE) { setFull(!full) } }
    private var running = false
    private var full = false
    private var safe = SafeArea()
    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            seek.progress++
            if (seek.progress >= seek.max) playback(false) else seek.postDelayed(this, 1000)
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        root.setBackgroundColor(Color.BLACK)
        player.setBackgroundColor(SKY)
        root.addView(details, Frame(FILL, FILL))
        root.addView(player, Frame(FILL, WRAP))
        player.addView(still, Frame(FILL, WRAP, Gravity.CENTER))
        controls.gravity = Gravity.CENTER_VERTICAL
        controls.addView(action(Glyph.BACK, "返回", Color.WHITE) { goBack() })
        controls.addView(View(this), Row(0, 0, 1f))
        controls.addView(action(Glyph.SETTINGS, "模块设置", Color.WHITE) { showSettings(this) })
        player.addView(controls, Frame(FILL, dp(52), Gravity.TOP))
        transport.gravity = Gravity.CENTER_VERTICAL
        transport.background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(0xB0000000.toInt(), 0))
        seek.apply {
            contentDescription = "预览进度"
            max = film.duration.substringBefore(':').toInt() * 60 + film.duration.substringAfter(':').toInt()
            progress = state?.getInt("position") ?: 0
            thumbTintList = ColorStateList.valueOf(Color.WHITE)
            progressTintList = ColorStateList.valueOf(Color.WHITE)
        }
        transport.addView(play)
        transport.addView(seek, Row(0, FILL, 1f))
        transport.addView(expand)
        player.addView(transport, Frame(FILL, dp(52), Gravity.BOTTOM))
        details.setBackgroundColor(colors.paper)
        val text = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
            addView(label(film.title, 22f, colors.ink, true).apply { isAccessibilityHeading = true })
            addView(label("${film.author}  ·  ${film.duration}", 15f, colors.muted), Row(FILL, WRAP).apply { topMargin = dp(8) })
            addView(label("本地预览", 16f, colors.accent, true), Row(FILL, WRAP).apply { topMargin = dp(28) })
            addView(label("画面为静态插画，仅演示播放控件。点右上角设置可对比状态栏沉浸效果。", 15f, colors.muted).apply {
                setLineSpacing(dp(5).toFloat(), 1f)
            }, Row(FILL, WRAP).apply { topMargin = dp(8) })
        }
        details.addView(text, FILL, WRAP)
        root.addOnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
            if (r - l != oldR - oldL || b - t != oldB - oldT) resize()
        }
        edgeToEdge(root, !colors.dark, player = true) { if (safe != it) { safe = it; resize() } }
        setContentView(root)
        setFull(state?.getBoolean("full") == true)
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT) {
                goBack()
            }
        }
        attachDemoPlayer(this, player, controls)
    }

    private fun resize() {
        if (root.width <= 0 || root.height <= 0) return
        val room = (root.height - safe.bottom - safe.top).coerceAtLeast(1)
        val height = if (full) root.height else minOf(root.width * 9 / 16, maxOf(dp(112), room * 2 / 3))
        val top = if (full) 0 else safe.top
        player.layoutParams = Frame(FILL, height).apply { topMargin = top }
        val width = minOf(root.width, height * 16 / 9)
        still.layoutParams = Frame(width, width * 9 / 16, Gravity.CENTER)
        controls.setPadding(safe.left, 0, safe.right, 0)
        controls.layoutParams = Frame(FILL, dp(52), Gravity.TOP).apply { topMargin = if (full) safe.top else 0 }
        transport.setPadding(safe.left, 0, safe.right, 0)
        transport.layoutParams = Frame(FILL, dp(52), Gravity.BOTTOM).apply { bottomMargin = if (full) safe.bottom else 0 }
        details.setPadding(safe.left, 0, safe.right, safe.bottom)
        details.layoutParams = Frame(FILL, FILL).apply { topMargin = top + height }
    }

    private fun playback(start: Boolean) {
        running = start
        seek.removeCallbacks(tick)
        if (start) {
            if (seek.progress >= seek.max) seek.progress = 0
            seek.postDelayed(tick, 1000)
        }
        play.glyph = if (start) Glyph.PAUSE else Glyph.PLAY
        play.contentDescription = if (start) "暂停预览" else "播放预览"
        play.invalidate()
    }

    @Suppress("DEPRECATION")
    private fun setFull(enabled: Boolean) {
        full = enabled
        player.tag = if (full) "fullscreen" else "inline"
        details.visibility = if (full) View.GONE else View.VISIBLE
        expand.glyph = if (full) Glyph.COLLAPSE else Glyph.EXPAND
        expand.contentDescription = if (full) "退出全屏" else "进入全屏"
        expand.invalidate()
        resize()
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.apply {
                systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (enabled) hide(WindowInsets.Type.systemBars()) else show(WindowInsets.Type.systemBars())
            }
        } else {
            val flags = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            val before = window.decorView.systemUiVisibility
            window.decorView.systemUiVisibility = if (enabled) before or flags else before and flags.inv()
        }
    }

    private fun goBack() { if (full) setFull(false) else finish() }

    // API 28–32 only; API 33+ is registered with OnBackInvokedDispatcher in onCreate.
    @android.annotation.SuppressLint("GestureBackNavigation")
    override fun onBackPressed() = goBack()

    override fun onPause() {
        playback(false)
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("position", seek.progress)
        outState.putBoolean("full", full)
        super.onSaveInstanceState(outState)
    }
}
