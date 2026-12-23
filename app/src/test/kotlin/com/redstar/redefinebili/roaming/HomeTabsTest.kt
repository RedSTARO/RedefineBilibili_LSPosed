package com.redstar.redefinebili.roaming

import org.junit.Assert.*
import org.junit.Test

class HomeTabsTest {
    private fun tab(id: String, path: String, selected: Boolean = false, action: Boolean = false) =
        HomeTab(Any(), id, "bilibili://$path", selected, action)

    private val home = tab("200", "main/home")
    private val following = tab("202", "following/home")
    private val publish = tab("606", "uper/center_plus?relation_from=center_plus&tab_index=2", action = true)
    private val mall = tab("203", "mall/home")
    private val mine = tab("204", "user_center/mine")
    private val stock = listOf(home, following, publish, mall, mine)

    @Test fun bottomKeepsOriginalObjectsOrderAndCurrentPageWithoutInventingADrawer() {
        val kept = bottomTabs(stock, null)
        assertEquals(listOf(home, following, mine), kept)
        assertSame(stock.last().original, kept.last().original)
        assertSame(kept, bottomTabs(kept, home))
        assertEquals(listOf(home, following, mall, mine), bottomTabs(stock, tab("older", "mall/home")))
        assertEquals(5, stock.size)
    }

    @Test fun remoteRoutesKeepReferenceIdsWithoutTreatingThemAsAnOrdering() {
        val alternate = tab("42", "following/home_bottom_tab_activity_tab/200?x=2")
        val saved = tab("3608", "mall/homepage")
        val saved2 = tab("420", "other/page")
        val saved3 = tab("2877", "user_center/mine/v2")
        val remote = listOf(home, alternate, saved2, publish, saved, saved3)
        assertEquals(listOf(home, alternate, saved2, saved, saved3), bottomTabs(remote, home))
    }

    @Test fun incompatibleOrUnresolvedRowsAndOffCenterActionsAreLeftAlone() {
        val retainedAction = tab("420", "uper/center_plus", action = true)
        for (invalid in listOf(stock.drop(1), stock.dropLast(1), stock - following, stock + mine,
            stock + HomeTab(Any(), "333", ""), listOf(home, following, retainedAction, mall, mine))) {
            assertSame(invalid, bottomTabs(invalid, null))
        }
        assertSame(stock, bottomTabs(stock, tab("203", "mall/home?different=1")))
    }

    private val promo = tab("24", "pegasus/promo", selected = true)
    private val live = tab("20", "live/home")
    private val hot = tab("27", "pegasus/hottopic?from=home")
    private val anime = tab("30", "pgc/home")
    private val cinema = tab("13", "pgc/home?home_flow_type=2")
    private val other = tab("889", "following/home_activity_tab/163541")
    private val pages = listOf(live, promo, hot)

    @Test fun onlyUnselectedExtraPagesAreRemovedAndNoStockPagesAreNeeded() {
        val regional = tab("70", "following/home_activity_tab/6544")
        val extra = tab("96", "following/home_activity_tab/95636")
        val source = listOf(extra, live, promo, hot, regional, other, tab("92", "campus/home_tab"))
        assertEquals(pages + regional + other, topTabs(source, other.id, true, false, false) { error("unused") })
        val custom = listOf(live, tab("24", "pegasus/promo"), tab("999", "cny/home/na", true), other)
        assertEquals(custom.dropLast(1), topTabs(custom, null, true, false, false) { error("unused") })
    }

    @Test fun independentOptionsUseOnlyRealHostPagesAndDoNotDuplicate() {
        val stockPages = pages + anime + cinema
        val source = pages + other
        assertSame(source, topTabs(source, null, false, false, false) { error("unused") })
        assertEquals(source + anime, topTabs(source, null, false, true, false) { stockPages })
        assertEquals(source + cinema, topTabs(source, null, false, false, true) { stockPages })
        val actual = topTabs(source, null, true, true, true) { stockPages }
        assertEquals(stockPages, actual)
        assertSame(actual, topTabs(actual, null, true, true, true) { error("unused") })
        for (route in listOf("pgc/cinema-tab", "pgc/cinema_v2", "pgc/home?x=y&home_flow_type=2#anchor")) {
            val newer = pages + tab("8", "pgc/bangumi_v2") + tab("9", route)
            assertSame(newer, topTabs(newer, null, true, true, true) { error("unused") })
        }
    }

    @Test fun malformedLayoutsDoNotAcquireNewRoutesOrLoseTheDefault() {
        for (source in listOf(emptyList(), listOf(live, hot), listOf(promo, other), pages + promo,
            pages + tab("21", "event/landing", true), pages + HomeTab(Any(), "8", ""))) {
            assertSame(source, topTabs(source, null, true, true, true) { error("unused") })
        }
        val noSelection = listOf(live, other, tab("24", "pegasus/promo"))
        assertSame(noSelection, topTabs(noSelection, null, true, false, false) { error("unused") })
        assertSame(pages, topTabs(pages, "missing", true, true, true) { error("unused") })
        assertSame(pages, topTabs(pages, null, false, true, true) { listOf(tab("30", "other")) })
    }

    @Test fun gameMenuRequiresTheExactActionNotTextInAQueryOrSimilarDestinations() {
        assertTrue(isGameMenu("action://game_center/home/menu?scene=main"))
        assertTrue(isGameMenu("bilibili://game_center/home"))
        assertFalse(isGameMenu("action://link/home/menu?from=bilibili://game_center/home"))
        assertFalse(isGameMenu("action://game_center/home/menu2"))
        assertFalse(isGameMenu(null))
    }
}
