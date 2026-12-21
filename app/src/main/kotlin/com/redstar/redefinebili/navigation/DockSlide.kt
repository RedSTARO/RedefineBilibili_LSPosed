package com.redstar.redefinebili.navigation

import android.animation.ValueAnimator
import android.view.MotionEvent
import android.view.animation.AccelerateDecelerateInterpolator
import kotlin.math.abs
import kotlin.math.roundToInt

/** Touch entry points forwarded by the window binding before the host dispatches. */
internal interface DockTouchDelegate {
    fun beforeTouch(event: MotionEvent)
    fun afterTouch()
}

/** The placed row exposes its geometry in the parent's inner space so a landing finger can move it. */
internal interface DockTouchTarget {
    /** Current absolute horizontal position, padding excluded. */
    fun offset(): Float

    fun place(x: Float)

    /** Whether the touch landed on the row itself. */
    fun hit(x: Float, y: Float): Boolean

    /** Which half of the window the touch landed on; null outside the window. */
    fun halfAt(x: Float, y: Float): Boolean?
}

/**
 * Slides the floating row to the half of a wide screen where a finger lands the instant the touch
 * goes down. Host drawing, selection and dispatch stay untouched; only our offset moves.
 * Wide screens start on the right; taps on the row, overlays and an unfocused window keep the
 * current side, and narrow screens never move.
 */
internal class DockSlide(
    private val density: Float,
    private val target: () -> DockTouchTarget?,
    private val placement: () -> DockPlacement?,
    private val canFollow: () -> Boolean,
    private val reduceMotion: () -> Boolean,
    private val animatorsEnabled: () -> Boolean = { ValueAnimator.areAnimatorsEnabled() },
    private val animate: (Float, Float, (Float) -> Unit) -> ValueAnimator? = { from, to, apply ->
        ValueAnimator.ofFloat(from, to).apply {
            interpolator = AccelerateDecelerateInterpolator()
            duration = (180 + (abs(to - from) / density * 0.42f).roundToInt()).coerceAtMost(340).toLong()
            addUpdateListener { apply(it.animatedValue as Float) }
        }.also { it.start() }
    },
) {
    private var right = true
    private var holding = false
    private var motion: ValueAnimator? = null
    private var settled: DockPlacement? = null

    val tracksTaps get() = placement()?.moves == true

    /** Call on every ACTION_DOWN before the host dispatches; never consumes the event. */
    fun beforeTouch(action: Int, x: Float, y: Float) {
        if (action != ACTION_DOWN || !tracksTaps) return
        if (holding) {
            holding = false
            slide()
        }
        val dock = target() ?: return
        if (!canFollow()) return
        if (dock.hit(x, y)) {
            // Holding the physical control still matters if a previous tap is moving it.
            if (motion?.isRunning == true) {
                holding = true
                stop()
            }
        } else {
            // The dock follows the tapped half of a wide screen as soon as the finger lands.
            val side = dock.halfAt(x, y) ?: return
            if (side != right) {
                right = side
                if (canFollow()) slide() else settle()
            }
        }
    }

    /** Resumes a slide the user paused by holding the physical dock. */
    fun afterTouch() {
        if (!holding) return
        holding = false
        if (canFollow()) slide() else settle()
    }

    /** Re-read the placement after a layout update; never interrupt a running slide. */
    fun sync() {
        val plan = placement()
        val dock = target()
        if (plan?.moves != true || dock == null) {
            stop()
            holding = false
            settled = null
            return
        }
        // A layout round trip may reset the offset; the current side still owns the target.
        if (motion?.isRunning == true) return
        if (settled != plan || dock.offset() != plan.x(right).toFloat()) {
            settled = plan
            settle()
        }
    }

    fun release() {
        stop()
        holding = false
        settled = null
    }

    private fun slide() {
        val plan = placement() ?: return
        val dock = target() ?: return
        val from = dock.offset()
        val to = plan.x(right).toFloat()
        stop()
        if (from == to || !animatorsEnabled() || reduceMotion()) {
            dock.place(to)
            return
        }
        motion = animate(from, to) { dock.place(it) }
    }

    private fun settle() {
        stop()
        holding = false
        val plan = placement() ?: return
        target()?.let { it.place(plan.x(right).toFloat()) }
    }

    private fun stop() {
        motion?.cancel()
        motion = null
    }

    private companion object {
        const val ACTION_DOWN = 0
    }
}
