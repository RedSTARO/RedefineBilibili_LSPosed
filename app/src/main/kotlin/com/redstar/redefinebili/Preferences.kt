package com.redstar.redefinebili

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import kotlin.math.roundToInt

internal const val PREFS = "redstar.redefinebili.ui"
internal fun Context.preferences(): SharedPreferences = getSharedPreferences(PREFS, Context.MODE_PRIVATE)

internal data class Options(
    val floating: Boolean = true,
    val margin: Int = 16,
    val compact: Boolean = false,
    val reduceMotion: Boolean = false,
    val immersive: Boolean = true,
    val videoOnRight: Boolean = false,
) {
    fun save(prefs: SharedPreferences) {
        prefs.edit().putBoolean("dock", floating).putInt("margin", margin)
            .putBoolean("compact", compact).putBoolean("reduce_motion", reduceMotion)
            .putBoolean("player", immersive)
            .putBoolean("video_on_right", videoOnRight).apply()
    }

    companion object {
        fun read(prefs: SharedPreferences): Options = Options(
            prefs.getBoolean("dock", true), prefs.getInt("margin", 16).coerceIn(0, 24),
            prefs.getBoolean("compact", false), prefs.getBoolean("reduce_motion", false),
            prefs.getBoolean("player", true),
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
    val column = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(24), 0, dp(24), dp(8))
    }
    fun section(label: String) = column.addView(TextView(context).apply {
        text = label
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(accent)
        setPadding(0, dp(16), 0, dp(6))
        isAccessibilityHeading = true
    })
    fun toggle(label: String, initial: Boolean) = Switch(context).apply {
        text = label
        textSize = 16f
        isChecked = initial
        minHeight = dp(52)
        thumbTintList = buttonColors
        trackTintList = buttonColors.withAlpha(104)
        switchPadding = dp(12)
        gravity = Gravity.CENTER_VERTICAL
        column.addView(this, -1, -2)
    }
    section("悬浮导航")
    val floating = toggle("启用悬浮底栏", options.floating)
    val compact = toggle("紧凑样式", options.compact)
    val reduced = toggle("减少动态效果", options.reduceMotion)
    val margins = RadioGroup(context).apply {
        orientation = LinearLayout.HORIZONTAL
        for (value in listOf(8, 16, 24)) {
            addView(RadioButton(context).apply {
                id = View.generateViewId()
                text = value.toString()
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
    val videoOnRight = if (supported) toggle("横屏分栏：左详情，右视频", options.videoOnRight) else null
    builder.setView(ScrollView(context).apply { addView(column) })
        .setNegativeButton("取消", null)
        .setNeutralButton("恢复默认") { _, _ -> Options().save(prefs) }
        .setPositiveButton("应用") { _, _ ->
            val margin = margins.findViewById<RadioButton>(margins.checkedRadioButtonId)?.tag as? Int ?: 16
            Options(floating.isChecked, margin, compact.isChecked, reduced.isChecked, immersive.isChecked,
                videoOnRight?.isChecked ?: options.videoOnRight).save(prefs)
        }.show().apply {
            for (which in listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL)) {
                getButton(which).setTextColor(accent)
            }
        }
}
