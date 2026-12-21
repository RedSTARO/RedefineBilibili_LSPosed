package com.redstar.redefinebili.navigation

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.animation.DecelerateInterpolator

/** Draws behind the original row: no overlay, touch listener or accessibility node. */
internal class DockSurface(
    private val density: Float,
    private val surface: Int,
    dark: Boolean,
) : Drawable() {
    private val tint = if (dark) 0x29ffa9c5 else 0x1caf245a
    private val edge = if (dark) 0x38ffffff else 0x20643148
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var drawableAlpha = 255
    private var center = 0f
    private var width = 0f
    private var targetCenter = 0f
    private var targetWidth = 0f
    private var motion: ValueAnimator? = null

    fun select(x: Float, slotWidth: Int, animate: Boolean, reduceMotion: Boolean) {
        val w = minOf(slotWidth - 8f * density, 96f * density)
        val immediate = reduceMotion || !ValueAnimator.areAnimatorsEnabled()
        if (targetCenter == x && targetWidth == w && !(immediate && motion?.isRunning == true)) return
        stop()
        targetCenter = x
        targetWidth = w
        if (!animate || immediate || width == 0f) {
            center = x
            width = w
            invalidateSelf()
            return
        }
        val from = center
        val fromWidth = width
        motion = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 200L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                val t = it.animatedFraction
                center = from + (x - from) * t
                width = fromWidth + (w - fromWidth) * t
                invalidateSelf()
            }
            start()
        }
    }

    fun stop() {
        motion?.cancel()
        motion = null
    }

    override fun draw(canvas: Canvas) {
        rect.set(bounds)
        paint.style = Paint.Style.FILL
        round(canvas, surface)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = maxOf(1f, 0.75f * density)
        rect.inset(paint.strokeWidth / 2f, paint.strokeWidth / 2f)
        round(canvas, edge)
        if (width <= 0f) return
        val x = bounds.left + center
        rect.set(x - width / 2, bounds.top + 5f * density, x + width / 2, bounds.bottom - 5f * density)
        paint.style = Paint.Style.FILL
        round(canvas, tint)
    }

    private fun round(canvas: Canvas, color: Int) {
        paint.color = color
        paint.alpha = Color.alpha(color) * drawableAlpha / 255
        val radius = minOf(rect.width(), rect.height()) / 2
        canvas.drawRoundRect(rect, radius, radius, paint)
    }

    override fun getOutline(outline: Outline) {
        outline.setRoundRect(bounds, bounds.height() / 2f)
        outline.alpha = drawableAlpha / 255f
    }

    override fun setAlpha(alpha: Int) {
        drawableAlpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Android drawable opacity")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
