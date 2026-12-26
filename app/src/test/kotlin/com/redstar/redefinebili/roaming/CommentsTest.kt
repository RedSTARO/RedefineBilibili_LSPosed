package com.redstar.redefinebili.roaming

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class CommentsTest {
    // Minimal host doubles: no player, account, reply content, Android context or global formatter.
    private interface Events
    private interface Provider
    private class Video(val p: Boolean)
    private class Ugc(val d: List<Unit>, val a: Video?) : Provider
    private class Session(val d: Long)
    private class Service(val j: Provider?)
    private class Handler(val c: Service, val b: Session?) : Events
    private class Fragment(val R: Events?) {
        fun Hf(value: Boolean) { check(value) }
        fun Ff(value: Boolean) { check(value) }
    }

    private val host = mapOf(
        "com.bilibili.app.comment3.ui.CommentV3FragmentImpl" to Fragment::class.java,
        "com.bilibili.ship.theseus.united.page.comment.TheseusCommentService" to Service::class.java,
        "com.bilibili.ship.theseus.united.page.comment.TheseusCommentService\$TheseusCommentExternalHandler" to Handler::class.java,
        "com.bilibili.ship.theseus.united.page.comment.TheseusCommentService\$e" to Provider::class.java,
        "com.bilibili.ship.theseus.united.page.comment.TheseusCommentService\$e\$b" to Session::class.java,
        "com.bilibili.ship.theseus.ugc.UGCCommentProvider\$provideCommentData\$1" to Ugc::class.java,
        "cov" to Events::class.java,
        "x2a" to Video::class.java,
        "tso" to Base::class.java,
        "twz2" to Card::class.java,
        "com.bilibili.search2.api.SearchUpperItem" to Metrics::class.java,
    )

    private fun fragment(parts: Int, interactive: Boolean = false, duration: Long = 60) =
        Fragment(Handler(Service(Ugc(List(parts) { Unit }, Video(interactive))), Session(duration)))

    @Test fun timestampSetterRequiresTheMatchingExternalHandlerAndUgcArchive() {
        val renamed = host + mapOf("idw" to Events::class.java, "osa" to Video::class.java)
        val collision = renamed + ("osa" to Any::class.java)
        assertEquals("Ff", CommentTimeLinks(renamed::getValue).setter.name)
        assertEquals("Hf", CommentTimeLinks(collision::getValue).setter.name)
        assertEquals("Hf", CommentTimeLinks(host::getValue).setter.name)
    }

    @Test fun onlyExtendTheTwoKnownVideoShapesAndRespectTheSwitch() {
        val links = CommentTimeLinks(host::getValue)
        var enabled = true
        val hook = PresentationHook(links.setter, { enabled }, before = links::arguments)
        val args = listOf(false)
        fun changed(page: Fragment) = hook.call(page, args) { it?.toList() }
        assertEquals(listOf(true), changed(fragment(2)))
        assertEquals(listOf(true), changed(fragment(1, interactive = true)))
        assertNull(changed(fragment(1)))
        assertNull(links.arguments(fragment(2), listOf(true)))
        assertEquals(listOf(false), args)
        enabled = false
        assertNull(changed(fragment(2)))
    }

    @Test fun ambiguousOrUnrelatedCommentContextsAreNeverReconfigured() {
        val links = CommentTimeLinks(host::getValue)
        for (receiver in listOf(
            null, Any(), Fragment(null), Fragment(object : Events {}),
            Fragment(Handler(Service(object : Provider {}), Session(10))),
            Fragment(Handler(Service(Ugc(listOf(Unit, Unit), null)), Session(10))),
            Fragment(Handler(Service(null), null)), fragment(0), fragment(2, duration = 0),
            fragment(1, interactive = true, duration = -1),
        )) assertNull(links.arguments(receiver, listOf(false)))
        assertNull(links.arguments(fragment(2), listOf("false")))
        assertNull(links.arguments(fragment(2), emptyList()))
    }

    @Test fun expandOnlyMatchingPublicAbbreviationsWithoutReversingTheRounding() {
        assertEquals("12349", exactCommentCount("1.2万", 12_349))
        assertEquals("12349", exactCommentCount("1.23萬", 12_349))
        assertEquals("12894", exactCommentCount("1.3万", 12_894))
        assertEquals("108000001", exactCommentCount("1.1億", 108_000_001))
        assertEquals("10000", exactCommentCount("1万", 10_000))
        for (label in listOf("", "-", "99+", "约1.2万", "1.2万+", "1.2万赞", "001万", "1.2K", "12349")) {
            assertNull(label, exactCommentCount(label, 12_349))
        }
        for (bad in listOf(Long.MIN_VALUE, -1, 0, 9999, 123_490, Long.MAX_VALUE)) {
            assertNull(exactCommentCount("1.2万", bad))
        }
    }

    private open class Base(val data: Any?)
    private class Card(data: Any?) : Base(data) { fun q0() = "" }
    private class RenamedCard(data: Any?) : Base(data) { fun x0() = "" }
    private class Metrics(val fans: Int, val archives: Int)

    @Test fun renamedSearchCardExpandsOnlyTheVerifiedFormatter() {
        val renamed = host + mapOf("vo13" to RenamedCard::class.java, "rjp" to Base::class.java)
        val card = CommentCreatorCounts(renamed::getValue)
        assertEquals("x0", card.formatter.name)
        assertEquals("12349粉丝　15个视频", card.expand(RenamedCard(Metrics(12349, 15)), "1.2万粉丝　15个视频"))
        assertNull(card.expand(Card(Metrics(12349, 15)), "1.2万粉丝　15个视频"))
    }

    @Test fun preserveSearchCardWordingAndFullWidthSeparator() {
        val card = CommentCreatorCounts(host::getValue)
        assertEquals("12349粉丝　15个视频", card.expand(Card(Metrics(12349, 15)), "1.2万粉丝　15个视频"))
        assertEquals("42粉絲　10890個視頻", card.expand(Card(Metrics(42, 10890)), "42粉絲　1.1萬個視頻"))
        assertEquals("104321000粉丝　54321个视频", card.expand(Card(Metrics(104321000, 54321)), "1亿粉丝　5.4万个视频"))
    }

    @Test fun keepUnknownHiddenOrStaleCardDescriptionsIntact() {
        val card = CommentCreatorCounts(host::getValue)
        val holder = Card(Metrics(12349, 15))
        for (result in listOf(
            null, 0, "已隐藏", "1.2万粉丝", "12349粉丝　15个视频", "1.2万粉丝　16个视频",
            "简介：1.2万粉丝　15个视频", "1.2万粉丝　-个视频", "1.2万粉丝 15个视频",
        )) assertNull(card.expand(holder, result))
        for (bad in listOf(null, Base(Any()), Card(null), Card(Any()), Card(Metrics(-1, 15)))) {
            assertNull(card.expand(bad, "1.2万粉丝　15个视频"))
        }
    }

    @Test fun rejectFieldAndMethodSignatureDriftAtInstallation() {
        val wrong = host + ("x2a" to Any::class.java)
        assertThrows(IllegalArgumentException::class.java) { CommentTimeLinks(wrong::getValue) }
        val missing = host + ("twz2" to Base::class.java)
        assertThrows(NoSuchMethodException::class.java) { CommentCreatorCounts(missing::getValue) }
    }
}
