package com.redstar.redefinebili.roaming

import com.redstar.redefinebili.roaming.Enhancement.*
import org.junit.Assert.*
import org.junit.Test

class FeedTest {
    private enum class Biz { AD, PEGASUS }
    private class Args(val upName: String?)
    private class Extra(val flushId: Long)
    private interface Holder { val extra: Extra }
    private open class Card(
        open val cardType: String? = "small_cover_v10",
        val cardGoto: String? = null,
        val goTo: String? = null,
        val bizType: Biz = Biz.PEGASUS,
        val title: String? = null,
        val args: Args? = null,
        override val extra: Extra = Extra(1),
    ) : Holder
    private class Child(val type: String)
    private class BannerHolder(val r: Banner)
    private object TopView {
        @JvmStatic fun fromChild(child: Child, type: String, enabled: Boolean) =
            Banner(if (enabled) listOf(child) else emptyList<Child>(), type)
    }
    private class Banner(
        private val items: List<*>,
        override val cardType: String = "banner_v8",
        override val extra: Extra = Extra(1),
    ) : Card(cardType, extra = extra) {
        fun k() = items
        companion object {
            @JvmStatic fun h(source: Banner, kind: String, extra: Extra, items: List<*>, mask: Int): Banner {
                assertSame(source.extra, extra)
                assertEquals(201326589, mask)
                return Banner(items, kind, extra)
            }
        }
    }
    private class Append(val c: Int)
    private class Scroll
    private class MergedScroll(val a: Int)
    private class Tab(val cityId: Long = 0, val anchor: String? = null)

    private fun resolve(name: String): Class<*> = when (name) {
        "com.bilibili.pegasus.PegasusHolderData" -> Holder::class.java
        "com.bilibili.pegasus.HolderExtra" -> Extra::class.java
        "com.bilibili.pegasus.BizType" -> Biz::class.java
        "com.bilibili.pegasus.data.base.BasePegasusData" -> Card::class.java
        "com.bilibili.pegasus.data.component.ArgsData" -> Args::class.java
        "com.bilibili.pegasus.holders.bannerv8.BannerV8Holder" -> BannerHolder::class.java
        "com.bilibili.pegasus.components.topview.a" -> TopView::class.java
        else -> error(name)
    }

    private val cards = FeedCards(::resolve, FeedBanner(::resolve))
    private val pages = FeedPages(::resolve, cards, Scroll::class.java, Append::class.java, merged = false)
    private val ads = FeedRules(setOf(FEED_ADVERTISEMENT))
    private val ad = Card(bizType = Biz.AD)
    private val video = Card(goTo = "av")

    @Test fun filtersExactTypesAndTargetsButNotSimilarWords() {
        val cases = mapOf(
            FEED_ADVERTISEMENT to "cm_double_v9", FEED_VERTICAL to "ai_story", FEED_GAME to "game_tunnel",
            FEED_BANGUMI to "ogv_small_cover", FEED_BANNER to "banner_single_v8", FEED_LIVE to "inline_live",
        )
        for ((option, value) in cases) {
            val page = listOf(Card(value), Card(cardGoto = value), Card(goTo = value), video)
            assertEquals(listOf(video), cards.filtered(page, FeedRules(setOf(option))))
            assertNull(cards.filtered(page, FeedRules(cases.keys - option)))
        }
        for (option in listOf(FEED_BANGUMI, FEED_VERTICAL)) assertTrue(FeedRules(setOf(option)).hide("vertical_pgc"))
        val all = FeedRules(cases.keys)
        for (name in listOf(null, "history", "read", "download", "gameplay", "delivery", "small_cover_v9")) {
            assertFalse(all.hide(name))
        }
    }

    @Test fun matchesOnlyEnabledLiteralTitleOrAuthorSubstrings() {
        val rules = FeedRules(setOf(FEED_KEYWORDS), setOf("a.*", " "), setOf("画师"))
        val keep = Card(title = "a video by 画师", args = Args("a.*"))
        val page = listOf(keep, Card(title = "a.* b"), Card(args = Args("小画师一号")), video)
        assertEquals(listOf(keep, video), cards.filtered(page, rules))
        assertNull(cards.filtered(page, FeedRules(setOf(FEED_GAME), rules.titles, rules.authors)))
    }

    @Test fun mixedBannerUsesDetachedCopyAndKeepsUnrecognizedChildren() {
        val child = Child("inline_live")
        val other = Child("unknown")
        val source = Banner(listOf(Child("ad_inline_av"), child, Child("ad_compose"), other))
        val copy = cards.filtered(listOf(source), ads)!!.single() as Banner
        assertNotSame(source, copy)
        assertEquals(listOf(child, other), copy.k())
        assertEquals(4, source.k().size)
        assertEquals(listOf(video), cards.filtered(listOf(Banner(listOf(Child("ad"))), video), ads))
        assertEquals(listOf(video), cards.filtered(listOf(source, video), FeedRules(setOf(FEED_BANNER))))
        assertNull(cards.filtered(listOf(Banner(listOf(Child("ad"), null))), ads))
    }

    @Test fun noChangeOrNoRemainingContentPassesThrough() {
        val placeholder = object : Holder { override val extra = Extra(1) }
        assertNull(cards.filtered(emptyList<Any>(), ads))
        assertNull(cards.filtered(listOf(video), ads))
        assertNull(cards.filtered(listOf(ad, placeholder, null), ads))
        assertNull(cards.filtered(listOf(ad, Card("footer_empty"), video), ads))
        assertEquals(listOf(placeholder, video), cards.filtered(listOf(placeholder, ad, video), ads))
    }

    @Test fun refreshPreservesOlderFlushAndScrollAction() {
        val old = Card(bizType = Biz.AD, extra = Extra(20))
        val scroll = Scroll()
        val all = listOf(ad, video, old)
        val filtered = pages.replace(listOf(all, null, scroll, false), ads)!!
        assertEquals(listOf(video, old), filtered[0])
        assertSame(scroll, filtered[2])
        assertEquals(listOf(ad, video, old), all)
        assertNull(pages.replace(listOf(listOf(ad, old), null, scroll, false), ads))
    }

    @Test fun mergedCallbackOnlyAcceptsTheFeedRefreshBranch() {
        val merged = FeedPages(::resolve, cards, MergedScroll::class.java, Append::class.java, merged = true)
        val batch = listOf(ad, video)
        fun apply(tag: Int) = merged.replace(listOf(batch, null, MergedScroll(tag), false), ads)
        assertEquals(listOf(video), apply(0)!![0])
        assertNull(apply(1))
        assertNull(apply(7))
    }

    @Test fun appendUsesHostDiffOnlyWhenBatchAndCountAgree() {
        val old = Card(bizType = Biz.AD, extra = Extra(20))
        val all = listOf(old, ad, video)
        val filtered = pages.replace(listOf(all, Append(2), null, false), ads)!!
        assertEquals(listOf(old, video), filtered[0])
        assertNull(filtered[1])
        for (action in listOf(null, Any(), Append(-1), Append(1), Append(3), Append(4))) {
            assertNull(pages.replace(listOf(all, action, null, false), ads))
        }
        assertNull(pages.replace(listOf(all, Append(2), Scroll(), false), ads))
        assertNull(pages.replace(listOf(listOf(old, ad), Append(1), null, false), ads))
        assertNull(pages.replace(listOf(all, Append(2), null, true), ads))
    }

    @Test fun dynamicTabsAreIndependentAndScreenFiltersAreUnchanged() {
        val city = Tab(-1)
        val campus = Tab(anchor = "campus")
        val keep = Tab(anchor = "campus_other")
        val original = listOf(city, keep, campus)
        val screens = listOf(city)
        val args = listOf(original, screens)
        val tabs = FeedTabs(Tab::class.java)
        assertNull(tabs.replace(args, false, false))
        assertEquals(listOf(keep, campus), tabs.replace(args, true, false)!![0])
        assertEquals(listOf(city, keep), tabs.replace(args, false, true)!![0])
        val both = tabs.replace(args, true, true)!!
        assertEquals(listOf(keep), both[0])
        assertSame(screens, both[1])
        assertEquals(3, original.size)
        assertNull(tabs.replace(listOf(listOf(city, campus), screens), true, true))
        assertNull(tabs.replace(listOf(listOf(city, Any(), keep), screens), true, true))
    }
}
