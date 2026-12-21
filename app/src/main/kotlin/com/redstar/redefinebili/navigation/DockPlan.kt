package com.redstar.redefinebili.navigation

import kotlin.math.roundToInt

/** All coordinates are pixels. Width excludes the original margins and horizontal padding. */
internal data class DockPlan(val side: Int, val bottom: Int, val height: Int)

internal fun planDock(
    width: Int,
    count: Int,
    density: Float,
    originalHeight: Int,
    originalBottom: Int,
    bottomInset: Int,
    sideMarginDp: Int,
    compact: Boolean,
): DockPlan? {
    if (count !in 2..6 || !density.isFinite() || density <= 0f || width <= 0 ||
        sideMarginDp < 0 || bottomInset < 0 || originalBottom < 0 || originalHeight < 0
    ) return null
    fun dp(value: Int) = (value * density).roundToInt()
    val spare = width - count * dp(48)
    if (spare < 0) return null
    val side = when {
        dp(sideMarginDp) <= spare / 2 -> dp(sideMarginDp)
        dp(8) <= spare / 2 -> dp(8)
        else -> 0
    }
    return DockPlan(
        side,
        maxOf(originalBottom, bottomInset) + dp(8),
        maxOf(originalHeight, dp(if (compact) 56 else 64)),
    )
}

/** Do not infer that arbitrary content padding is part of a system bar. */
internal fun occupiedInset(paddingBottom: Int, inset: Int): Int =
    if (paddingBottom == inset && inset > 0) inset else 0
