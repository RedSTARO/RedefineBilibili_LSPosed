package com.redstar.redefinebili.roaming

import com.redstar.redefinebili.roaming.Enhancement.*
import java.lang.reflect.Modifier

private const val OLD = "com.bilibili.ship.theseus"
private const val NEW = "com.bilibili.ship.theseus2"
private const val PAGE = "$NEW.united.page"
private const val TAGS = "$PAGE.intro.module.tags"
private const val VIEW = "com.bapis.bilibili.app.viewunite"
private const val AD = "com.bilibili.adcommon.data.model"

/** Both renderers can coexist. Work on the assembled UI lists, not the shared reply or player. */
internal fun RoamingHooks.installDetail() {
    section("detail tabs") {
        val pager = type("$OLD.united.page.tab.TheseusTabPagerService")
        detailTabs(pager.getDeclaredField("g").type, OLD, "a", "c")
    }
    section("detail tabs 2") {
        val pager = type("$PAGE.tab.TheseusTabPagerService\$6").getDeclaredField("this\$0").type
        pager.detailField("g", type("$PAGE.report.PageReportService"))
        detailTabs(pager.getDeclaredField("e").type, NEW, "b", "k")
    }
    section("detail labels") {
        val component = "$OLD.united.page.intro.module.tags.TagsComponent"
        val continuation = type("kotlin.coroutines.Continuation")
        val model = type("$component\$bind\$2\$2\$1").declaredMethods.single {
            it.name == "invoke" && it.parameterCount == 3 && it.parameterTypes[0] == Int::class.java &&
                it.parameterTypes[2] == continuation && !it.isBridge
        }.parameterTypes[1]
        detailLabels(model, type("$component\$b").getDeclaredField("e").type)
    }
    section("detail labels 2") { detailLabels(type("$TAGS.TagsData"), type("$TAGS.a")) }

    section("detail intro") {
        // RunningUIComponent.c identifies the creating service, even for an obfuscated view.
        val row = type("com.bilibili.app.gemini.ui.RunningUIComponent")
        val binding = row.detailField("c", type("kotlin.jvm.functions.Function1"))
        introRows("mbr1", "ivp1", "$VIEW.v1.IntroductionTab", row) {
            detailBindingOption(binding.get(it)?.javaClass?.name)
        }
    }
    section("detail intro 2") {
        val row = type("$PAGE.intro.TheseusIntroListItem")
        val module = type("$PAGE.view.f")
        val source = row.detailField("a", module)
        val kind = module.detailField("a", type("$VIEW.common.KModuleType"))
        val payload = module.getDeclaredField("b").apply {
            require(!Modifier.isStatic(modifiers) && type.isInterface)
            isAccessible = true
        }
        // The same short name can also mean ReserveCalendarInfo. Verify the wrapped
        // data as well as the oneof interface before removing a live reservation.
        val live = "$PAGE.intro.module.liveorder"
        fun reserve(name: String) = type("$live.$name").asSubclass(payload.type).also {
            it.detailField("a", type("$live.DetailReserveData"))
        }
        val liveRow = matchHost({ reserve("f") }, { reserve("g") })
        introRows("nbr1", "jvp1", "$PAGE.view.e", row) { item ->
            val data = source.get(item) ?: return@introRows null
            detailModuleOption(kind.get(data)?.javaClass?.name, payload.get(data)?.javaClass?.name, liveRow.name)
        }
    }

    // The legacy renderer tests presence; the newer RelationRepository checks a nullable KButton.
    section("detail charge") {
        val present = type("$VIEW.v1.ReqUser").detailMethod("hasElecPlusBtn", Boolean::class.java)
        after(present, REMOVE_ELEC_BUTTON) { _, _, _ -> false }
    }
    section("detail charge 2") {
        val user = type("$VIEW.v1.KViewReply").getDeclaredMethod("getReqUser").returnType
        val button = user.detailMethod("getElecPlusBtn", type("$VIEW.v1.KButton"))
        after(button, REMOVE_ELEC_BUTTON) { _, _, _ -> null }
    }
    for (name in listOf("getIsView", "getIsThumb")) section("detail guide $name") {
        val show = type("$VIEW.ugcanymodel.FollowGuide").detailMethod(name, Boolean::class.java)
        after(show, BLOCK_FAN_GUIDE) { _, _, _ -> false }
    }
    section("detail guide 2") {
        // b is the *skip* predicate before the bubble is emitted, not the follow button action.
        val owner = "$PAGE.intro.module.owner"
        val skip = type("$owner.OwnerFollowGuideService").detailMethod("b", Boolean::class.java, type("$owner.a"))
        after(skip, BLOCK_FAN_GUIDE) { _, _, _ -> true }
    }

    // Both end-page services read the show field directly. Keep the optional info and masks intact.
    section("detail feedback") {
        val info = "$OLD.ugc.endpage.qoe.UgcDmQoeInfo"
        val ctor = type(info).getDeclaredConstructor(Boolean::class.java, type("$info\$Info"), Int::class.java)
        before(ctor, BLOCK_DM_FEEDBACK) { _, args -> detailFeedbackArgs(args, 0) }
    }
    section("detail feedback 2") {
        val info = "$NEW.ugc.endpage.qoe.h"
        val ctor = type(info).getDeclaredConstructor(Int::class.java, Boolean::class.java, type("$info\$c"))
        before(ctor, BLOCK_DM_FEEDBACK) { _, args -> detailFeedbackArgs(args, 1) }
    }

    // Only these derived lists come solely from DmAdvert.ads. Don't touch normal danmaku,
    // permanent/interactive layers, the combined list, or the shared ad source model.
    for (name in listOf("getDms", "getFloatLayers", "getValidPanelData")) section("detail ads $name") {
        val getter = type("$AD.DmAdvert").detailMethod(name, List::class.java)
        val dm = type("$AD.Dm")
        after(getter, BLOCK_UP_RCMD_ADS) { _, _, result ->
            detailList(result, dm, allowEmpty = true) { true } ?: result
        }
    }
    section("detail paused ads") {
        val gate = type("com.bilibili.adcommon.config.DDConfig").detailMethod("getPausePageEnable", Boolean::class.java)
        after(gate, BLOCK_PLAY_PAUSE_AD) { _, _, _ -> false }
    }
    section("detail paused ads 2") {
        val capability = type("kntr.app.ad.biz.videodetail.pausedpage.api.PausedPageAdCapability")
        fun gate(name: String) = type(name).asSubclass(capability).detailMethod("getEnabled", Boolean::class.java)
        after(matchHost({ gate("b512") }, { gate("cpz1") }), BLOCK_PLAY_PAUSE_AD) { _, _, _ -> false }
    }
}

private fun RoamingHooks.detailTabs(model: Class<*>, root: String, activityName: String, introName: String) {
    val page = type("$root.united.page.tab.TabPage")
    val activity = type("$root.ogv.tabpage.$activityName").asSubclass(page)
    val intro = type("$root.united.page.tab.$introName").asSubclass(page)
    activity.detailField("a", Map::class.java)
    model.detailField("a", List::class.java)
    val ctor = model.getDeclaredConstructor(List::class.java, String::class.java, String::class.java)
    before(ctor, BLOCK_ACTIVITY_TAB) { _, args -> detailTabArgs(args, page, intro, activity) }
}

private fun RoamingHooks.detailLabels(owner: Class<*>, cell: Class<*>) {
    val kind = cell.detailField("g", String::class.java)
    val ctor = owner.getDeclaredConstructor(List::class.java, Boolean::class.java)
    before(ctor, BLOCK_ACTIVITY_LABEL) { _, args -> detailLabelArgs(args, 0, cell, kind::get) }
    if (owner.name == "$TAGS.TagsData") {
        val initial = owner.getDeclaredConstructor(Int::class.java, List::class.java, Boolean::class.java)
        before(initial, BLOCK_ACTIVITY_LABEL) { _, args -> detailLabelArgs(args, 1, cell, kind::get) }
    }
}

private fun RoamingHooks.introRows(
    mapper: String, alternate: String, input: String, row: Class<*>, identify: (Any) -> Enhancement?,
) {
    val tab = type(input)
    fun resolve(name: String) = type(name).detailMethod("a", List::class.java, tab)
    val build = matchHost({ resolve(mapper) }, { resolve(alternate) })
    after(build, BLOCK_LIVE_ORDER, BLOCK_FAN_GUIDE, BLOCK_BANGUMI_PAGE_ADS) { _, _, result ->
        detailList(result, row) { item -> identify(item)?.let(::enabled) == true } ?: result
    }
}

private fun Class<*>.detailMethod(name: String, result: Class<*>, vararg args: Class<*>) =
    getDeclaredMethod(name, *args).also { require(it.returnType == result && !Modifier.isStatic(it.modifiers)) }

private fun Class<*>.detailField(name: String, expected: Class<*>) = getDeclaredField(name).apply {
    require(type == expected && !Modifier.isStatic(modifiers))
    isAccessible = true
}

internal fun detailBindingOption(binding: String?): Enhancement? = when (binding) {
    "$OLD.united.page.intro.module.liveorder.DetailReserveService\$create\$4" -> BLOCK_LIVE_ORDER
    "$OLD.ugc.intro.upguardian.UpGuardianService\$create\$1",
    "$OLD.ogv.intro.followup.OgvGuideOfFollowUpperService\$create\$1" -> BLOCK_FAN_GUIDE
    "$OLD.ogv.intro.activityentrance.OgvActivityEntranceUIComponentService\$create\$2" -> BLOCK_BANGUMI_PAGE_ADS
    else -> null
}

/** Check both the module tag and its oneof value. Never filter a whole family of intro items. */
internal fun detailModuleOption(kind: String?, payload: String?, liveRow: String): Enhancement? = when (kind) {
    "$VIEW.common.KModuleType\$LIVE_ORDER" -> BLOCK_LIVE_ORDER.takeIf { payload == liveRow }
    "$VIEW.common.KModuleType\$COVENANTER" -> BLOCK_FAN_GUIDE.takeIf { payload == "$NEW.ugc.intro.upguardian.a" }
    "$VIEW.common.KModuleType\$FOLLOW_LAYER" -> BLOCK_FAN_GUIDE.takeIf { payload == "$PAGE.view.f\$j" }
    "$VIEW.common.KModuleType\$ACTIVITY_ENTRANCE" -> BLOCK_BANGUMI_PAGE_ADS.takeIf { payload == "$PAGE.view.f\$c" }
    else -> null
}

/** Null means unchanged. Never mutate a list shared with another host consumer. */
internal inline fun detailList(
    source: Any?, row: Class<*>, allowEmpty: Boolean = false, remove: (Any) -> Boolean,
): List<Any>? {
    if (source !is List<*> || source.isEmpty()) return null
    val kept = ArrayList<Any>(source.size)
    for (item in source) {
        if (item == null || !row.isInstance(item)) return null
        if (!remove(item)) kept.add(item)
    }
    return kept.takeIf { it.size != source.size && (allowEmpty || it.isNotEmpty()) }
}

internal fun detailTabArgs(args: List<Any?>, page: Class<*>, intro: Class<*>, activity: Class<*>): Array<Any?>? {
    val pages = args.firstOrNull() as? List<*> ?: return null
    if (pages.none { it?.javaClass == intro }) return null
    val kept = detailList(pages, page) { it.javaClass == activity } ?: return null
    return args.toTypedArray().also { it[0] = kept }
}

internal fun detailLabelArgs(args: List<Any?>, index: Int, cell: Class<*>, kind: (Any) -> Any?): Array<Any?>? {
    val kept = detailList(args.getOrNull(index), cell, allowEmpty = true) { kind(it) == "intl_activity" } ?: return null
    return args.toTypedArray().also { it[index] = kept }
}

internal fun detailFeedbackArgs(args: List<Any?>, index: Int): Array<Any?>? {
    if (args.getOrNull(index) != true) return null
    return args.toTypedArray().also { it[index] = false }
}
