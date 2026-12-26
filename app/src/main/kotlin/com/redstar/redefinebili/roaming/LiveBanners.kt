package com.redstar.redefinebili.roaming

import com.redstar.redefinebili.roaming.Enhancement.HIDE_LIVE_BANNER
import java.lang.reflect.Modifier
import java.lang.reflect.ParameterizedType

private const val LIVE = "com.bilibili.bililive"
private const val HOME = "$LIVE.extension.api.home"
private const val BEANS = "$LIVE.videoliveplayer.net.beans"

internal fun RoamingHooks.installLive() {
    section("live home static carousel") {
        val home = LiveHomeBanners(::type)
        for (name in listOf("setPageItems", "appendPageItems")) section("live home $name") {
            before(home.submit(name), HIDE_LIVE_BANNER, transform = home::replace)
        }
    }
    section("live room normal carousel") {
        val room = LiveRoomBanners(::type)
        before(room.update, HIDE_LIVE_BANNER, transform = room::replace)
    }
}

private fun Class<*>.liveMethod(name: String, result: Class<*>, vararg args: Class<*>) =
    getDeclaredMethod(name, *args).apply {
        require(returnType == result && !Modifier.isStatic(modifiers))
    }

private fun Class<*>.liveField(name: String, expected: Class<*>) = getDeclaredField(name).apply {
    require(type == expected && !Modifier.isStatic(modifiers))
}

/** LiveHomeFragment submits the assembled module list to its own SKAutoPageAdapter subclass. */
internal class LiveHomeBanners(type: (String) -> Class<*>) {
    private val pages = type("$LIVE.infra.skadapterext.SKAutoPageAdapter")
    private val screen = "$LIVE.biz.livehome.indexfeed.ui.live.home"
    private val adapter = type("$screen.LiveHomeFragment").declaredFields.single {
        !Modifier.isStatic(it.modifiers) && it.type.superclass == pages
    }.type
    private val module = type("$HOME.BiliLiveHomePage\$ModuleUnit")
    private val banner = type("$HOME.BiliLiveHomePage\$b")
    private val card = type("$HOME.BiliLiveHomePage\$Card")
    private val image = type("$HOME.data.LiveStaticData")
    private val cards = module.liveMethod("getCardList", List::class.java)
    private val top = module.liveMethod("getTopView", card)
    private val video = card.liveMethod("getInlineLive", type("$HOME.data.LiveBannerVideoData"))
    private val static = card.liveMethod("getStaticImage", image)
    private val pic = image.liveMethod("getPic", String::class.java)

    init {
        require(banner.superclass == module)
        // SKViewHolderFactory itself uses this generic parameter to register its item type.
        val factory = type("$screen.banner.LiveBannerV2ViewHolder\$a").genericSuperclass as ParameterizedType
        require(factory.actualTypeArguments.singleOrNull() == banner)
    }

    fun submit(name: String) = pages.liveMethod(name, Void.TYPE, List::class.java, Boolean::class.java)

    fun replace(receiver: Any?, args: List<Any?>): Array<Any?>? {
        if (receiver?.javaClass != adapter || args.size != 2 || args[1] !is Boolean) return null
        val items = args[0] as? List<*> ?: return null
        val kept = items.filterNot { isStaticBanner(it ?: return null) }
        if (kept.isEmpty() || kept.size == items.size) return null
        return arrayOf(kept, args[1])
    }

    // Never edit a carousel's children or selected position, especially for mixed inline playback.
    private fun isStaticBanner(item: Any): Boolean {
        if (item.javaClass != banner || top.invoke(item) != null) return false
        val slides = cards.invoke(item) as? List<*> ?: return false
        return slides.isNotEmpty() && slides.all {
            if (it?.javaClass != card || video.invoke(it) != null) return false
            val data = static.invoke(it) ?: return false
            data.javaClass == image && !(pic.invoke(data) as? String).isNullOrBlank()
        }
    }
}

/** Expect a single right-side operation. Leave existing entries to the host for replacement. */
internal class LiveRoomBanners(type: (String) -> Class<*>) {
    private val view = type("$LIVE.operation.base.LiveTopOperationRightListView")
    private val shown = view.liveField("c", List::class.java)
    private val wrapper = type("$BEANS.gateway.roominfo.BiliLiveNormalBannerWrapper")
    private val banner = type("$BEANS.gateway.roominfo.BiliLiveNormalBanner")
    private val extra = type("$BEANS.topoperation.TopOperationExtra")
    private val metadata = wrapper.liveMethod("getTopOperationExtra", extra)
    private val key = extra.liveMethod("getUniqueId", String::class.java)
    private val business = extra.liveMethod("getBusinessName", String::class.java)
    private val children = wrapper.liveMethod("getList", List::class.java)
    private val kind = banner.liveField("type", Int::class.java)
    private val id = banner.liveField("id", Long::class.java)
    private val cover = banner.liveField("coverHorizontal", String::class.java)
    val update = view.liveMethod("operationDataUpdate", Void.TYPE, List::class.java)

    fun replace(receiver: Any?, args: List<Any?>): Array<Any?>? {
        if (receiver?.javaClass != view) return null
        val item = (args.singleOrNull() as? List<*>)?.singleOrNull() ?: return null
        if (item.javaClass != wrapper) return null
        val info = metadata.invoke(item) ?: return null
        if (key.invoke(info) != "normal_banner" || business.invoke(info) != "NORMAL_BANNER") return null
        val current = shown.get(receiver) as? List<*> ?: return null
        if (current.any { it == null || it.javaClass == wrapper }) return null
        val slides = children.invoke(item) as? List<*> ?: return null
        if (slides.isEmpty() || !slides.all(::isOrdinarySlide)) return null
        // operationDataUpdate returns immediately on firstOrNull() == null. Do not clear other items.
        return arrayOf(emptyList<Any>())
    }

    // LiveAnchorNoticeMsg shares this model (id 0, type -1 or 9999). Keep any non-default type.
    private fun isOrdinarySlide(item: Any?) = item?.javaClass == banner && kind.getInt(item) == 0 &&
        id.getLong(item) > 0 && !(cover.get(item) as? String).isNullOrBlank()
}
