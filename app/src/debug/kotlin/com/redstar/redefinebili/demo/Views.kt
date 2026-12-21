package com.redstar.redefinebili.demo

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup.LayoutParams
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.ImageButton
import android.widget.TextView
import kotlin.math.roundToInt

internal const val FILL = LayoutParams.MATCH_PARENT
internal const val WRAP = LayoutParams.WRAP_CONTENT
internal const val SKY = 0xFF203052.toInt()
internal fun Context.dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

internal class Palette(context: Context) {
    val dark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    val paper = if (dark) 0xFF171619.toInt() else 0xFFFBFAFB.toInt()
    val bar = if (dark) 0xFF262428.toInt() else Color.WHITE
    val ink = if (dark) 0xFFFAF6F8.toInt() else 0xFF221E26.toInt()
    val muted = if (dark) 0xFFC6BFC9.toInt() else 0xFF645E69.toInt()
    val accent = if (dark) 0xFFFFA9C5.toInt() else 0xFFAF245A.toInt()
}

internal fun Context.label(title: String, size: Float, tint: Int, bold: Boolean = false) = TextView(this).apply {
    text = title
    textSize = size
    setTextColor(tint)
    if (bold) typeface = Typeface.DEFAULT_BOLD
    includeFontPadding = false
}

internal fun Context.solid(tint: Int, radius: Int) = GradientDrawable().apply {
    setColor(tint)
    cornerRadius = dp(radius).toFloat()
}

internal fun Context.ripple() = RippleDrawable(ColorStateList.valueOf(0x33898690), null, solid(Color.WHITE, 25))

internal data class SafeArea(val left: Int = 0, val top: Int = 0, val right: Int = 0, val bottom: Int = 0, val ime: Int = 0)

@Suppress("DEPRECATION")
internal fun Activity.edgeToEdge(root: View, light: Boolean, player: Boolean = false, apply: (SafeArea) -> Unit) {
    val decor = window.decorView
    window.statusBarColor = Color.TRANSPARENT
    window.navigationBarColor = Color.TRANSPARENT
    if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
    if (Build.VERSION.SDK_INT >= 30) {
        window.setDecorFitsSystemWindows(false)
        val status = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
        val nav = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(
            (if (light && !player) status else 0) or (if (light) nav else 0), status or nav
        )
    } else {
        decor.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            (if (light && !player) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR else 0) or
            (if (light) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0)
    }
    root.setOnApplyWindowInsetsListener { _, insets ->
        if (Build.VERSION.SDK_INT >= 30) {
            val safe = insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            apply(SafeArea(safe.left, safe.top, safe.right, safe.bottom, insets.getInsets(WindowInsets.Type.ime()).bottom))
        } else {
            val cutout = insets.displayCutout
            val bottom = maxOf(insets.stableInsetBottom, cutout?.safeInsetBottom ?: 0)
            apply(SafeArea(
                maxOf(insets.systemWindowInsetLeft, cutout?.safeInsetLeft ?: 0),
                maxOf(insets.stableInsetTop, cutout?.safeInsetTop ?: 0),
                maxOf(insets.systemWindowInsetRight, cutout?.safeInsetRight ?: 0), bottom,
                insets.systemWindowInsetBottom.takeIf { it > bottom + dp(80) } ?: 0
            ))
        }
        insets
    }
}

internal enum class Glyph { HOME, FEED, POST, SAVED, LATER, PERSON, DISCOVER, SEARCH, LAYOUT, SETTINGS, BACK, PLAY, PAUSE, EXPAND, COLLAPSE }

/** Original 24-unit line icons. Only the shape is painted; the enclosing View owns the action. */
internal class Symbol(context: Context, var glyph: Glyph, var tint: Int) : View(context) {
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 1.8f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            resolveSize(maxOf(suggestedMinimumWidth, context.dp(24)), widthMeasureSpec),
            resolveSize(maxOf(suggestedMinimumHeight, context.dp(24)), heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) = with(canvas) {
        val side = minOf(this@Symbol.width, this@Symbol.height, context.dp(24)).toFloat()
        translate((this@Symbol.width - side) / 2, (this@Symbol.height - side) / 2)
        scale(side / 24f, side / 24f)
        brush.color = tint
        brush.style = Paint.Style.STROKE
        fun line(x: Int, y: Int, x2: Int, y2: Int) = drawLine(x.toFloat(), y.toFloat(), x2.toFloat(), y2.toFloat(), brush)
        fun poly(vararg points: Int) {
            path.rewind()
            path.moveTo(points[0].toFloat(), points[1].toFloat())
            for (i in 2 until points.size step 2) path.lineTo(points[i].toFloat(), points[i + 1].toFloat())
            drawPath(path, brush)
        }
        when (glyph) {
            Glyph.HOME -> poly(3, 10, 12, 3, 21, 10, 21, 21, 15, 21, 15, 14, 9, 14, 9, 21, 3, 21, 3, 10)
            Glyph.FEED -> {
                drawRoundRect(3f, 7f, 21f, 21f, 4f, 4f, brush)
                line(7, 3, 17, 3); poly(10, 11, 15, 14, 10, 17, 10, 11)
            }
            Glyph.POST -> { line(5, 12, 19, 12); line(12, 5, 12, 19) }
            Glyph.SAVED -> poly(5, 3, 19, 3, 19, 21, 12, 16, 5, 21, 5, 3)
            Glyph.LATER -> { drawCircle(12f, 12f, 9f, brush); poly(12, 7, 12, 12, 16, 15) }
            Glyph.PERSON -> {
                drawCircle(12f, 7f, 4f, brush)
                drawArc(4f, 14f, 20f, 28f, 180f, 180f, false, brush)
            }
            Glyph.DISCOVER -> {
                drawCircle(12f, 12f, 9f, brush); poly(16, 8, 14, 14, 8, 16, 10, 10, 16, 8)
            }
            Glyph.SEARCH -> { drawCircle(10f, 10f, 7f, brush); line(15, 15, 21, 21) }
            Glyph.LAYOUT -> {
                drawRoundRect(2f, 5f, 22f, 19f, 4f, 4f, brush)
                line(7, 11, 7, 13); line(12, 11, 12, 13); line(17, 11, 17, 13)
            }
            Glyph.SETTINGS -> {
                drawCircle(12f, 12f, 3f, brush); drawCircle(12f, 12f, 7.5f, brush)
                repeat(8) { line(12, 2, 12, 4); rotate(45f, 12f, 12f) }
            }
            Glyph.BACK -> poly(15, 4, 7, 12, 15, 20)
            Glyph.PLAY -> { brush.style = Paint.Style.FILL; poly(7, 3, 21, 12, 7, 21) }
            Glyph.PAUSE -> { brush.strokeWidth = 4f; line(8, 6, 8, 18); line(16, 6, 16, 18); brush.strokeWidth = 1.8f }
            Glyph.EXPAND, Glyph.COLLAPSE -> repeat(4) {
                if (glyph == Glyph.EXPAND) poly(4, 9, 4, 4, 9, 4) else poly(4, 9, 9, 9, 9, 4)
                rotate(90f, 12f, 12f)
            }
        }
    }

    override fun getAccessibilityClassName(): CharSequence = ImageButton::class.java.name
}

internal fun Context.action(mark: Glyph, name: String, color: Int, click: () -> Unit) = Symbol(this, mark, color).apply {
    contentDescription = name
    minimumHeight = dp(48)
    minimumWidth = dp(48)
    background = ripple()
    isFocusable = true
    setOnClickListener { click() }
}
