package com.redstar.redefinebili

import android.content.Context
import com.redstar.redefinebili.roaming.Enhancement
import com.redstar.redefinebili.roaming.Group
import com.redstar.redefinebili.roaming.MAX_RULE_TEXT
import com.redstar.redefinebili.roaming.speedPercents
import com.redstar.settings.ModuleProvider
import com.redstar.settings.SettingsPage

class SettingsProvider : ModuleProvider() {
    override fun settings(context: Context): SettingsPage = biliSettings(context)
}

private const val DOCK = "悬浮导航"
private const val PLAYER = "播放器显示"
private const val ROAMING = "漫游增强"

internal fun biliSettings(context: Context): SettingsPage {
    val clients = context.authorizeClients()
    val prefs = context.preferences()
    val (options, reader) = SettingsStore.snapshot(prefs)
    val roaming = options.roaming
    val fields = options.fields()
    val (status, summary) = when {
        clients.isEmpty() -> "仅保存在本机" to "未找到可授权的哔哩哔哩。安装官方客户端后，请重新打开此页。"
        reader !in clients -> "等待客户端读取" to "先打开独立模块，再重启哔哩哔哩并刷新此页。若仍未读取，请允许模块自启动。"
        else -> "客户端已读取" to "切换开关会自动保存。首页、开屏和 P2P 设置建议重启哔哩哔哩后查看。"
    }
    fun save(changes: Map<String, String>) {
        SettingsStore.edit(prefs, changes)
        optional("notify client") { context.contentResolver.notifyChange(hostUri, null, 0) }
    }
    fun change(key: String, value: String) = save(mapOf(key to value))
    return SettingsPage(
        status = status, summary = summary,
        guide = "在 LSPosed 中启用本模块并勾选哔哩哔哩。旧版内嵌模块不支持此设置页。\n\n" +
            "先打开此页，再启动客户端。升级后，首次连接会导入客户端中尚未在此修改的选项。请刷新确认读取状态。\n\n" +
            "若 HyperOS 限制后台唤醒，请先打开独立模块，或允许 RedefineBili 自启动，再重新打开哔哩哔哩。\n\n" +
            "设置会自动保存。播放器和列表设置请重新打开相关页面；首页、开屏和 P2P 建议重启客户端。" +
            if (BuildConfig.DEBUG) "\n\n在「更多」中打开本地预览，体验底栏和播放器显示。无需启用模块。" else "",
    ) {
        fun flag(key: String, group: String, title: String, hint: String = "", enabled: Boolean = true) {
            toggle(key, group, title, fields.getValue(key).toBooleanStrict(), hint, enabled) {
                change(key, it.toString())
            }
        }
        flag("dock", DOCK, "启用悬浮底栏")
        flag("compact", DOCK, "紧凑样式", enabled = options.floating)
        flag("reduce_motion", DOCK, "减少动态效果", enabled = options.floating)
        val margins = (listOf(8, 16, 24) + options.margin).distinct().sorted()
        choice("margin", DOCK, "水平边距", options.margin.toString(), margins.associate { "$it" to "$it dp" },
            enabled = options.floating) { change("margin", it) }
        flag("player", PLAYER, "播放器状态栏沉浸")
        flag("clear_fullscreen_shade", PLAYER, "去除全屏顶部渐变")
        flag("video_on_right", PLAYER, "横屏分栏：左详情，右视频", "适用于普通详情和已展开侧栏的故事视频")
        flag("roaming", ROAMING, "启用漫游增强", "已选 ${roaming.selected.size} 项，关闭后保留选项和规则")
        for (group in Group.entries) {
            val title = group.title
            val help = when (group) {
                Group.HOME -> "更改后请重启哔哩哔哩。未识别的布局保持原样。"
                Group.FEED -> "推荐过滤不影响热门和相关推荐。整页匹配时保留原列表。"
                Group.DETAIL -> "重新打开视频详情页后生效。选择收藏夹后仍需手动确认。"
                Group.PLAYBACK -> "半屏画质仅跟随已选且可用的普通画质。默认倍速不会覆盖手动选择。"
                Group.SHARE -> "只在本地处理支持的链接，不会联网展开短链。"
            }
            note(title, if (roaming.active) "本组已选 ${roaming.selected.count { it.group == group }} 项" else "请先启用漫游增强", help)
            for (option in Enhancement.entries.filter { it.group == group }) {
                flag(option.key, title, option.title, enabled = roaming.active)
                when (option) {
                    Enhancement.FEED_KEYWORDS -> {
                        fun keywords(key: String, label: String) {
                            text(key, title, label, fields.getValue(key), "每行一个关键词，区分大小写，按字面匹配。",
                                enabled = roaming.enabled(option), limit = MAX_RULE_TEXT) { change(key, it) }
                        }
                        keywords(Options.TITLES, "标题关键词")
                        keywords(Options.AUTHORS, "UP 主名称关键词")
                    }
                    Enhancement.DEFAULT_PLAYBACK_SPEED -> {
                        val speeds = speedPercents.associate { "$it" to (it / 100f).toString().removeSuffix(".0") + "×" }
                        choice(Options.SPEED, title, "播放倍速", roaming.speed.toString(), speeds,
                            enabled = roaming.enabled(option)) { change(Options.SPEED, it) }
                    }
                    else -> Unit
                }
            }
            reset("reset.${group.name}", title, "重置本组") { save(Options.defaults(group)) }
        }
        reset("reset.all", "更多", "恢复默认设置") { save(Options().fields()) }
    }
}
