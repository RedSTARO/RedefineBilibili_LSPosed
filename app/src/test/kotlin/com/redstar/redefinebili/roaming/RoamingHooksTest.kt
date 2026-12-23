package com.redstar.redefinebili.roaming

import com.redstar.redefinebili.preferences
import kntr.common.share.domain.v1.ShareContent
import kntr.common.share.domain.v1.ShareModeV1.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.lang.reflect.Executable

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoamingHooksTest {
    private val calls = mutableMapOf<Executable, PresentationHook>()
    private val hooks = RoamingHooks(javaClass.classLoader!!) { key, value ->
        assertNull("duplicate $key", calls.put(key, value))
    }

    @Test fun onlyInstallWhenRequestedAndFilterExistingBindingsOnEachPreferenceChange() {
        val prefs = RuntimeEnvironment.getApplication().preferences()
        hooks.start(prefs)
        fun save(active: Boolean, vararg selected: Enhancement) {
            prefs.edit().also(RoamingOptions(active, selected.toSet())::writeTo).apply()
        }
        save(false, Enhancement.PURIFY_SHARE)
        save(true)
        assertEquals(0, calls.size)
        save(true, Enhancement.PURIFY_SHARE)
        assertEquals(setOf("getLink", "getContent"), calls.keys.map { it.name }.toSet())
        val link = "https://b23.tv/abc?share_source=x"
        val content = ShareContent("【分享】$link", link, WeChatMiniProgram)
        fun get(name: String, item: ShareContent = content): Any? {
            val key = ShareContent::class.java.getMethod(name)
            val hook = calls[key] ?: return key.invoke(item)
            return hook.call(item, emptyList()) { key.invoke(item) }
        }
        // Missing legacy classes are isolated; the modern share model still works.
        assertEquals("https://b23.tv/abc", get("getLink"))
        assertEquals("【分享】https://b23.tv/abc", get("getContent"))
        assertSame(WeChatMiniProgram, get("getMode"))
        save(true, Enhancement.MINI_PROGRAM)
        assertEquals(3, calls.size)
        assertEquals(link, get("getLink"))
        assertSame(Link, get("getMode"))
        assertSame(Link, get("getMode", ShareContent(null, link, QQMiniProgram)))
        assertSame(Text, get("getMode", ShareContent(null, link, Text)))
        assertSame(QQMiniProgram, get("getMode", ShareContent(null, null, QQMiniProgram)))
        assertSame(WeChatMiniProgram, get("getMode", ShareContent(null, "javascript:foo", WeChatMiniProgram)))
        save(false, Enhancement.MINI_PROGRAM)
        assertSame(WeChatMiniProgram, get("getMode"))
        save(true, Enhancement.PURIFY_SHARE)
        assertEquals(3, calls.size)
    }

    @Test fun selectingOnlyMiniProgramDoesNotHookContentOrLink() {
        val selected = RoamingOptions(true, setOf(Enhancement.MINI_PROGRAM))
        hooks.update(selected)
        assertEquals("getMode", calls.keys.single().name)
        hooks.update(selected.copy(selected = selected.selected + Enhancement.PURIFY_SHARE))
        assertEquals(setOf("getMode", "getLink", "getContent"), calls.keys.map { it.name }.toSet())
        hooks.update(RoamingOptions())
        hooks.update(selected)
        assertEquals(3, calls.size)
    }

    @Test fun guardsKeepOriginalOnInvalidArgumentsAndDoNotSwallowOrRetryHostFailures() {
        val target = String::class.java.getMethod("substring", Int::class.java)
        val args = listOf(1)
        val bad = PresentationHook(target, { true }, { _, _ -> arrayOf("bad") }, { _, _, _ -> 1 })
        val throws = PresentationHook(target, { true }, { _, _ -> error("changed") }, { _, _, _ -> throw NoClassDefFoundError() })
        val disabled = PresentationHook(target, { false }, { _, _ -> throw AssertionError() }, { _, _, _ -> throw AssertionError() })
        for (hook in listOf(bad, throws, disabled)) {
            var count = 0
            assertEquals("host", hook.call("ahost", args) { count++; assertNull(it); "host" })
            val failure = IllegalStateException("host error")
            assertSame(failure, assertThrows(IllegalStateException::class.java) {
                hook.call("ahost", args) { count++; throw failure }
            })
            assertEquals(2, count)
        }
    }

    @Test fun supportsConstructorArgumentsAndIntentionalNullableGetterResultsButNotNullPrimitives() {
        val constructor = StringBuilder::class.java.getConstructor(Int::class.java)
        val before = PresentationHook(constructor, { true }, { _, _ -> arrayOf(12) })
        assertEquals(12, before.call(null, listOf(1)) { it!![0] })
        val nullable = ShareContent::class.java.getMethod("getContent")
        val clear = PresentationHook(nullable, { true }, after = { _, _, _ -> null })
        assertNull(clear.call(null, emptyList()) { "value" })
        val length = String::class.java.getMethod("length")
        val primitive = PresentationHook(length, { true }, after = { _, _, _ -> null })
        assertEquals(3, primitive.call("abc", emptyList()) { 3 })
    }
}
