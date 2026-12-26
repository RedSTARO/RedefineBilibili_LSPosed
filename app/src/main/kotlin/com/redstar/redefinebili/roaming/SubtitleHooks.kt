package com.redstar.redefinebili.roaming

import com.redstar.redefinebili.roaming.Enhancement.SUBTITLE_LARGE
import com.redstar.redefinebili.roaming.Enhancement.SUBTITLE_REMOVE_BG
import java.lang.reflect.Modifier

private const val CHRONOS = "tv.danmaku.biliplayerv2.service.interact.biz.chronos.chronosrpc.methods"
private const val NORMAL_FONT = 1
private const val LARGE_FONT = 2

internal fun RoamingHooks.installSubtitle() {
    section("Chronos subtitle style") {
        val subtitle = SubtitleSnapshot(::type)
        before(subtitle.serialize, SUBTITLE_LARGE, SUBTITLE_REMOVE_BG) { _, args ->
            subtitle.style(args, enabled(SUBTITLE_LARGE), enabled(SUBTITLE_REMOVE_BG))
        }
    }
    for (event in listOf("receive.GetDanmakuConfig", "send.DanmakuConfigChange")) {
        section("Chronos subtitle font $event") {
            val subtitle = LegacySubtitle(type("$CHRONOS.$event\$SubtitleConfig"))
            before(subtitle.setFontMode, SUBTITLE_LARGE, transform = subtitle::large)
        }
    }
}

// Both renderers use the literal "NULL" for a disabled track. Ignore margin-only updates too.
private fun selected(language: Any?) = language is String && language.isNotBlank() && language != "NULL"

/** Local Chronos display messages only. Never change the player's stored subtitle preference. */
internal class LegacySubtitle(private val model: Class<*>) {
    val setFontMode = model.getDeclaredMethod("setFontMode", Int::class.javaObjectType)
    private val main = model.getDeclaredMethod("getLanguage")
    private val secondary = model.getDeclaredMethod("getSecondaryLanguage")

    init {
        require(setFontMode.returnType == Void.TYPE && !Modifier.isStatic(setFontMode.modifiers))
        require(main.returnType == String::class.java && secondary.returnType == String::class.java)
    }

    fun large(receiver: Any?, args: List<Any?>): Array<Any?>? {
        if (args.singleOrNull() != NORMAL_FONT || !model.isInstance(receiver)) return null
        if (!selected(main.invoke(receiver)) && !selected(secondary.invoke(receiver))) return null
        return arrayOf(LARGE_FONT)
    }
}

/** kntr.common.danmaku.model.SubtitleConfig: pass a copy to the local renderer only.
 * Keep the original for state comparisons, rotation and reuse. cron.Canvas also draws danmaku. */
internal class SubtitleSnapshot(type: (String) -> Class<*>) {
    private companion object {
        const val MAIN = 3
        const val SECONDARY = 5
        const val BACKGROUND = 7
        const val FONT = 8
    }

    // NativeCardDanmakuPresentation retains the display config getter even when R8
    // renames both the nested subtitle model and its generated serializer.
    private val display = type("kntr.app.pegasus.inline.nativeplayer.surface.NativeCardDanmakuPresentation")
        .getDeclaredMethod("getDisplayConfig").returnType
    private val model = display.getField("h").type
    private val tree = type("kotlinx.serialization.json.internal.JsonTreeEncoder")
    private val json = type("kotlinx.serialization.json.JsonEncoder").getMethod("getJson")
    private val chronos = type("kntr.common.chronos.message.a").getField("a")
    val serialize = type("${model.name}\$a").getDeclaredMethod(
        "serialize", type("kotlinx.serialization.encoding.Encoder"), Any::class.java,
    )

    // a..i: bottomMargin, fixedBottomMargin, percentWidth, language, enableEdit,
    // secondaryLanguage, draggable, hasBackground, fontMode (all nullable).
    private val constructor = model.getConstructor(
        Double::class.javaObjectType, Boolean::class.javaObjectType, Double::class.javaObjectType,
        String::class.java, Boolean::class.javaObjectType, String::class.java, Boolean::class.javaObjectType,
        Boolean::class.javaObjectType, Int::class.javaObjectType,
    )
    private val fields = constructor.parameterTypes.mapIndexed { index, expected ->
        model.getField(('a' + index).toString()).also {
            require(it.type == expected && Modifier.isFinal(it.modifiers) && !Modifier.isStatic(it.modifiers))
        }
    }

    init {
        require(serialize.returnType == Void.TYPE && !Modifier.isStatic(serialize.modifiers))
        require(serialize.parameterTypes[0].isAssignableFrom(tree))
        require(json.declaringClass.isAssignableFrom(tree) && chronos.type == json.returnType)
        require(Modifier.isStatic(chronos.modifiers) && Modifier.isFinal(chronos.modifiers))
    }

    fun style(args: List<Any?>, large: Boolean, removeBackground: Boolean): Array<Any?>? {
        if ((!large && !removeBackground) || args.size != 2) return null
        val encoder = args[0] ?: return null
        val value = args[1] ?: return null
        if (value.javaClass != model || encoder.javaClass != tree) return null
        val renderer = chronos.get(null) ?: return null
        if (json.invoke(encoder) !== renderer) return null
        val mode = fields[FONT].get(value)
        if (mode != NORMAL_FONT && mode != LARGE_FONT) return null
        if (!selected(fields[MAIN].get(value)) && !selected(fields[SECONDARY].get(value))) return null
        val enlarge = large && mode == NORMAL_FONT
        val hide = removeBackground && fields[BACKGROUND].get(value) != false
        if (!enlarge && !hide) return null
        val copy = Array(fields.size) { fields[it].get(value) }
        if (hide) copy[BACKGROUND] = false
        if (enlarge) copy[FONT] = LARGE_FONT
        return arrayOf(encoder, constructor.newInstance(*copy))
    }
}
