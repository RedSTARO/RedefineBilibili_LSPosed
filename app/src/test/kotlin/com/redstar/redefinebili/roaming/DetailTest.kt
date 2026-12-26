package com.redstar.redefinebili.roaming

import com.redstar.redefinebili.roaming.Enhancement.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class DetailTest {
    private interface Page
    private object Intro : Page
    private object Comment : Page
    private object Activity : Page
    private object Episodes : Page
    private class Cell(val kind: String, val text: String = "")

    private fun tabs(pages: List<*>) = detailTabArgs(
        listOf(pages, "bg", null), Page::class.java, Intro::class.java, Activity::class.java,
    )?.toList()

    @Test fun activityTabNeverReplacesIntroCommentsOrEpisodeSelection() {
        val source = listOf(Activity, Intro, Episodes, Comment)
        assertEquals(listOf(listOf(Intro, Episodes, Comment), "bg", null), tabs(source))
        assertSame(Activity, source.first())
        assertNull(tabs(listOf(Activity)))
        assertNull(tabs(listOf(Comment, Activity)))
        assertNull(tabs(listOf(Intro, Activity, "unexpected")))
        assertNull(tabs(listOf(Intro, Comment)))
    }

    @Test fun filterActivityByCellTypeOnlyAndKeepRefreshAndPresenceFlags() {
        val activity = Cell("intl_activity")
        val music = Cell("bgm", "intl_activity")
        val other = Cell("intl_activity_extra")
        val cells = listOf(activity, music, other)
        fun labels(args: List<Any?>, index: Int) = detailLabelArgs(args, index, Cell::class.java) {
            (it as Cell).kind
        }?.toList()
        assertEquals(listOf(listOf(music, other), true), labels(listOf(cells, true), 0))
        assertEquals(listOf(3, listOf(music, other), false), labels(listOf(3, cells, false), 1))
        assertEquals(listOf(emptyList<Cell>(), true), labels(listOf(listOf(activity), true), 0))
        assertNull(labels(listOf(listOf(activity, null), true), 0))
        assertNull(labels(listOf(1, null, true), 1))
        assertSame(activity, cells.first())
    }

    @Test fun composeRowsRequireMatchingModuleAndPayload() {
        val kind = "com.bapis.bilibili.app.viewunite.common.KModuleType\$"
        val ship = "com.bilibili.ship.theseus2"
        val page = "$ship.united.page"
        val live = "$page.intro.module.liveorder.g"
        val renamed = "$page.intro.module.liveorder.f"
        fun option(tag: String, model: String?) = detailModuleOption(kind + tag, model, live)
        assertEquals(BLOCK_LIVE_ORDER, option("LIVE_ORDER", live))
        assertEquals(BLOCK_LIVE_ORDER, detailModuleOption(kind + "LIVE_ORDER", renamed, renamed))
        assertNull(detailModuleOption(kind + "LIVE_ORDER", live, renamed))
        assertEquals(BLOCK_FAN_GUIDE, option("COVENANTER", "$ship.ugc.intro.upguardian.a"))
        assertEquals(BLOCK_FAN_GUIDE, option("FOLLOW_LAYER", "$page.view.f\$j"))
        assertEquals(BLOCK_BANGUMI_PAGE_ADS, option("ACTIVITY_ENTRANCE", "$page.view.f\$c"))
        assertNull(option("LIVE_ORDER", "$page.intro.module.liveorder.h"))
        assertNull(option("OGV_LIVE_RESERVE", live))
        assertNull(option("FOLLOW_LAYER", live))
        assertNull(option("UNKNOWN", null))
    }

    @Test fun legacyBindingsAreExactAndSwitchesRemainIndependent() {
        val ship = "com.bilibili.ship.theseus"
        val order = "$ship.united.page.intro.module.liveorder.DetailReserveService\$create\$4"
        val guide = "$ship.ogv.intro.followup.OgvGuideOfFollowUpperService\$create\$1"
        val guardian = "$ship.ugc.intro.upguardian.UpGuardianService\$create\$1"
        val promotion = "$ship.ogv.intro.activityentrance.OgvActivityEntranceUIComponentService\$create\$2"
        val source = listOf("player", order, guide, guardian, promotion, "footer")
        fun rows(flag: Enhancement) = detailList(source, String::class.java) { detailBindingOption(it as String) == flag }
        assertEquals(listOf("player", guide, guardian, promotion, "footer"), rows(BLOCK_LIVE_ORDER))
        assertEquals(listOf("player", order, promotion, "footer"), rows(BLOCK_FAN_GUIDE))
        assertEquals(listOf("player", order, guide, guardian, "footer"), rows(BLOCK_BANGUMI_PAGE_ADS))
        assertNull(rows(BLOCK_ACTIVITY_TAB))
        assertNull(detailBindingOption("$guide\$1"))
        assertNull(detailBindingOption(null))
    }

    @Test fun dedicatedAdListsCanBeEmptiedWithoutMutatingSource() {
        val ad = Cell("ad")
        val source = listOf(ad)
        assertEquals(emptyList<Any>(), detailList(source, Cell::class.java, allowEmpty = true) { true })
        assertSame(ad, source.single())
        assertNull(detailList(source, Cell::class.java) { true })
        assertNull(detailList(listOf(ad, Any()), Cell::class.java, allowEmpty = true) { true })
        assertNull(detailList(null, Cell::class.java, allowEmpty = true) { true })
    }

    @Test fun feedbackChangesOnlyShowFlagInEitherConstructor() {
        val info = Any()
        assertEquals(listOf(false, info, 2), detailFeedbackArgs(listOf(true, info, 2), 0)?.toList())
        assertEquals(listOf(3, false, info), detailFeedbackArgs(listOf(3, true, info), 1)?.toList())
        assertNull(detailFeedbackArgs(listOf(false, info, 2), 0))
        assertNull(detailFeedbackArgs(listOf(3, "true", info), 1))
        assertNull(detailFeedbackArgs(emptyList(), 1))
    }
}
