package com.redstar.redefinebili.roaming

import android.content.SharedPreferences
import java.util.Locale

internal enum class Group(val title: String) {
    HOME("首页与开屏"), FEED("推荐、动态与直播"), DETAIL("视频详情"),
    PLAYBACK("播放与字幕"), SHARE("评论与分享"),
}

/** Keys, labels and grouping are shared by the settings editor and the 9.24 adapters. */
internal enum class Enhancement(val group: Group, val title: String) {
    SHOWING_BOTTOM_ITEMS(Group.HOME, "精简底栏，保留首页、动态和我的"),
    CUSTOMIZE_HOME_TAB(Group.HOME, "隐藏韩综和其他扩展分页"),
    ADD_BANGUMI(Group.HOME, "补回追番分页"),
    ADD_MOVIE(Group.HOME, "补回影视分页"),
    PURIFY_GAME(Group.HOME, "隐藏游戏中心入口"),
    BLOCK_TOP_ACTIVITY(Group.HOME, "隐藏首页顶部活动"),
    BLOCK_RECOMMEND_GUIDANCE(Group.HOME, "隐藏个性化推荐引导"),
    PURIFY_SPLASH(Group.HOME, "精简开屏展示"),

    FEED_ADVERTISEMENT(Group.FEED, "过滤推荐广告"),
    FEED_BANNER(Group.FEED, "过滤推荐横幅"),
    FEED_GAME(Group.FEED, "过滤游戏卡片"),
    FEED_VERTICAL(Group.FEED, "过滤竖屏视频"),
    FEED_BANGUMI(Group.FEED, "过滤番剧卡片"),
    FEED_LIVE(Group.FEED, "过滤直播卡片"),
    FEED_KEYWORDS(Group.FEED, "按标题或 UP 主过滤推荐"),
    PURIFY_CITY(Group.FEED, "隐藏动态同城页"),
    PURIFY_CAMPUS(Group.FEED, "隐藏动态校园页"),
    HIDE_LIVE_BANNER(Group.FEED, "隐藏直播首页静态横幅和直播间普通轮播"),

    BLOCK_ACTIVITY_LABEL(Group.DETAIL, "隐藏简介活动标签"),
    BLOCK_ACTIVITY_TAB(Group.DETAIL, "隐藏活动分页"),
    BLOCK_LIVE_ORDER(Group.DETAIL, "隐藏直播预约横幅"),
    BLOCK_DM_FEEDBACK(Group.DETAIL, "隐藏弹幕氛围反馈"),
    BLOCK_FAN_GUIDE(Group.DETAIL, "隐藏关注引导"),
    REMOVE_ELEC_BUTTON(Group.DETAIL, "隐藏充电按钮"),
    BLOCK_UP_RCMD_ADS(Group.DETAIL, "隐藏 UP 主推荐广告浮层和弹幕"),
    BLOCK_BANGUMI_PAGE_ADS(Group.DETAIL, "隐藏番剧活动推广入口"),
    BLOCK_PLAY_PAUSE_AD(Group.DETAIL, "隐藏暂停页广告"),
    OLD_FAV(Group.DETAIL, "点按收藏时选择收藏夹"),

    REPLACE_STORY_VIDEO(Group.PLAYBACK, "用普通播放器打开竖屏视频"),
    HALF_SCREEN_QUALITY(Group.PLAYBACK, "半屏起播跟随已选全屏画质"),
    DISABLE_P2P_UPLOAD(Group.PLAYBACK, "关闭播放器 P2P 上传和直播互传"),
    DEFAULT_PLAYBACK_SPEED(Group.PLAYBACK, "设置默认播放倍速"),
    SUBTITLE_LARGE(Group.PLAYBACK, "使用大字号字幕"),
    SUBTITLE_REMOVE_BG(Group.PLAYBACK, "隐藏字幕背景（新版播放器）"),

    TIME_AIRBORNE(Group.SHARE, "支持分 P 视频评论时间点跳转"),
    NUMBER_FORMAT(Group.SHARE, "展开评论点赞和搜索用户卡片的数量"),
    ENABLE_AV(Group.SHARE, "有 AV 号时优先显示 AV 号"),
    PURIFY_SHARE(Group.SHARE, "去除分享链接中的追踪参数"),
    MINI_PROGRAM(Group.SHARE, "用普通网页链接代替小程序"),
    ;

    val key = name.lowercase(Locale.ROOT)
}

internal const val MAX_RULE_TEXT = 2048
internal val speedPercents = listOf(75, 125, 150, 200)

internal fun keywordSet(text: String): Set<String> = text.take(MAX_RULE_TEXT).lineSequence()
    .map { it.trim() }.filter { it.isNotEmpty() }.toCollection(linkedSetOf())

/** The master switch never erases the user's choices. No rules are imported from another app. */
internal data class RoamingOptions(
    val active: Boolean = false,
    val selected: Set<Enhancement> = emptySet(),
    val titles: Set<String> = emptySet(),
    val authors: Set<String> = emptySet(),
    val speed: Int = 125,
) {
    fun enabled(option: Enhancement) = active && option in selected

    fun reset(group: Group) = copy(
        selected = selected.filterTo(mutableSetOf()) { it.group != group },
        titles = if (group == Group.FEED) emptySet() else titles,
        authors = if (group == Group.FEED) emptySet() else authors,
        speed = if (group == Group.PLAYBACK) 125 else speed,
    )

    fun writeTo(editor: SharedPreferences.Editor) {
        editor.putBoolean("roaming", active)
            .putStringSet("roaming_options", selected.mapTo(mutableSetOf()) { it.key })
            .putString("home_filter_keywords_title", titles.joinToString("\n"))
            .putString("home_filter_keywords_up", authors.joinToString("\n"))
            .putInt("speed_percent", speed)
    }

    companion object {
        fun read(prefs: SharedPreferences): RoamingOptions {
            val names = prefs.getStringSet("roaming_options", emptySet()).orEmpty()
            return RoamingOptions(
                active = prefs.getBoolean("roaming", false),
                selected = Enhancement.entries.filterTo(mutableSetOf()) { it.key in names },
                titles = keywordSet(prefs.getString("home_filter_keywords_title", null).orEmpty()),
                authors = keywordSet(prefs.getString("home_filter_keywords_up", null).orEmpty()),
                speed = prefs.getInt("speed_percent", 125).takeIf { it in speedPercents } ?: 125,
            )
        }
    }
}
