package com.redstar.redefinebili.roaming

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

@Suppress("UNUSED_PARAMETER")
class LiveBannersTest {
    open class Pages {
        fun setPageItems(items: List<*>, hasNext: Boolean) = Unit
        fun appendPageItems(items: List<*>, hasNext: Boolean) = Unit
    }
    class Home : Pages()
    class Fragment(@JvmField val M: Home)
    open class Factory<T>
    class BannerFactory : Factory<Carousel>()
    class OtherFactory : Factory<Module>()
    class Picture(val pic: String = "image")
    class Inline
    class Card(val staticImage: Picture? = Picture(), val inlineLive: Inline? = null)
    open class Module(val cardList: List<*>?, val topView: Card? = null)
    class Carousel(cards: List<*>?, top: Card? = null) : Module(cards, top)

    class Room(@JvmField val c: List<*> = emptyList<Any>()) {
        fun operationDataUpdate(items: List<*>) = Unit
    }
    class Extra(val uniqueId: String = "normal_banner", val businessName: String = "NORMAL_BANNER")
    class Wrapper(val list: List<*>?, val topOperationExtra: Extra? = Extra())
    class Slide(@JvmField val type: Int = 0, @JvmField val id: Long = 1, @JvmField val coverHorizontal: String = "image")
    class WrongSlide(@JvmField val type: String)

    private fun host(name: String): Class<*> = when (name.substringAfterLast('.')) {
        "SKAutoPageAdapter" -> Pages::class.java
        "ah81" -> Home::class.java
        "LiveHomeFragment" -> Fragment::class.java
        "LiveBannerV2ViewHolder\$a" -> BannerFactory::class.java
        "BiliLiveHomePage\$ModuleUnit" -> Module::class.java
        "BiliLiveHomePage\$b" -> Carousel::class.java
        "BiliLiveHomePage\$Card" -> Card::class.java
        "LiveStaticData" -> Picture::class.java
        "LiveBannerVideoData" -> Inline::class.java
        "LiveTopOperationRightListView" -> Room::class.java
        "BiliLiveNormalBannerWrapper" -> Wrapper::class.java
        "BiliLiveNormalBanner" -> Slide::class.java
        "TopOperationExtra" -> Extra::class.java
        else -> error(name)
    }

    @Test fun homeSubmitsOnlyNonBannerModulesWithoutEditingThePageOrPageFlag() {
        val home = LiveHomeBanners(::host)
        val entrance = Module(listOf(Card()))
        val banner = Carousel(listOf(Card(), Card()))
        val content = Any()
        val page = listOf(entrance, banner, content)
        for (method in listOf("setPageItems", "appendPageItems")) {
            val hasNext = method == "setPageItems"
            val hook = PresentationHook(home.submit(method), { true }, before = home::replace)
            hook.call(Home(), listOf(page, hasNext)) { replacement ->
                val args = checkNotNull(replacement)
                assertEquals(listOf(entrance, content), args[0])
                assertEquals(hasNext, args[1])
            }
            assertSame(banner, page[1])
            assertEquals(2, banner.cardList?.size)
        }
    }

    @Test fun homeLeavesMixedInlineTopViewAndUnknownModulesAlone() {
        val home = LiveHomeBanners(::host)
        val inline = Card(inlineLive = Inline())
        for (module in listOf(
            Carousel(listOf(Card(), inline)), Carousel(listOf(Card()), top = inline),
            Carousel(listOf(Card(null))), Carousel(listOf(Card(Picture(" ")))),
            Carousel(listOf(Card(), null)), Carousel(listOf(Any())), Carousel(null), Carousel(emptyList<Card>()),
            Module(listOf(Card())),
        )) assertNull(home.replace(Home(), listOf(listOf(module, Any()), false)))
        val banner = Carousel(listOf(Card()))
        assertNull(home.replace(Pages(), listOf(listOf(banner, Any()), true)))
        assertNull(home.replace(Home(), listOf(listOf(banner), false)))
        assertNull(home.replace(Home(), listOf(listOf(banner, null), false)))
        assertNull(home.replace(Home(), listOf(listOf(banner, Any()), 1)))
    }

    @Test fun roomSuppressesOnlyARecognizedInitialUpdateAndObeysTheToggle() {
        val room = LiveRoomBanners(::host)
        val carousel = Wrapper(listOf(Slide(), Slide(id = 2)))
        val args = listOf(listOf(carousel))
        val other = Any()
        val view = Room(listOf(other))
        var active = true
        val hook = PresentationHook(room.update, { active }, before = room::replace)
        hook.call(view, args) { assertEquals(emptyList<Any>(), checkNotNull(it).single()) }
        active = false
        hook.call(view, args) { assertNull(it) }
        assertSame(carousel, args.single().single())
        assertSame(other, view.c.single())
        assertEquals(2, carousel.list?.size)
    }

    @Test fun roomPreservesNoticesReplacementsAndUnexpectedOperations() {
        val room = LiveRoomBanners(::host)
        val normal = listOf(Slide())
        for (child in listOf(Slide(9999), Slide(-1), Slide(1), Slide(id = 0), Slide(coverHorizontal = ""), Any(), null)) {
            val mixed = Wrapper(listOf(Slide(), child))
            assertNull(room.replace(Room(), listOf(listOf(mixed))))
        }
        for (item in listOf(
            Wrapper(normal, null), Wrapper(normal, Extra("other")), Wrapper(normal, Extra(businessName = "NORMAL_PENDANT")),
            Wrapper(null), Wrapper(emptyList<Any>()), Slide(), Any(), null,
        )) assertNull(room.replace(Room(), listOf(listOf(item))))
        val args = listOf(listOf(Wrapper(normal)))
        assertNull(room.replace(Room(listOf(Wrapper(listOf(Slide(9999))))), args))
        assertNull(room.replace(Room(), listOf(listOf(Wrapper(normal), Any()))))
        assertNull(room.replace(Any(), args))
        assertNull(room.replace(Room(), emptyList()))
    }

    @Test fun incompatibleHostShapesAreRejectedBeforeInstallation() {
        assertThrows(IllegalArgumentException::class.java) {
            LiveHomeBanners { if (it.endsWith("LiveBannerV2ViewHolder\$a")) OtherFactory::class.java else host(it) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            LiveRoomBanners { if (it.endsWith("BiliLiveNormalBanner")) WrongSlide::class.java else host(it) }
        }
    }
}
