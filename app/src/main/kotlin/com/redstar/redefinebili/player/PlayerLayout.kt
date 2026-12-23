package com.redstar.redefinebili.player

// The status bar can be transiently visible over a portrait fullscreen video.
internal fun isFullscreenMode(mode: String?) = mode == "VERTICAL_FULLSCREEN" || mode == "LANDSCAPE_FULLSCREEN"

internal data class PlayerLayout(
    val backgroundHeight: Int,
    val shadeBottom: Int,
    val controlsOffset: Int,
)

/** All coordinates are window pixels. The measured row includes our previous translation. */
internal fun playerLayout(
    topInset: Int,
    playerTop: Int,
    availableBottom: Int,
    controlsTop: Int,
    controlsHeight: Int,
    previousOffset: Int,
    sibling: Boolean = false,
): PlayerLayout? {
    if (topInset <= 0 || playerTop < 0 || controlsHeight <= 0 || availableBottom <= topInset) return null
    // A partially scrolled player or a header above the player must never be painted over.
    if (playerTop != 0 && kotlin.math.abs(playerTop - topInset) > 1) return null
    if (previousOffset < 0 || controlsTop < previousOffset) return null
    val originalTop = controlsTop - previousOffset
    val safeTop = maxOf(originalTop, topInset)
    if ((!sibling && originalTop < playerTop) || controlsHeight > availableBottom - safeTop) return null
    return PlayerLayout(
        backgroundHeight = playerTop,
        shadeBottom = topInset + minOf(topInset / 3, controlsHeight / 4),
        controlsOffset = safeTop - originalTop,
    )
}
