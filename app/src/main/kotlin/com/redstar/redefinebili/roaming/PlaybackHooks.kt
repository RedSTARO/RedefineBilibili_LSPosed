package com.redstar.redefinebili.roaming

import java.lang.reflect.Modifier

internal fun RoamingHooks.installPlayback() {
    section("Theseus2 default playback speed") {
        // Follow the setting service shared by the speed menu and playback session.
        val api = type("$UNITED.page.menu.PlaybackSpeedMenuEntry").getDeclaredField("f").type
        val session = type("com.bilibili.ship.theseus2.miniplayer.MiniPlayerPlaybackSession")
        val settings = session.declaredFields.single {
            !Modifier.isStatic(it.modifiers) && it.type != api && api.isAssignableFrom(it.type)
        }.type
        require(settings.getDeclaredMethod("c").returnType == Float::class.java)
        require(settings.getDeclaredMethod("e", Float::class.java).returnType == Void.TYPE)
        val kClass = type("kotlin.reflect.KClass")
        val read = settings.getDeclaredMethod("k", Any::class.java, String::class.java, kClass)
        require(!Modifier.isStatic(read.modifiers) && read.returnType == Any::class.java)
        // KClass is loaded by the app, not necessarily by this module's class loader.
        val floatType = type("kotlin.jvm.internal.Reflection").getMethod("getOrCreateKotlinClass", Class::class.java)
            .invoke(null, Float::class.java)
        require(floatType != null && kClass.isInstance(floatType))
        before(read, Enhancement.DEFAULT_PLAYBACK_SPEED) { _, args -> playbackSpeedArgs(args, floatType, defaultSpeed()) }
    }
    section("Theseus2 half-screen UGC fast start") {
        val quality = PlaybackQuality(::type)
        before(quality.prepare, Enhancement.HALF_SCREEN_QUALITY, transform = quality::followSelected)
    }
}

// The reader still prefers any stored rate, including 1x, over the supplied fallback.
internal fun playbackSpeedArgs(args: List<Any?>, floatType: Any, speed: Float): Array<Any?>? {
    if (args.size != 3 || args[0] != 1f || args[1] != "player_key_video_speed" || args[2] != floatType) return null
    if (speedPercents.none { it / 100f == speed }) return null
    return arrayOf(speed, args[1], args[2])
}

private const val UNITED = "com.bilibili.ship.theseus2.united"

/** Fast play can pass Auto even after applyStoredQualityPreference. Reuse the
 * player's own selection as preparedPlayViewTask does. Never mark it as an explicit switch:
 * the host must still apply its own range and choose among the original media streams. */
internal class PlaybackQuality(type: (String) -> Class<*>) {
    private val strategy = type("$UNITED.page.videoquality.QualityStrategyService")
    private val detail = type("$UNITED.page.videoquality.DetailQualityStrategyProfile")
    private val profile = strategy.getField("h")
    private val initial = strategy.getField("e")
    private val business = initial.type.getField("e")
    private val source = initial.type.getField("d")
    private val fast = type("${source.type.name}\$b").asSubclass(source.type)
    private val screen = strategy.getField("f")
    private val state = screen.type.getMethod("f")
    private val half = state.returnType.getMethod("c")
    private val player = strategy.getField("b")
    private val selection = player.type.getMethod("x")
    private val auto = type("${selection.returnType.name}\$a").asSubclass(selection.returnType)
    private val specific = type("${selection.returnType.name}\$b").asSubclass(selection.returnType)
    private val quality = specific.getField("a")
    private val number = player.type.getMethod("f").returnType.getField("a")
    val prepare = strategy.declaredMethods.single {
        val params = it.parameterTypes
        !Modifier.isStatic(it.modifiers) && params.size == 3 && it.returnType == params[0] &&
            params[1] == selection.returnType && params[2] == Boolean::class.java
    }
    private val item = prepare.returnType
    private val media = item.getField("a")
    private val qualities = media.type.getMethod("a")
    private val settings = type("com.bilibili.playerbizcommon.utils.PlayerSettingHelper")
    private val automatic = settings.getMethod("isQualityAutoSwitch")
    private val saved = settings.getMethod("getDefaultQuality")

    init {
        require(profile.type.isAssignableFrom(detail) && auto != specific)
        require(half.returnType == Boolean::class.java && business.type.isEnum)
        require(quality.type.isAssignableFrom(number.declaringClass) && number.type == Int::class.java)
        require(qualities.returnType == List::class.java)
        require(Modifier.isStatic(automatic.modifiers) && automatic.returnType == Boolean::class.java)
        require(Modifier.isStatic(saved.modifiers) && saved.returnType == Int::class.java)
    }

    fun followSelected(receiver: Any?, args: List<Any?>): Array<Any?>? {
        if (args.size != 3 || args[2] != false || !auto.isInstance(args[1]) || !item.isInstance(args[0])) return null
        if (!strategy.isInstance(receiver) || !detail.isInstance(profile.get(receiver))) return null
        val start = initial.get(receiver) ?: return null
        if (!fast.isInstance(source.get(start)) || (business.get(start) as? Enum<*>)?.name != "UGC") return null
        if (half.invoke(state.invoke(screen.get(receiver))) != true) return null

        val preferred = selection.invoke(player.get(receiver))
        if (!specific.isInstance(preferred)) return null
        val selected = quality.get(preferred)
        if (!number.declaringClass.isInstance(selected)) return null
        val qn = number.getInt(selected)
        // Only ordinary, already offered tiers. Do not invent a quality or guess a fallback.
        if (qn != 16 && qn != 32 && qn != 64 && qn != 80) return null
        if (automatic.invoke(null) != false || saved.invoke(null) != qn) return null
        val offered = qualities.invoke(media.get(args[0])) as? List<*> ?: return null
        if (selected !in offered) return null
        return arrayOf(args[0], preferred, args[2])
    }
}
