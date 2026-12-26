package com.redstar.redefinebili

import android.app.Activity

internal const val BILI = "tv.danmaku.bili"
internal const val INTEGRATED_BILI = "com.redstar.redefinebili.bili"
internal const val MAIN = "tv.danmaku.bili.MainActivityV2"
internal const val DETAILS = "com.bilibili.ship.theseus.detail.UnitedBizDetailsActivity"
internal const val STORY = "com.bilibili.video.story.StoryVideoActivity"
internal const val MODULE_VERSION = "0.3.0"

/** The renamed test fixture and other applications are never module hosts. */
internal fun inScope(owner: String?, process: String?, first: Boolean) =
    first && (owner == BILI || owner == INTEGRATED_BILI) && process == owner

/** An absent optional player must not disable the launcher, settings or unrelated adapters. */
internal fun isBiliHost(loader: ClassLoader): Boolean = try {
    Activity::class.java.isAssignableFrom(Class.forName(MAIN, false, loader))
} catch (_: ClassNotFoundException) {
    false
} catch (_: LinkageError) {
    false
}

/** The transparent story launcher also inherits StoryVideoActivity, via a generated base. */
internal fun supportsPage(type: Class<out Activity>): Boolean {
    if (type.name == MAIN) return true
    var current: Class<*>? = type
    while (current != null && current != Activity::class.java) {
        if (current.name == DETAILS || current.name == STORY) return true
        current = current.superclass
    }
    return false
}

internal data class SafeArea(
    val top: Int = 0,
    val bottom: Int = 0,
    val side: Int = 0,
    val ime: Boolean = false,
    val statusVisible: Boolean = true,
    val left: Int = 0,
    val right: Int = 0,
)

/** Parent padding or a parent already ending above the bars counts towards the inset. */
internal fun remainingInset(required: Int, windowHeight: Int, parentBottom: Int): Int =
    (required - (windowHeight - parentBottom).coerceAtLeast(0)).coerceAtLeast(0)
