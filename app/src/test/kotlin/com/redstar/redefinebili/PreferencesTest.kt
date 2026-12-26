package com.redstar.redefinebili

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.os.Bundle
import android.os.Process
import com.redstar.redefinebili.roaming.Enhancement
import com.redstar.redefinebili.roaming.Enhancement.*
import com.redstar.redefinebili.roaming.Group
import com.redstar.redefinebili.roaming.MAX_RULE_TEXT
import com.redstar.redefinebili.roaming.RoamingOptions
import com.redstar.redefinebili.roaming.keywordSet
import com.redstar.settings.decodePage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBinder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PreferencesTest {
    private val context = RuntimeEnvironment.getApplication()
    private val prefs = context.preferences()
    private val host = context.getSharedPreferences("host", Context.MODE_PRIVATE)
    private fun rows() = decodePage(biliSettings(context).json()).rows
    private fun change(key: String, value: String) = biliSettings(context).update(key, value)
    private fun sync() {
        receiveSettings(host) { SettingsStore.readForHost(prefs, BILI, it) }
            ?.let { SettingsStore.received(prefs, BILI, it) }
    }

    @Test fun oldPreferencesPreservedAndIndependentSwitchesRoundTrip() {
        prefs.edit().putBoolean("dock", false).putBoolean("player", true).apply()
        assertEquals(Options(floating = false), Options.read(prefs))
        for (bits in 0 until 32) {
            val options = Options(floating = bits and 1 != 0, immersive = bits and 2 != 0,
                clearFullscreenShade = bits and 4 != 0,
                roaming = RoamingOptions(bits and 8 != 0, setOf(FEED_KEYWORDS, DEFAULT_PLAYBACK_SPEED),
                    setOf("C++", "(literal)"), setOf("作者"), 150),
                videoOnRight = bits and 16 != 0)
            options.save(prefs)
            val loaded = Options.read(prefs)
            assertEquals(options, loaded)
            assertEquals(options, loaded.bundle().options())
            assertEquals(options.roaming.active, loaded.roaming.enabled(FEED_KEYWORDS))
            assertFalse(loaded.roaming.enabled(PURIFY_SHARE))
        }
    }

    @Test fun settingsCoverAllFieldsAndEachGroupHasTheRightControls() {
        val rows = rows()
        assertEquals(Options().fields().keys, rows.filter { it.type in setOf("toggle", "choice", "text") }.map { it.key }.toSet())
        assertEquals(39, Enhancement.entries.size)
        for (group in Group.entries) {
            val expected = Enhancement.entries.filter { it.group == group }
            val toggles = rows.filter { it.group == group.title && it.type == "toggle" }
            assertEquals(expected.map { it.key }, toggles.map { it.key })
            assertTrue(toggles.none { it.enabled })
        }
        change("roaming", "true")
        for (option in Enhancement.entries) change(option.key, "true")
        sync()
        assertEquals(Enhancement.entries.toSet(), Options.read(host).roaming.selected)
        change("roaming", "false")
        sync()
        assertEquals(RoamingOptions(false, Enhancement.entries.toSet()), Options.read(host).roaming)
    }

    @Test fun dependentFieldsRejectDisabledValuesAndPlayerSettingsStayIndependent() {
        change("dock", "false")
        assertThrows(IllegalArgumentException::class.java) { change("margin", "24") }
        assertThrows(IllegalArgumentException::class.java) { change("compact", "true") }
        change("player", "false")
        change("video_on_right", "true")
        sync()
        assertEquals(Options(floating = false, immersive = false, videoOnRight = true), Options.read(host))
        change("dock", "true")
        change("margin", "24")
        change("compact", "true")
        change("reduce_motion", "true")
        change("clear_fullscreen_shade", "false")
        sync()
        assertEquals(Options(margin = 24, compact = true, reduceMotion = true, immersive = false,
            clearFullscreenShade = false, videoOnRight = true), Options.read(host))
    }

    @Test fun rulesSpeedAndResetsReachHostAndDoNotClearOtherGroups() {
        change("roaming", "true")
        assertThrows(IllegalArgumentException::class.java) { change(Options.TITLES, "untouched") }
        assertThrows(IllegalArgumentException::class.java) { change(Options.SPEED, "200") }
        change(FEED_KEYWORDS.key, "true")
        change(DEFAULT_PLAYBACK_SPEED.key, "true")
        change(Options.TITLES, "  (星) \n\nA\n (星)")
        change(Options.AUTHORS, "UP")
        change(Options.SPEED, "150")
        val expected = RoamingOptions(true, setOf(FEED_KEYWORDS, DEFAULT_PLAYBACK_SPEED), setOf("(星)", "A"), setOf("UP"), 150)
        sync()
        assertEquals(expected, Options.read(host).roaming)
        change("reset.PLAYBACK", "reset")
        sync()
        assertEquals(expected.reset(Group.PLAYBACK), Options.read(host).roaming)
        change("reset.FEED", "reset")
        sync()
        assertEquals(RoamingOptions(active = true), Options.read(host).roaming)
        change("reset.all", "reset")
        sync()
        assertEquals(Options(), Options.read(host))
    }

    @Test fun firstImportMergesOnlyUntouchedFieldsAndCannotBeReplayed() {
        val old = Options(margin = 7, compact = true, immersive = false,
            roaming = RoamingOptions(true, setOf(FEED_KEYWORDS, PURIFY_SHARE), setOf("保留")))
        old.save(host)
        host.edit().putString("unrelated", "ignored").apply()
        change("roaming", "true")
        change(OLD_FAV.key, "true")
        change("dock", "false")
        sync()
        val merged = old.copy(floating = false, roaming = old.roaming.copy(selected = old.roaming.selected + OLD_FAV))
        assertEquals(merged, Options.read(host))
        assertEquals(merged, Options.read(prefs))
        assertEquals(BILI, SettingsStore.snapshot(prefs).second)
        assertTrue(rows().first { it.key == "margin" }.value == "7")
        assertFalse(prefs.contains("unrelated"))
        assertEquals("ignored", host.getString("unrelated", null))
        val replay = SettingsStore.readForHost(prefs, BILI, Options().bundle())
        assertEquals(merged, replay.getBundle(VALUES)!!.options())
        change("player", "true")
        assertNull(SettingsStore.snapshot(prefs).second)
        sync()
        assertEquals(merged.copy(immersive = true), Options.read(host))
    }

    @Test fun resetBeforeFirstConnectionWinsEvenIfOldValuesArriveLater() {
        Options(margin = 8, roaming = RoamingOptions(true, setOf(PURIFY_SHARE))).save(host)
        change("reset.all", "reset")
        sync()
        assertEquals(Options(), Options.read(host))
    }

    @Test fun unavailableProviderOrMalformedReplyPreservesLastGoodSettings() {
        val prior = Options(immersive = false, videoOnRight = true)
        prior.save(host)
        receiveSettings(host) { null }
        receiveSettings(host) { Bundle() }
        assertThrows(IllegalArgumentException::class.java) {
            receiveSettings(host) {
                Bundle().apply { putBundle(VALUES, Options().bundle().apply { putString("dock", "invalid") }) }
            }
        }
        assertEquals(prior, Options.read(host))
        assertTrue(prefs.all.isEmpty())
    }

    @Test fun droppedResponseAndLateAcknowledgementCannotConfirmANewerEdit() {
        val revision = SettingsStore.readForHost(prefs, BILI, Bundle()).getString(ACK)!!
        assertNull(SettingsStore.snapshot(prefs).second)
        change("video_on_right", "true")
        SettingsStore.received(prefs, BILI, revision)
        assertNull(SettingsStore.snapshot(prefs).second)
        sync()
        assertEquals(BILI, SettingsStore.snapshot(prefs).second)
    }

    @Test fun untrustedHostsAndMalformedImportsCannotWrite() {
        assertFalse(context.trustedClient("org.example", context.applicationInfo.uid))
        val invalid = Options().bundle().apply { putString("unrelated", "extra") }
        assertThrows(IllegalArgumentException::class.java) { SettingsStore.readForHost(prefs, BILI, invalid) }
        assertTrue(prefs.all.isEmpty())
        assertThrows(IllegalArgumentException::class.java) { change("unrelated", "true") }
        assertThrows(IllegalArgumentException::class.java) { change("margin", "12") }
        assertThrows(IllegalArgumentException::class.java) { change("player", "yes") }
        assertThrows(IllegalArgumentException::class.java) { change("reset.all", "true") }
        assertTrue(prefs.all.isEmpty())
    }

    @Test fun foreignCallersCannotUseEitherProviderToChangeSettings() {
        val hostProvider = Robolectric.setupContentProvider(HostProvider::class.java, hostUri.authority!!)
        val moduleProvider = Robolectric.setupContentProvider(SettingsProvider::class.java,
            "${context.packageName}.redstar.settings")
        shadowOf(hostProvider).setCallingPackage("other.app")
        shadowOf(moduleProvider).setCallingPackage("other.app")
        ShadowBinder.setCallingUid(Process.myUid() + 1)
        ShadowBinder.setCallingPid(Process.myPid() + 1)
        try {
            assertThrows(SecurityException::class.java) { hostProvider.call(READ_SETTINGS, null, Options().bundle()) }
            assertThrows(SecurityException::class.java) { moduleProvider.call("read", null, null) }
            assertThrows(SecurityException::class.java) {
                moduleProvider.call("write", "dock", Bundle().apply { putString("value", "false") })
            }
            assertTrue(prefs.all.isEmpty())
        } finally {
            ShadowBinder.reset()
        }
    }

    @Test fun unknownKeysAndOutOfRangeValuesAreNotActivated() {
        prefs.edit().putBoolean("roaming", true).putStringSet("roaming_options", setOf("unknown", "purify_share"))
            .putInt("speed_percent", 175).apply()
        assertEquals(RoamingOptions(true, setOf(PURIFY_SHARE)), RoamingOptions.read(prefs))
        assertEquals(MAX_RULE_TEXT, keywordSet("A".repeat(MAX_RULE_TEXT + 100)).single().length)
        change(DEFAULT_PLAYBACK_SPEED.key, "true")
        assertThrows(IllegalArgumentException::class.java) { change(Options.SPEED, "175") }
        change(FEED_KEYWORDS.key, "true")
        assertThrows(IllegalArgumentException::class.java) { change(Options.TITLES, "a".repeat(MAX_RULE_TEXT + 1)) }
    }

    @Test fun retireOnlyOurShortcut() {
        val manager = context.getSystemService(ShortcutManager::class.java)!!
        fun shortcut(id: String) = ShortcutInfo.Builder(context, id).setShortLabel(id)
            .setIntent(Intent(Intent.ACTION_VIEW)).build()
        manager.addDynamicShortcuts(listOf(shortcut("redstar.redefinebili.settings"), shortcut("host")))
        retireSettingsShortcut(context)
        retireSettingsShortcut(context)
        assertEquals(listOf("host"), manager.dynamicShortcuts.map { it.id })
    }
}
