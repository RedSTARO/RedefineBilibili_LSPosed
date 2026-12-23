package com.redstar.redefinebili

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Typeface
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.redstar.redefinebili.roaming.Enhancement
import com.redstar.redefinebili.roaming.Group
import com.redstar.redefinebili.roaming.MAX_RULE_TEXT
import com.redstar.redefinebili.roaming.RoamingOptions
import com.redstar.redefinebili.roaming.keywordSet
import com.redstar.redefinebili.roaming.speedPercents
import java.text.NumberFormat
import kotlin.math.roundToInt

internal const val PREFS = "redstar.redefinebili.ui"
internal fun Context.preferences(): SharedPreferences = getSharedPreferences(PREFS, Context.MODE_PRIVATE)

internal data class Options(
    val floating: Boolean = true,
    val margin: Int = 16,
    val compact: Boolean = false,
    val reduceMotion: Boolean = false,
    val immersive: Boolean = true,
    val clearFullscreenShade: Boolean = true,
    val roaming: RoamingOptions = RoamingOptions(),
    val videoOnRight: Boolean = false,
) {
    fun save(prefs: SharedPreferences) {
        prefs.edit().putBoolean("dock", floating).putInt("margin", margin)
            .putBoolean("compact", compact).putBoolean("reduce_motion", reduceMotion)
            .putBoolean("player", immersive).putBoolean("clear_fullscreen_shade", clearFullscreenShade)
            .putBoolean("video_on_right", videoOnRight)
            .also(roaming::writeTo).apply()
    }

    companion object {
        fun read(prefs: SharedPreferences): Options = Options(
            prefs.getBoolean("dock", true), prefs.getInt("margin", 16).coerceIn(0, 24),
            prefs.getBoolean("compact", false), prefs.getBoolean("reduce_motion", false),
            prefs.getBoolean("player", true),
            prefs.getBoolean("clear_fullscreen_shade", true),
            RoamingOptions.read(prefs),
            prefs.getBoolean("video_on_right", false),
        )
    }
}

/** This dialog lives in the calling app. It never looks up resources from the module APK. */
@Suppress("DEPRECATION")
internal fun showSettings(activity: Activity, hostBuild: Long? = null) {
    if (activity.isFinishing || activity.isDestroyed) return
    val prefs = activity.preferences()
    val options = Options.read(prefs)
    val night = activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
        Configuration.UI_MODE_NIGHT_YES
    val style = if (night) android.R.style.Theme_Material_Dialog_Alert else android.R.style.Theme_Material_Light_Dialog_Alert
    val builder = AlertDialog.Builder(activity, style).setTitle("RedefineBili 设置")
    val context = builder.context
    val accent = if (night) 0xffffa9c5.toInt() else 0xffaf245a.toInt()
    val control = if (night) 0xffc6bfc9.toInt() else 0xff645e69.toInt()
    val buttonColors = ColorStateList(
        arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf(android.R.attr.state_checked), intArrayOf()),
        intArrayOf(control and 0x66ffffff, accent, control),
    )
    fun dp(value: Int) = (value * context.resources.displayMetrics.density).roundToInt()
    fun form() = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(24), 0, dp(24), dp(8))
    }
    val column = form()
    fun section(label: String) = column.addView(TextView(context).apply {
        text = label
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(accent)
        setPadding(0, dp(16), 0, dp(6))
        isAccessibilityHeading = true
    })
    fun toggle(label: String, initial: Boolean, parent: LinearLayout = column) = Switch(context).apply {
        text = label
        textSize = 16f
        isChecked = initial
        minHeight = dp(52)
        thumbTintList = buttonColors
        trackTintList = buttonColors.withAlpha(104)
        switchPadding = dp(12)
        gravity = Gravity.CENTER_VERTICAL
        parent.addView(this, -1, -2)
    }
    fun note(parent: LinearLayout, message: String) = parent.addView(TextView(context).apply {
        text = message
        textSize = 14f
        setTextColor(control)
        setPadding(0, dp(6), 0, dp(8))
    })
    fun AlertDialog.Builder.open() = show().also { dialog ->
        for (which in listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL)) {
            dialog.getButton(which).setTextColor(accent)
        }
    }
    section("悬浮导航")
    val floating = toggle("启用悬浮底栏", options.floating)
    val compact = toggle("紧凑样式", options.compact)
    val reduced = toggle("减少动态效果", options.reduceMotion)
    val margins = RadioGroup(context).apply {
        orientation = LinearLayout.HORIZONTAL
        val number = NumberFormat.getIntegerInstance()
        for (value in listOf(8, 16, 24)) {
            addView(RadioButton(context).apply {
                id = View.generateViewId()
                text = number.format(value)
                contentDescription = "水平边距 $value dp"
                tag = value
                minHeight = dp(48)
                buttonTintList = buttonColors
            }, RadioGroup.LayoutParams(0, -2, 1f))
            if (value == options.margin) check(getChildAt(childCount - 1).id)
        }
    }
    val marginLabel = TextView(context).apply { text = "水平边距 (dp)"; textSize = 14f }
    column.addView(marginLabel)
    column.addView(margins, -1, -2)
    fun updateEnabled() {
        compact.isEnabled = floating.isChecked
        reduced.isEnabled = floating.isChecked
        marginLabel.isEnabled = floating.isChecked
        for (i in 0 until margins.childCount) margins.getChildAt(i).isEnabled = floating.isChecked
    }
    updateEnabled()
    floating.setOnCheckedChangeListener { _, _ -> updateEnabled() }
    section("播放器显示")
    val immersive = toggle("播放器状态栏沉浸", options.immersive)
    val supported = hostBuild == null || hostBuild == BUILD_924
    val clearShade = if (supported) toggle("去除全屏顶部渐变", options.clearFullscreenShade) else null
    val videoOnRight = if (supported) toggle("横屏分栏：左详情，右视频", options.videoOnRight) else null

    // Subdialogs edit the same draft. Neither a group reset nor a group confirmation writes to disk.
    var draft = options.roaming
    fun editGroup(group: Group, update: (RoamingOptions) -> Unit) {
        val form = form()
        val toggles = linkedMapOf<Enhancement, Switch>()
        var titles: EditText? = null
        var authors: EditText? = null
        var speed = draft.speed
        fun keywords(parent: LinearLayout, label: String, words: Set<String>) = EditText(context).apply {
            hint = label
            contentDescription = label
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            filters = arrayOf(InputFilter.LengthFilter(MAX_RULE_TEXT))
            minHeight = dp(52)
            maxLines = 4
            setText(words.joinToString("\n"))
            parent.addView(this, -1, -2)
        }
        when (group) {
            Group.HOME -> note(form, "应用后请重启客户端。未识别的布局保留原样。")
            Group.FEED -> note(form, "推荐过滤不影响热门和相关推荐。整页被过滤时保留原列表，避免连续加载。")
            Group.DETAIL -> note(form, "应用后重新打开视频详情页。点按收藏可改为打开原生选夹界面，仍需手动确认。")
            Group.PLAYBACK -> note(form, "半屏跟随仅适用于新版普通视频快速起播，限已选、可用的普通画质。默认倍速不会覆盖手动选择。")
            Group.SHARE -> note(form, "只在本地处理支持的链接，不会联网展开短链。")
        }
        for (option in Enhancement.entries.filter { it.group == group }) {
            val check = toggle(option.title, option in draft.selected, form)
            toggles[option] = check
            when (option) {
                Enhancement.FEED_KEYWORDS -> {
                    val fields = form().apply { setPadding(0, 0, 0, dp(8)) }
                    form.addView(fields, -1, -2)
                    note(fields, "每行一个关键词，按字面匹配，仅保存在本机。")
                    titles = keywords(fields, "标题关键词", draft.titles)
                    authors = keywords(fields, "UP 主名称关键词", draft.authors)
                    fields.visibility = if (check.isChecked) View.VISIBLE else View.GONE
                    check.setOnCheckedChangeListener { _, enabled -> fields.visibility = if (enabled) View.VISIBLE else View.GONE }
                }
                Enhancement.DEFAULT_PLAYBACK_SPEED -> {
                    val speeds = RadioGroup(context).apply { orientation = LinearLayout.VERTICAL }
                    for (percent in speedPercents) {
                        val radio = RadioButton(context).apply {
                            id = View.generateViewId()
                            text = speedLabel(percent)
                            minHeight = dp(48)
                            buttonTintList = buttonColors
                            setOnClickListener { speed = percent }
                        }
                        speeds.addView(radio, -1, -2)
                        if (percent == speed) speeds.check(radio.id)
                    }
                    form.addView(speeds, -1, -2)
                    speeds.visibility = if (check.isChecked) View.VISIBLE else View.GONE
                    check.setOnCheckedChangeListener { _, enabled -> speeds.visibility = if (enabled) View.VISIBLE else View.GONE }
                }
                else -> Unit
            }
        }
        AlertDialog.Builder(activity, style).setTitle(group.title)
            .setView(ScrollView(context).apply { addView(form) })
            .setNegativeButton("取消", null)
            .setNeutralButton("重置本组") { _, _ -> update(draft.reset(group)) }
            .setPositiveButton("确定") { _, _ ->
                val selected = draft.selected - toggles.keys + toggles.filterValues { it.isChecked }.keys
                update(draft.copy(
                    selected = selected, speed = speed,
                    titles = titles?.let { keywordSet(it.text.toString()) } ?: draft.titles,
                    authors = authors?.let { keywordSet(it.text.toString()) } ?: draft.authors,
                ))
            }.open()
    }
    if (supported) {
        section("漫游增强")
        val master = toggle("启用漫游增强", draft.active)
        note(column, if (hostBuild == null) "这里只预览设置。增强功能仅在 9.24.0 集成版生效。"
            else "点分组选择功能。应用后重新打开页面，首页、开屏和 P2P 设置建议重启客户端。")
        val groups = form().apply { setPadding(0, 0, 0, 0) }
        column.addView(groups, -1, -2)
        for (group in Group.entries) {
            val button = Button(context, null, android.R.attr.borderlessButtonStyle).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                minHeight = dp(52)
                setTextColor(accent)
            }
            fun refresh() {
                val count = draft.selected.count { it.group == group }
                button.text = if (count == 0) group.title else "${group.title} · 已选 $count 项"
            }
            refresh()
            button.setOnClickListener { editGroup(group) { draft = it; refresh() } }
            groups.addView(button, -1, -2)
        }
        groups.visibility = if (master.isChecked) View.VISIBLE else View.GONE
        master.setOnCheckedChangeListener { _, enabled ->
            draft = draft.copy(active = enabled)
            groups.visibility = if (enabled) View.VISIBLE else View.GONE
        }
    }
    fun save(updated: Options) {
        updated.save(prefs)
        if (hostBuild == BUILD_924 && updated.roaming != options.roaming) {
            Toast.makeText(activity, "已保存。重新打开页面生效，首页、开屏和 P2P 建议重启客户端。", Toast.LENGTH_LONG).show()
        }
    }
    builder.setView(ScrollView(context).apply { addView(column) })
        .setNegativeButton("取消", null)
        .setNeutralButton("恢复默认") { _, _ -> save(Options()) }
        .setPositiveButton("应用") { _, _ ->
            val margin = margins.findViewById<RadioButton>(margins.checkedRadioButtonId)?.tag as? Int ?: 16
            save(Options(floating.isChecked, margin, compact.isChecked, reduced.isChecked, immersive.isChecked,
                clearShade?.isChecked ?: options.clearFullscreenShade, draft,
                videoOnRight?.isChecked ?: options.videoOnRight))
        }.open()
}

private fun speedLabel(percent: Int) = (percent / 100f).toString().removeSuffix(".0") + "×"
