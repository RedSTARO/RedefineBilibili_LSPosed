package com.redstar.redefinebili.roaming

/** A read-only projection. Always pass the host its own descriptors, not reconstructed tabs. */
internal class HomeTab(
    val original: Any,
    val id: String,
    val uri: String,
    val selected: Boolean = false,
    val action: Boolean = false,
) {
    val route = uri.substringBefore('#').substringBefore('?')
    val following = route == "bilibili://following/home" || route == FOLLOWING_ACTIVITY ||
        route.startsWith("$FOLLOWING_ACTIVITY/")
}

private fun List<HomeTab>.valid() = all { it.id.isNotBlank() && it.route.isNotBlank() } &&
    distinctBy { it.id }.size == size

private const val HOME = "bilibili://main/home"
private val bottomIds = setOf("2877", "200", "420", "3608")
private const val FOLLOWING_ACTIVITY = "bilibili://following/home_bottom_tab_activity_tab"
private val mine = setOf("bilibili://user_center/mine", "bilibili://user_center/mine/v2")

/** The 9.24 local defaults use different IDs. Never remove Mine in the absence of a drawer. */
internal fun bottomTabs(tabs: List<HomeTab>, current: HomeTab?): List<HomeTab> {
    if (tabs.size !in 3..6 || !tabs.valid() || tabs.first().route != HOME || tabs.first().action ||
        tabs.none { !it.action && it.following } || tabs.none { !it.action && it.route in mine }
    ) return tabs

    // Kf matches the active fragment by its full URI, not by the position of its button.
    if (current != null && tabs.none { !it.action && it.uri == current.uri }) return tabs
    val kept = tabs.filter {
        it.route == HOME || it.following || it.route in mine || it.id in bottomIds || it.uri == current?.uri
    }
    if (kept.size == tabs.size) return tabs
    if (kept.any { it.action }) {
        if (kept.size % 2 == 0 || !kept[kept.size / 2].action || kept.count { it.action } != 1) return tabs
    }
    return kept
}

private enum class Section { PROMO, CORE, ANIME, CINEMA, EXTRA }

private fun HomeTab.section() = when (route) {
    "bilibili://pegasus/promo" -> Section.PROMO
    "bilibili://live/home", "bilibili://pegasus/hottopic",
    "bilibili://following/home_activity_tab/6544", "bilibili://following/home_activity_tab/168644" -> Section.CORE
    "bilibili://pgc/bangumi_v2" -> Section.ANIME
    "bilibili://pgc/cinema-tab", "bilibili://pgc/cinema_v2" -> Section.CINEMA
    "bilibili://pgc/home" -> {
        val query = uri.substringBefore('#').substringAfter('?', "").split('&')
        if ("home_flow_type=2" in query) Section.CINEMA else Section.ANIME
    }
    else -> Section.EXTRA
}

/** Called before the host resolves fragments and calculates the default page index. */
internal fun topTabs(
    tabs: List<HomeTab>,
    currentId: String?,
    customize: Boolean,
    bangumi: Boolean,
    movie: Boolean,
    defaults: () -> List<HomeTab>,
): List<HomeTab> {
    if (!tabs.valid() || tabs.count { it.section() == Section.PROMO } != 1 ||
        tabs.count { it.selected } > 1 || currentId != null && tabs.none { it.id == currentId }
    ) return tabs

    // If the host hasn't specified a default, removing a page could silently change its index.
    val kept = if (customize && tabs.any { it.selected }) tabs.filter {
        it.selected || it.id == currentId || it.section() != Section.EXTRA
    } else tabs
    if (kept.size < 2) return tabs
    val needAnime = bangumi && tabs.none { it.id == "30" || it.section() == Section.ANIME }
    val needCinema = movie && tabs.none { it.id == "13" || it.section() == Section.CINEMA }
    if (needAnime || needCinema) {
        // Only 9.24's localized stock pages. Do not manufacture regional routes or a selection.
        val stock = defaults()
        if (stock.valid()) {
            val extra = stock.filter {
                !it.selected && when (it.id) {
                    "30" -> needAnime && it.uri == "bilibili://pgc/home"
                    "13" -> needCinema && it.uri == "bilibili://pgc/home?home_flow_type=2"
                    else -> false
                }
            }
            if (extra.isNotEmpty()) return kept + extra
        }
    }
    return if (kept.size == tabs.size) tabs else kept
}

internal fun isGameMenu(uri: String?) = when (uri?.substringBefore('#')?.substringBefore('?')) {
    "action://game_center/home/menu", "bilibili://game_center/home" -> true
    else -> false
}
