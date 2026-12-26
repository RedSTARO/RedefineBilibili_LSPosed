package com.redstar.redefinebili.roaming

import android.content.Context
import java.lang.reflect.Modifier

private const val SPLASH = "tv.danmaku.bili.splash.ad"

// Registration and promotional events only. Birthday (0) and unknown types survive.
internal fun hideEventSplash(kind: Int) = kind == 1 || kind == 2

internal fun hideBrandSplash(source: String?, default: Boolean, custom: Boolean, selected: Boolean) =
    source == "brand" && !default && !custom && !selected

/** Both display selectors return no candidate immediately for an empty second argument. */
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
        val source = type("kntr.srcs.app.splash.model.SplashSource")
        fun selector(owner: String, response: String, order: String) = type(owner).getDeclaredMethod(
            "a", type(response), List::class.java, source, String::class.java, Boolean::class.java,
        ).also { require(Modifier.isStatic(it.modifiers) && it.returnType == type(order)) }
        val choose = matchHost({ selector("u1n2", "c1n2", "t1n2") }, { selector("hcl2", "rbl2", "gcl2") })
        before(choose, Enhancement.PURIFY_SPLASH) { _, args -> emptySplashStrategies(args) }
    }
    section("event splash") {
        val event = type("tv.danmaku.bili.ui.splash.event.EventSplashData")
        fun eventPicker(name: String) = type(name).getDeclaredMethod("a").also {
            require(Modifier.isStatic(it.modifiers) && it.returnType == event)
        }
        val pick = matchHost({ eventPicker("fke0") }, { eventPicker("xmd0") })
        val kind = event.getDeclaredMethod("getEventType")
        require(kind.returnType == Int::class.javaPrimitiveType)
        after(pick, Enhancement.PURIFY_SPLASH) { _, _, value ->
            if (value != null && hideEventSplash(kind.invoke(value) as Int)) null else value
        }
    }
    section("brand splash") {
        val brand = type("tv.danmaku.bili.ui.splash.brand.model.BrandShowInfo")
        fun brandPicker(name: String) = type(name).getDeclaredMethod("d", Context::class.java).also {
            require(Modifier.isStatic(it.modifiers) && it.returnType == brand)
        }
        val pick = matchHost({ brandPicker("bbm") }, { brandPicker("gll") })
        val source = brand.getDeclaredMethod("getSource")
        val baseline = brand.getDeclaredMethod("isDefault")
        val custom = brand.getDeclaredMethod("isCustom")
        val selected = brand.getDeclaredMethod("isSelected")
        require(source.returnType == String::class.java)
        require(listOf(baseline, custom, selected).all { it.returnType == Boolean::class.javaPrimitiveType })
        after(pick, Enhancement.PURIFY_SPLASH) { _, _, value ->
            if (value == null) return@after null
            val hide = hideBrandSplash(source.invoke(value) as? String, baseline.invoke(value) as Boolean,
                custom.invoke(value) as Boolean, selected.invoke(value) as Boolean)
            if (hide) null else value
        }
    }
}
