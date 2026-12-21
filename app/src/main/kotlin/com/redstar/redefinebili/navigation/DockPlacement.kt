package com.redstar.redefinebili.navigation

import kotlin.math.roundToInt

/**
 * Horizontal placement of the floating row, in the parent's inner space (padding excluded).
 * [left] and [right] are the two pinned positions; differing values mean the row can move.
 */
internal data class DockPlacement(val width: Int, val left: Int, val right: Int) {
    val moves get() = right != left
    fun x(onRight: Boolean) = if (onRight) right else left
}

/** 600 dp of safe width, or 520 dp once the window is landscape: only then two sides are worth drawing. */
internal fun useWideLayout(width: Int, height: Int, density: Float) =
    height > 0 && (width >= 600 * density || width > height && width >= 520 * density)

/**
 * Wide screens get a compact row pinned near one edge so a landing finger can choose the side;
 * narrow screens return null and keep the centered full row. Never compresses native touch
 * targets below 48 dp each, and never draws two sides without room beside the row.
 */
internal fun dockPlacement(
    width: Int, height: Int, density: Float, count: Int, fontScale: Float, safeLeft: Int, safeRight: Int,
): DockPlacement? {
    fun dp(value: Int) = (value * density).roundToInt()
    if (width <= 0 || height <= 0 || count !in 2..6 || !density.isFinite() || density <= 0f ||
        safeLeft < 0 || safeRight < 0 || !fontScale.isFinite() || fontScale <= 0f
    ) return null
    val safeWidth = width - safeLeft - safeRight
    val available = safeWidth - dp(24)
    val minimum = maxOf(dp(280), (dp(56) * count * fontScale.coerceAtLeast(1f)).roundToInt())
    if (available < minimum) return null
    if (!useWideLayout(safeWidth, height, density) || available - minimum < dp(48)) return null
    val compact = minOf(dp(420), (safeWidth * 0.58f).roundToInt())
        .coerceIn(minimum, minOf(available, maxOf(minimum, dp(420))))
    if (available - compact < dp(48)) return null
    return DockPlacement(compact, safeLeft + dp(12), width - safeRight - dp(12) - compact)
}

/** The half of the window the finger landed on; null outside the window. */
internal fun halfAt(width: Int, x: Float): Boolean? {
    if (width <= 0 || x < 0f || x >= width) return null
    return x >= width / 2f
}