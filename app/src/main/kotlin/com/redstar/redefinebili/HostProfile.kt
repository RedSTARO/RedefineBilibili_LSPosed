package com.redstar.redefinebili

import android.app.Activity

internal const val BILI = "tv.danmaku.bili"
internal const val INTEGRATED_BILI = "com.redstar.redefinebili.bili"
internal const val MAIN = "tv.danmaku.bili.MainActivityV2"
internal const val DETAILS = "com.bilibili.ship.theseus.detail.UnitedBizDetailsActivity"
internal const val BUILD_924 = 9_240_300L
internal const val MODULE_VERSION = "0.2.0"

/** The renamed test fixture and other applications are never module hosts. */
internal fun inScope(owner: String?, process: String?, first: Boolean) =
    first && (owner == BILI || owner == INTEGRATED_BILI) && process == owner

/** The package whitelist alone is not sufficient; verify the two actual host Activity classes. */
internal fun isBiliHost(loader: ClassLoader): Boolean = try {
    val main = Class.forName(MAIN, false, loader)
    val details = Class.forName(DETAILS, false, loader)
    Activity::class.java.isAssignableFrom(main) && Activity::class.java.isAssignableFrom(details)
} catch (_: ClassNotFoundException) {
    false
} catch (_: LinkageError) {
    false
}

internal fun supportsPage(owner: String, build: Long, name: String) =
    (name == MAIN || name == DETAILS) && supportsHostBuild(owner, build)

internal fun supportsHostBuild(owner: String, build: Long) = when (owner) {
    BILI -> build == 9_200_300L || build == BUILD_924
    INTEGRATED_BILI -> build == BUILD_924
    else -> false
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
