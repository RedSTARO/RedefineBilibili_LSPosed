package com.redstar.redefinebili.roaming

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class PlaybackHooksTest {
    private val key = "player_key_video_speed"
    private val defaults = listOf(1f, key, Float::class)

    @Test fun speedReplacesOnlyTheMissingValueFallback() {
        for (rate in listOf(0.75f, 1.25f, 1.5f, 2f)) {
            val args = checkNotNull(playbackSpeedArgs(defaults, Float::class, rate))
            assertEquals(rate, args[0])
            assertSame(key, args[1])
            assertSame(defaults[2], args[2])
            // q132.k checks its own map before falling back to the first argument.
            fun read(saved: Float?) = saved ?: args[0]
            assertEquals(rate, read(null))
            assertEquals(1f, read(1f))
            assertEquals(0.5f, read(0.5f))
        }
        assertEquals(1f, defaults.first())
    }

    @Test fun speedRequiresTheExactKeyTypeDefaultAndARegularHostRate() {
        for (rate in listOf(0f, -1f, 1f, 1.75f, 3f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertNull(playbackSpeedArgs(defaults, Float::class, rate))
        }
        for (args in listOf(
            emptyList(), defaults.take(2), defaults + false, listOf(1, key, Float::class),
            listOf(1.5f, key, Float::class), listOf(1f, "${key}_hold", Float::class),
            listOf(1f, key, null), listOf(1f, key, Int::class),
        )) assertNull(playbackSpeedArgs(args, Float::class, 1.25f))
    }

    interface Preference
    object Auto : Preference
    class Specific(@JvmField val a: Tier) : Preference
    data class Tier(@JvmField val a: Int)
    class Media(private val tiers: List<Tier>) { fun a() = tiers }
    class Item(@JvmField val a: Media)
    enum class Business { UGC, OGV }
    object Fast
    object Detail
    class Start(@JvmField val d: Any = Fast, @JvmField val e: Business = Business.UGC)
    class Screen(private val half: Boolean) { fun f() = this; fun c() = half }
    class Player(private val preference: Preference) {
        fun x() = preference
        fun f() = Tier(16)
    }
    class Strategy(
        @JvmField val b: Player = Player(Specific(Tier(64))),
        @JvmField val e: Start = Start(),
        @JvmField val f: Screen = Screen(true),
        @JvmField val h: Any = Detail,
    ) {
        @Suppress("UNUSED_PARAMETER")
        fun renamedPrepare(item: Item, preference: Preference, explicit: Boolean) = item
        fun unrelated(item: Item, preference: Preference, count: Int) = item
    }
    object ManualSettings {
        @JvmStatic fun isQualityAutoSwitch() = false
        @JvmStatic fun getDefaultQuality() = 64
    }
    object AutoSettings {
        @JvmStatic fun isQualityAutoSwitch() = true
        @JvmStatic fun getDefaultQuality() = 64
    }
    object SpecialSettings {
        @JvmStatic fun isQualityAutoSwitch() = false
        @JvmStatic fun getDefaultQuality() = 126
    }

    private fun adapter(settings: Class<*> = ManualSettings::class.java) = PlaybackQuality { name ->
        when (name) {
            "com.bilibili.ship.theseus2.united.page.videoquality.QualityStrategyService" -> Strategy::class.java
            "com.bilibili.ship.theseus2.united.page.videoquality.DetailQualityStrategyProfile" -> Detail::class.java
            "${Any::class.java.name}\$b" -> Fast::class.java
            "${Preference::class.java.name}\$a" -> Auto::class.java
            "${Preference::class.java.name}\$b" -> Specific::class.java
            "com.bilibili.playerbizcommon.utils.PlayerSettingHelper" -> settings
            else -> error(name)
        }
    }

    private val item = Item(Media(listOf(Tier(32), Tier(64), Tier(80))))
    private val fastStart = listOf(item, Auto, false)

    @Test fun qualityReusesSavedObjectAndLeavesRangeEnforcementToHost() {
        assertEquals("renamedPrepare", adapter().prepare.name)
        val selection = Specific(Tier(64))
        val replacement = checkNotNull(adapter().followSelected(Strategy(Player(selection)), fastStart))
        assertSame(item, replacement[0])
        assertSame(selection, replacement[1])
        assertEquals(false, replacement[2])
        assertSame(Auto, fastStart[1])
    }

    @Test fun qualityNeverChangesExplicitOrAutomaticChoicesOrOtherScreens() {
        val quality = adapter()
        for (strategy in listOf(
            Strategy(Player(Auto)), Strategy(Player(Specific(Tier(80)))), Strategy(f = Screen(false)),
            Strategy(e = Start(Any())), Strategy(e = Start(e = Business.OGV)), Strategy(h = Any()),
        )) assertNull(quality.followSelected(strategy, fastStart))
        assertNull(adapter(AutoSettings::class.java).followSelected(Strategy(), fastStart))
        for (args in listOf(
            emptyList(), listOf(item, Auto, true), listOf(item, Specific(Tier(32)), false),
            listOf(Item(Media(listOf(Tier(32), Tier(80)))), Auto, false), listOf(null, Auto, false),
        )) assertNull(quality.followSelected(Strategy(), args))
    }

    @Test fun specialTiersAreIgnoredEvenIfSavedAndOffered() {
        val special = Tier(126)
        val strategy = Strategy(Player(Specific(special)))
        val args = listOf(Item(Media(listOf(Tier(64), special))), Auto, false)
        assertNull(adapter(SpecialSettings::class.java).followSelected(strategy, args))
    }
}
