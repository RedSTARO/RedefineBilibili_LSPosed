package com.redstar.redefinebili.roaming

import com.redstar.redefinebili.roaming.Enhancement.*
import java.lang.reflect.Modifier

private const val PEGASUS = "com.bilibili.pegasus"
private val feedFlags = arrayOf(FEED_ADVERTISEMENT, FEED_BANNER, FEED_GAME, FEED_VERTICAL, FEED_BANGUMI, FEED_LIVE, FEED_KEYWORDS)

internal fun RoamingHooks.installFeed() {
    section("recommendations") {
        var banner: FeedBanner? = null
        section("recommendation banner") { banner = FeedBanner(::type) }
        val cards = FeedCards(::type, banner)
        fun rules(): FeedRules {
            val selected = feedFlags.filterTo(mutableSetOf(), ::enabled)
            return if (FEED_KEYWORDS in selected) FeedRules(selected, feedTitles(), feedAuthors()) else FeedRules(selected)
        }

        section("recommendation pages") {
            val callback = type("kotlin.jvm.functions.Function1")
            val ctor = type("d2g0").getDeclaredConstructor(List::class.java, callback, callback, Boolean::class.java)
            val pages = FeedPages(::type, cards)
            before(ctor, *feedFlags) { _, args -> pages.replace(args, rules()) }
        }
        // SupplementCompleteAction: let the host calculate all placeholder positions and notifications.
        section("recommendation supplements") {
            val insert = type("yoq2").getDeclaredMethod("b", List::class.java, List::class.java, Set::class.java)
            require(Modifier.isStatic(insert.modifiers) && insert.returnType == type("af12"))
            before(insert, *feedFlags) { _, args ->
                val page = args[1] as? List<*> ?: return@before null
                val kept = cards.filtered(page, rules()) ?: return@before null
                arrayOf(args[0], kept, args[2])
            }
        }
    }

    section("dynamic tabs") {
        val fragment = type("com.bilibili.bplus.following.home.ui.exhibition.ExhibitionFragment")
        val tabs = FeedTabs(type("uui0"))
        // Cached/initial pages and subsequent mode changes. The second list holds screen filters.
        for (name in listOf("Df", "zf")) section("dynamic tabs $name") {
            val render = fragment.getDeclaredMethod(name, List::class.java, List::class.java)
            require(!Modifier.isStatic(render.modifiers) && render.returnType == Void.TYPE)
            before(render, PURIFY_CITY, PURIFY_CAMPUS) { _, args ->
                tabs.replace(args, enabled(PURIFY_CITY), enabled(PURIFY_CAMPUS))
            }
        }
    }
}

private fun Class<*>.feedGetter(name: String, result: Class<*> = String::class.java) = getDeclaredMethod(name).apply {
    require(!Modifier.isStatic(modifiers) && returnType == result)
    isAccessible = true
}

internal class FeedTabs(private val tab: Class<*>) {
    private val city = tab.feedGetter("getCityId", Long::class.java)
    private val anchor = tab.feedGetter("getAnchor")

    fun replace(args: List<Any?>, hideCity: Boolean, hideCampus: Boolean): Array<Any?>? {
        val original = args[0] as? List<*> ?: return null
        val kept = original.filterNot {
            if (!tab.isInstance(it)) return null
            (hideCity && city.invoke(it) != 0L) || (hideCampus && anchor.invoke(it) == "campus")
        }
        if (kept.isEmpty() || kept.size == original.size) return null
        return arrayOf(kept, args[1])
    }
}

/** 9.24 FeedState. Only replace an identified refresh or append, not an arbitrary RecyclerView update. */
internal class FeedPages(type: (String) -> Class<*>, private val cards: FeedCards) {
    private val refresh = type("b2g0")
    private val append = type("z702")
    private val added = append.getDeclaredField("c").apply {
        require(this.type == Int::class.java && !Modifier.isStatic(modifiers))
        isAccessible = true
    }
    private val extra = type("$PEGASUS.PegasusHolderData").feedGetter("getExtra", type("$PEGASUS.HolderExtra"))
    private val flush = extra.returnType.feedGetter("getFlushId", Long::class.java)

    fun replace(args: List<Any?>, rules: FeedRules): Array<Any?>? {
        val all = args[0] as? List<*> ?: return null
        if (all.isEmpty() || args[3] != false) return null
        val update = args[1]
        val scroll = args[2]
        val first = when {
            update == null && refresh.isInstance(scroll) -> 0
            append.isInstance(update) && scroll == null -> {
                val count = added.getInt(update)
                if (count !in 1..all.size) return null
                all.size - count
            }
            else -> return null
        }
        // lb02.d gives the incoming batch one flushId. A refresh can retain older batches after it.
        fun id(index: Int) = flush.invoke(extra.invoke(all[index])) as Long
        val batch = id(first)
        if (batch == 0L || (first > 0 && id(first - 1) == batch)) return null
        var end = first + 1
        while (end < all.size && id(end) == batch) end++
        if (update != null && end != all.size) return null
        val kept = cards.filtered(all.subList(first, end), rules) ?: return null
        val result = ArrayList<Any?>(all.size)
        result.addAll(all.subList(0, first))
        result.addAll(kept)
        result.addAll(all.subList(end, all.size))
        // z702 captures the old insert count. Null selects PegasusFragment's own DiffUtil(old, new).
        return arrayOf(result, null, scroll, args[3])
    }
}

internal class FeedRules(
    val selected: Set<Enhancement>,
    val titles: Set<String> = emptySet(),
    val authors: Set<String> = emptySet(),
) {
    // Match whole wire values: e.g. "history" isn't a story, and "download" isn't an ad.
    fun hide(value: Any?): Boolean = when (value) {
        "ad", "cm", "special_s", "ad_av", "av_ad", "ad_ugc", "ad_inline", "ad_inline_av",
        "cm_single_v1", "cm_v2", "cm_single_v7", "cm_double_v7", "cm_single_v9", "cm_double_v9" -> FEED_ADVERTISEMENT in selected
        "ad_inline_live" -> FEED_ADVERTISEMENT in selected || FEED_LIVE in selected
        "banner", "banner_v8", "banner_single_v8", "overseas_banner_v1", "overseas_banner_single_v1" -> FEED_BANNER in selected
        "game", "game_tunnel", "game_center", "cloud_game" -> FEED_GAME in selected
        "vertical", "vertical_av", "ai_story", "story", "story_item" -> FEED_VERTICAL in selected
        "vertical_pgc" -> FEED_VERTICAL in selected || FEED_BANGUMI in selected
        "bangumi", "bangumi_rcmd", "pgc", "inline_pgc", "ogv", "ogv_small_cover" -> FEED_BANGUMI in selected
        "live", "inline_live" -> FEED_LIVE in selected
        else -> false
    }
}

internal class FeedCards(type: (String) -> Class<*>, private val banner: FeedBanner?) {
    private val card = type("$PEGASUS.data.base.BasePegasusData")
    private val biz = card.feedGetter("getBizType", type("$PEGASUS.BizType"))
    private val kind = card.feedGetter("getCardType")
    private val target = card.feedGetter("getCardGoto")
    private val route = card.feedGetter("getGoTo")
    private val title = card.feedGetter("getTitle")
    private val args = card.feedGetter("getArgs", type("$PEGASUS.data.component.ArgsData"))
    private val up = args.returnType.feedGetter("getUpName")

    /** Null leaves the entire page unchanged, including a page that would have only placeholders. */
    fun filtered(page: List<*>, rules: FeedRules): List<Any?>? {
        val result = ArrayList<Any?>(page.size)
        val ads = FEED_ADVERTISEMENT in rules.selected
        var visible = false
        var changed = false
        for (item in page) {
            if (item == null || !card.isInstance(item)) {
                result.add(item)
                continue
            }
            val token = kind.invoke(item)
            if (token == "footer_empty" || token == "footer_loading") return null
            if ((ads && (biz.invoke(item) as? Enum<*>)?.name == "AD") ||
                rules.hide(token) || rules.hide(target.invoke(item)) || rules.hide(route.invoke(item)) ||
                (FEED_KEYWORDS in rules.selected && matches(item, rules))
            ) continue
            val kept = if (ads && banner != null) banner.withoutAds(item) else item
            if (kept == null) continue
            if (kept !== item) changed = true
            visible = true
            result.add(kept)
        }
        return result.takeIf { visible && (changed || result.size != page.size) }
    }

    private fun matches(item: Any, rules: FeedRules): Boolean {
        fun contains(text: Any?, words: Set<String>) = text is String && words.any { it.isNotBlank() && text.contains(it) }
        if (rules.titles.isNotEmpty() && contains(title.invoke(item), rules.titles)) return true
        if (rules.authors.isEmpty()) return false
        val data = args.invoke(item) ?: return false
        return contains(up.invoke(data), rules.authors)
    }
}

/** BannerV8Data: keep the original children and selected index untouched, including in the cache. */
internal class FeedBanner(type: (String) -> Class<*>) {
    private val adTypes = setOf("ad", "ad_inline", "ad_inline_live", "ad_inline_av", "ad_compose")
    private val banner = type("gje")
    private val entry = type("ede")
    private val children = banner.feedGetter("k", List::class.java)
    private val kind = entry.feedGetter("getType")
    private val cardType = banner.feedGetter("getCardType")
    private val extra = banner.feedGetter("getExtra", type("$PEGASUS.HolderExtra"))
    private val copy = banner.getDeclaredMethod("h", banner, String::class.java, extra.returnType, List::class.java, Int::class.java).apply {
        require(Modifier.isStatic(modifiers) && returnType == banner)
        isAccessible = true
    }

    fun withoutAds(item: Any): Any? {
        if (!banner.isInstance(item)) return item
        val original = children.invoke(item) as? List<*> ?: return item
        val kept = original.filterNot {
            if (!entry.isInstance(it)) return item
            kind.invoke(it) in adTypes
        }
        if (kept.size == original.size) return item
        if (kept.isEmpty()) return null
        // The 9.24 banner copy helper takes cardType, HolderExtra and children with this default mask.
        return copy.invoke(null, item, cardType.invoke(item), extra.invoke(item), kept, 201326589) ?: item
    }
}
