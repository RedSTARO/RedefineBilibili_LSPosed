package com.redstar.redefinebili.roaming

import android.os.Bundle
import java.lang.reflect.Modifier

private const val MAIN2 = "tv.danmaku.bili.ui.main2"
private const val FRAME = "$MAIN2.basic.BaseMainFrameFragment"
private val booleanType = Boolean::class.javaPrimitiveType!!

private fun Class<*>.field(name: String, expected: Class<*>) = getDeclaredField(name).apply {
    require(type == expected && !Modifier.isStatic(modifiers))
    isAccessible = true
}

// The host restores the pager index and bottom route after building the lists. Do not guess
// either selection during restoration. Only test for state on these two instances; never read it.
private fun RoamingHooks.restoring() = type("androidx.fragment.app.Fragment")
    .field("mSavedFragmentState", Bundle::class.java)

internal fun RoamingHooks.installHome() {
    section("home pages") { installTopTabs() }
    section("bottom navigation") { installBottomTabs() }
    section("game menu") {
        // d converts TabData.top to toolbar actions. No change to the serialized resource cache.
        val convert = type("$MAIN2.resource.MainResourceManager")
            .getDeclaredMethod("d", Int::class.javaPrimitiveType, List::class.java)
        require(Modifier.isStatic(convert.modifiers) && convert.returnType == List::class.java)
        val route = type("$MAIN2.resource.o").getDeclaredField("c").type
        fun menuAction(name: String) = type(name).run {
            field("c", route)
            field("m", Map::class.java)
            field("d", String::class.java)
        }
        val action = matchHost({ menuAction("fap1") }, { menuAction("cun1") })
        after(convert, Enhancement.PURIFY_GAME) { _, _, original ->
            val menu = original as? List<*> ?: return@after original
            if (menu.any { !action.declaringClass.isInstance(it) }) return@after original
            val kept = menu.filterNotTo(ArrayList()) { isGameMenu(action.get(it) as? String) }
            if (kept.size == menu.size) original else kept
        }
    }
    section("home activity entrance") {
        // HomeMenuDataProvider gates insertion of action://fission/entrance_menu on this predicate.
        val model = type("tv.danmaku.bili.ui.main.event.model.EventEntranceModel")
        fun entrance(name: String) = type(name).run {
            val data = getDeclaredField("a")
            require(Modifier.isStatic(data.modifiers) && data.type == model)
            getDeclaredMethod("d").also { require(Modifier.isStatic(it.modifiers) && it.returnType == booleanType) }
        }
        val visible = matchHost({ entrance("afe0") }, { entrance("qhd0") })
        after(visible, Enhancement.BLOCK_TOP_ACTIVITY) { _, _, _ -> false }
    }
    section("recommendation guidance") {
        val guidance = type("com.bilibili.pegasus.compat.RecommendModeKt").getDeclaredMethod("isRcmdGuidanceEnable")
        require(Modifier.isStatic(guidance.modifiers) && guidance.returnType == booleanType)
        after(guidance, Enhancement.BLOCK_RECOMMEND_GUIDANCE) { _, _, _ -> false }
    }
    installHomeSplash()
}

private fun RoamingHooks.installTopTabs() {
    val home = type("$MAIN2.HomeFragmentV2")
    val build = home.declaredMethods.single {
        !Modifier.isStatic(it.modifiers) && it.returnType == List::class.java &&
            it.parameterTypes.singleOrNull() == List::class.java
    }
    val saved = restoring()
    val page = type("com.bilibili.lib.homepage.startdust.secondary.BasePrimaryMultiPageFragment\$b")
    val current = home.field("a0", page)
    val currentId = page.field("a", String::class.java)
    val model = type("$MAIN2.resource.p")
    val id = model.field("a", String::class.java)
    val uri = model.field("c", String::class.java)
    val selected = model.field("d", booleanType)
    val stock = type("$MAIN2.resource.a").getDeclaredMethod("a")
    require(Modifier.isStatic(stock.modifiers) && stock.returnType == List::class.java)
    val restricted = type("com.bilibili.app.comm.restrict.RestrictedMode").getDeclaredMethod("isRestrictedMode")
    require(Modifier.isStatic(restricted.modifiers) && restricted.returnType == booleanType)

    fun project(list: List<*>) = list.map {
        HomeTab(requireNotNull(it), id.get(it) as String, uri.get(it) as String, selected.getBoolean(it))
    }
    before(build, Enhancement.CUSTOMIZE_HOME_TAB, Enhancement.ADD_BANGUMI, Enhancement.ADD_MOVIE) { host, args ->
        val tabs = args[0] as? List<*> ?: return@before null
        if (tabs.isEmpty() || saved.get(host) != null || restricted.invoke(null) != false) return@before null
        val active = current.get(host)?.let { currentId.get(it) as String }
        val original = project(tabs)
        val output = topTabs(original, active, enabled(Enhancement.CUSTOMIZE_HOME_TAB),
            enabled(Enhancement.ADD_BANGUMI), enabled(Enhancement.ADD_MOVIE)) {
            project(stock.invoke(null) as List<*>)
        }
        if (output === original) null else arrayOf(output.mapTo(ArrayList()) { it.original })
    }
}

private fun RoamingHooks.installBottomTabs() {
    // Resolve the concrete provider through the frame's abstract accessor. Both the
    // accessor name and the obfuscated provider type can change independently.
    val frame = type(FRAME)
    val tab = type("$FRAME\$o")
    val providerApi = type("$FRAME\$n")
    val provider = frame.declaredMethods.single {
        Modifier.isAbstract(it.modifiers) && it.parameterCount == 0 && providerApi.isAssignableFrom(it.returnType)
    }.returnType
    val source = provider.field("a", type("$MAIN2.MainFragment"))
    val build = provider.getDeclaredMethod("a")
    val saved = restoring()
    val previous = frame.field("a0", List::class.java)
    val selected = frame.declaredMethods.single {
        !Modifier.isStatic(it.modifiers) && it.parameterCount == 0 && it.returnType == tab
    }
    require(!Modifier.isStatic(build.modifiers) && build.returnType == List::class.java)
    val model = type("$MAIN2.resource.o")
    val resource = tab.field("c", model)
    val id = model.field("a", String::class.java)
    val uri = model.field("d", String::class.java)
    val action = model.field("k", booleanType)

    fun project(item: Any?): HomeTab {
        val data = resource.get(item)
        return HomeTab(requireNotNull(item), id.get(data) as String, uri.get(data) as String,
            action = action.getBoolean(data))
    }
    after(build, Enhancement.SHOWING_BOTTOM_ITEMS) { owner, _, original ->
        val pages = original as? ArrayList<*> ?: return@after original
        val host = source.get(owner) ?: return@after original
        if (saved.get(host) != null) return@after original
        val old = previous.get(host) as? List<*> ?: return@after original
        // No active fragment on first construction. On refresh keep the descriptor identified
        // by the same resolver as Kf; an unresolved active page is not permission to remove it.
        val current = if (old.isEmpty()) null else {
            val active = selected.invoke(host) ?: return@after original
            project(active)
        }
        val tabs = pages.map(::project)
        val output = bottomTabs(tabs, current)
        // Kf casts its input to ArrayList and computes positions itself.
        if (tabs === output) original else output.mapTo(ArrayList()) { it.original }
    }
}
