package com.redstar.redefinebili.roaming

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class SubtitleHooksTest {
    class Legacy(val language: String?, val secondaryLanguage: String? = null) {
        var fontMode: Int? = null
    }

    @Test fun legacyOnlyEnlargesAnActiveTrackInNormalMode() {
        val subtitle = LegacySubtitle(Legacy::class.java)
        val primary = Legacy("zh-CN")
        val secondary = Legacy("NULL", "en")
        for (track in listOf(primary, secondary)) {
            assertEquals(2, subtitle.large(track, listOf(1))?.single())
            assertNull(track.fontMode)
            for (mode in listOf(null, 0, 2, 3, "1", 1L)) assertNull(subtitle.large(track, listOf(mode)))
        }
        for (off in listOf(null, Any(), Legacy("NULL", "NULL"), Legacy(null), Legacy(" "))) {
            assertNull(subtitle.large(off, listOf(1)))
        }
        assertNull(subtitle.large(primary, listOf(1, 1)))
    }

    data class Config(
        @JvmField val a: Double? = 45.0, @JvmField val b: Boolean? = true, @JvmField val c: Double? = 0.9,
        @JvmField val d: String? = "zh-CN", @JvmField val e: Boolean? = false, @JvmField val f: String? = "en",
        @JvmField val g: Boolean? = true, @JvmField val h: Boolean? = null, @JvmField val i: Int? = 1,
    )

    object Chronos { @JvmField val a = Any() }
    interface Encoder
    interface JsonEncoder : Encoder { val json: Any }
    class Tree(override val json: Any) : JsonEncoder
    class Serializer {
        @Suppress("UNUSED_PARAMETER")
        fun serialize(encoder: Encoder, value: Any) = Unit
    }

    class Display(@JvmField val h: Config)
    class Presentation(val displayConfig: Display)
    class WrongDisplay(@JvmField val h: Legacy)
    class WrongPresentation(val displayConfig: WrongDisplay)

    private val tree = Tree(Chronos.a)
    private fun adapter(model: Class<*> = Config::class.java) = SubtitleSnapshot { name ->
        when (name) {
            "kntr.app.pegasus.inline.nativeplayer.surface.NativeCardDanmakuPresentation" ->
                if (model == Config::class.java) Presentation::class.java else WrongPresentation::class.java
            "${model.name}\$a" -> Serializer::class.java
            "kntr.common.chronos.message.a" -> Chronos::class.java
            "kotlinx.serialization.encoding.Encoder" -> Encoder::class.java
            "kotlinx.serialization.json.JsonEncoder" -> JsonEncoder::class.java
            "kotlinx.serialization.json.internal.JsonTreeEncoder" -> Tree::class.java
            else -> error(name)
        }
    }

    @Test fun rendererReceivesOnlyTheChosenOverridesAndTheSameEncoder() {
        val subtitle = adapter()
        for (original in listOf(Config(), Config(a = 8.0, b = false, d = "NULL", h = true))) {
            val args = listOf(tree, original)
            val baseline = original.copy()
            for (large in listOf(false, true)) for (hide in listOf(false, true)) {
                val styled = subtitle.style(args, large, hide)
                if (!large && !hide) {
                    assertNull(styled)
                    continue
                }
                checkNotNull(styled)
                assertSame(tree, styled[0])
                assertNotSame(original, styled[1])
                assertEquals(baseline.copy(h = if (hide) false else baseline.h, i = if (large) 2 else 1), styled[1])
                assertNull(subtitle.style(styled.toList(), large, hide))
                assertEquals(baseline, original)
            }
        }
    }

    @Test fun rejectsNonRendererEncodingsAndUnknownOrInactiveModels() {
        val subtitle = adapter()
        for (args in listOf(
            emptyList(), listOf(tree), listOf(tree, Config(), false), listOf(null, Config()), listOf(tree, null),
            listOf(Any(), Config()), listOf(Tree(Any()), Config()), listOf(tree, Any()),
            listOf(tree, Config(d = null, f = "NULL")), listOf(tree, Config(d = "NULL", f = " ")),
            listOf(tree, Config(i = null)), listOf(tree, Config(i = 0)), listOf(tree, Config(i = 3)),
        )) assertNull(subtitle.style(args, true, true))
        assertThrows(NoSuchMethodException::class.java) { adapter(Legacy::class.java) }
    }

    @Test fun changingOrientationAndDisablingDoesNotRequireRestoringTheHostModel() {
        val subtitle = adapter()
        var enabled = true
        val hook = PresentationHook(subtitle.serialize, { enabled }, before = { _, args ->
            subtitle.style(args, large = true, removeBackground = true)
        })
        fun render(model: Config) = hook.call(Serializer(), listOf(tree, model)) { it?.get(1) ?: model }
        val small = Config()
        val full = Config(a = 0.0, b = false, c = null, g = false, h = true, i = 2)
        assertEquals(small.copy(h = false, i = 2), render(small))
        assertEquals(full.copy(h = false), render(full))
        enabled = false
        assertSame(full, render(full))
        assertSame(small, render(small))
    }
}
