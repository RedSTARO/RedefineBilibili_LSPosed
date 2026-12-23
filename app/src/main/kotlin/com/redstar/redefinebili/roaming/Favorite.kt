package com.redstar.redefinebili.roaming

import java.lang.reflect.Modifier

private const val LEGACY = "com.bilibili.ship.theseus.united.page.intro.module.kingposition"
private const val COMPOSE = "com.bilibili.ship.theseus2.united.page.intro.module.kingposition"
private const val FAVORITE = 4

/** Reuse the detail button's existing picker gesture. Never invoke a callback or a favorite API. */
internal fun RoamingHooks.installFavorite() {
    section("detail favorite gesture") {
        val event = type("$LEGACY.KingPositionComponent2\$c")
        val tap = type("${event.name}\$a").asSubclass(event).favoriteEvent()
        val picker = type("${event.name}\$b").asSubclass(event).favoriteEvent()
        val continuation = type("kotlin.coroutines.Continuation")
        val collector = type("$LEGACY.KingPositionService\$create\$1\$1\$14\$a")
            .asSubclass(type("kotlinx.coroutines.flow.FlowCollector"))
        val emit = collector.getDeclaredMethod("emit", Any::class.java, continuation)
        require(!Modifier.isStatic(emit.modifiers) && emit.returnType == Any::class.java)
        // The original collector still checks button availability and sign-in before opening
        // either native picker. Other events, including an actual long press, stay untouched.
        before(emit, Enhancement.OLD_FAV) { receiver, args ->
            if (receiver?.javaClass != collector || !continuation.isInstance(args.getOrNull(1))) null
            else favoriteEventArgs(args, tap, picker)
        }
    }
    section("detail favorite gesture 2") {
        val item = type("b211")
        val fn0 = type("kotlin.jvm.functions.Function0")
        val fn1 = type("kotlin.jvm.functions.Function1")
        val fn2 = type("kotlin.jvm.functions.Function2")
        val bind = type("z211").getDeclaredMethod(
            "b", item, type("a411"), type("androidx.compose.foundation.interaction.MutableInteractionSource"),
            fn0, fn0, fn0, fn2, type("androidx.compose.ui.Modifier"), fn2, fn2,
            type("androidx.compose.runtime.Composer"), Int::class.java,
        )
        require(Modifier.isStatic(bind.modifiers) && bind.returnType == Void.TYPE)
        val binding = FavoriteItemBinding(
            item, type("r211").asSubclass(fn0), type("s211").asSubclass(fn0),
            type("xgy0").asSubclass(fn1), type("noa").asSubclass(fn1), type("$COMPOSE.n0"),
            type("$COMPOSE.entry.FavoriteKingPositionEntry").asSubclass(type("d311")),
        )
        before(bind, Enhancement.OLD_FAV) { _, args -> binding.pickerArgs(args) }
    }
}

private fun Class<*>.favoriteEvent(): Any = getDeclaredField("b").let { field ->
    require(field.type == this && Modifier.isStatic(field.modifiers) && Modifier.isFinal(field.modifiers))
    field.isAccessible = true
    requireNotNull(field.get(null)).also { require(it.javaClass == this) }
}

internal fun favoriteEventArgs(args: List<Any?>, tap: Any, picker: Any): Array<Any?>? {
    if (args.size != 2 || args[0] !== tap) return null
    return arrayOf(picker, args[1])
}

private fun Class<*>.capture(name: String, expected: Class<*>) = getDeclaredField(name).apply {
    require(type == expected && !Modifier.isStatic(modifiers) && Modifier.isFinal(modifiers))
    isAccessible = true
}

/** The R8 lambda classes are shared with unrelated components. Verify the entire dispatch pair. */
private class FavoriteGesture(private val wrapper: Class<*>, private val route: Class<*>, private val tag: Int) {
    private val branch = wrapper.capture("a", Int::class.java)
    private val dispatch = wrapper.capture("b", Any::class.java)
    private val row = wrapper.capture("c", Any::class.java)
    private val action = route.capture("a", Int::class.java)
    private val service = route.capture("b", Any::class.java)

    fun capturedRow(handler: Any?): Any? = if (handler?.javaClass == wrapper) row.get(handler) else null

    fun owner(handler: Any?, item: Any): Any? {
        if (handler?.javaClass != wrapper || branch.getInt(handler) != 0 || row.get(handler) !== item) return null
        val callback = dispatch.get(handler)
        if (callback?.javaClass != route || action.getInt(callback) != tag) return null
        return service.get(callback)
    }
}

internal class FavoriteItemBinding(
    private val row: Class<*>, tap: Class<*>, hold: Class<*>, tapRoute: Class<*>, holdRoute: Class<*>,
    private val service: Class<*>, private val entry: Class<*>,
) {
    private val id = row.capture("a", Int::class.java)
    private val entries = service.capture("b", Map::class.java)
    private val click = FavoriteGesture(tap, tapRoute, 1)
    private val picker = FavoriteGesture(hold, holdRoute, 4)

    fun pickerArgs(args: List<Any?>): Array<Any?>? {
        if (args.size != 12) return null
        val item = args[0] ?: return null
        if (item.javaClass != row || id.getInt(item) != FAVORITE) return null
        // Composer.changed(item) remembers both callbacks across equal copies of the same row.
        // Their captured row must still be identical to each other and match the row being drawn.
        val bound = click.capturedRow(args[3]) ?: return null
        if (bound.javaClass != row || bound != item) return null
        val owner = click.owner(args[3], bound) ?: return null
        if (owner.javaClass != service || picker.owner(args[4], bound) !== owner) return null
        val actions = entries.get(owner) as? Map<*, *> ?: return null
        if (actions[FAVORITE]?.javaClass != entry) return null
        return args.toTypedArray().also { it[3] = it[4] }
    }
}
