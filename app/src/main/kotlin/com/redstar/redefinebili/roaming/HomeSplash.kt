package com.redstar.redefinebili.roaming

import android.content.Context
import java.lang.reflect.Modifier

private const val SPLASH = "tv.danmaku.bili.splash.ad"

// Registration and promotional events only. Birthday (0) and unknown types survive.
internal fun hideEventSplash(kind: Int) = kind == 1 || kind == 2

internal fun hideBrandSplash(source: String?, default: Boolean, custom: Boolean, selected: Boolean) =
    source == "brand" && !default && !custom && !selected

/** Both 9.24 selectors return no candidate immediately for an empty second argument. */
internal fun emptySplashStrategies(args: List<Any?>): Array<Any?>? {
    val strategies = args.getOrNull(1) as? List<*> ?: return null
    if (strategies.isEmpty()) return null
    return args.toTypedArray().also { it[1] = emptyList<Any>() }
}

internal fun RoamingHooks.installHomeSplash() {
    section("splash display selection") {
        val choose = type("$SPLASH.core.SplashOrderSelectComponentKt").getDeclaredMethod(
            "b", type("$SPLASH.model.SplashListResponse"), List::class.java, type("$SPLASH.model.SplashSource"),
            String::class.java, Boolean::class.javaPrimitiveType, type("$SPLASH.core.SelectMode"),
        )
        require(Modifier.isStatic(choose.modifiers) && choose.returnType == type("$SPLASH.model.SplashOrder"))
        before(choose, Enhancement.PURIFY_SPLASH) { _, args -> emptySplashStrategies(args) }
    }
    section("KMP splash display selection") {
        val choose = type("hcl2").getDeclaredMethod(
            "a", type("rbl2"), List::class.java, type("kntr.srcs.app.splash.model.SplashSource"),
            String::class.java, Boolean::class.javaPrimitiveType,
        )
        require(Modifier.isStatic(choose.modifiers) && choose.returnType == type("gcl2"))
        before(choose, Enhancement.PURIFY_SPLASH) { _, args -> emptySplashStrategies(args) }
    }
    section("event splash") {
        val event = type("tv.danmaku.bili.ui.splash.event.EventSplashData")
        val pick = type("xmd0").getDeclaredMethod("a")
        val kind = event.getDeclaredMethod("getEventType")
        require(Modifier.isStatic(pick.modifiers) && pick.returnType == event)
        require(kind.returnType == Int::class.javaPrimitiveType)
        after(pick, Enhancement.PURIFY_SPLASH) { _, _, value ->
            if (value != null && hideEventSplash(kind.invoke(value) as Int)) null else value
        }
    }
    section("brand splash") {
        val brand = type("tv.danmaku.bili.ui.splash.brand.model.BrandShowInfo")
        val pick = type("gll").getDeclaredMethod("d", Context::class.java)
        val source = brand.getDeclaredMethod("getSource")
        val baseline = brand.getDeclaredMethod("isDefault")
        val custom = brand.getDeclaredMethod("isCustom")
        val selected = brand.getDeclaredMethod("isSelected")
        require(Modifier.isStatic(pick.modifiers) && pick.returnType == brand && source.returnType == String::class.java)
        require(listOf(baseline, custom, selected).all { it.returnType == Boolean::class.javaPrimitiveType })
        after(pick, Enhancement.PURIFY_SPLASH) { _, _, value ->
            if (value == null) return@after null
            val hide = hideBrandSplash(source.invoke(value) as? String, baseline.invoke(value) as Boolean,
                custom.invoke(value) as Boolean, selected.invoke(value) as Boolean)
            if (hide) null else value
        }
    }
}
