package com.redstar.redefinebili

import android.content.Context
import android.content.SharedPreferences
import com.redstar.redefinebili.roaming.Enhancement
import com.redstar.redefinebili.roaming.Group
import com.redstar.redefinebili.roaming.MAX_RULE_TEXT
import com.redstar.redefinebili.roaming.RoamingOptions
import com.redstar.redefinebili.roaming.keywordSet
import com.redstar.redefinebili.roaming.speedPercents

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
    fun save(prefs: SharedPreferences) = writeTo(prefs.edit()).apply()

    fun writeTo(editor: SharedPreferences.Editor): SharedPreferences.Editor =
        editor.putBoolean("dock", floating).putInt("margin", margin)
            .putBoolean("compact", compact).putBoolean("reduce_motion", reduceMotion)
            .putBoolean("player", immersive).putBoolean("clear_fullscreen_shade", clearFullscreenShade)
            .putBoolean("video_on_right", videoOnRight)
            .also(roaming::writeTo)

    // The IPC schema is deliberately flat: a field is also the unit of conflict resolution
    // during upgrades. Do not send the whole preference file (or any host-owned settings).
    fun fields(): Map<String, String> = buildMap {
        put("dock", floating.toString())
        put("margin", margin.toString())
        put("compact", compact.toString())
        put("reduce_motion", reduceMotion.toString())
        put("player", immersive.toString())
        put("clear_fullscreen_shade", clearFullscreenShade.toString())
        put("video_on_right", videoOnRight.toString())
        put("roaming", roaming.active.toString())
        for (option in Enhancement.entries) put(option.key, (option in roaming.selected).toString())
        put(TITLES, roaming.titles.joinToString("\n"))
        put(AUTHORS, roaming.authors.joinToString("\n"))
        put(SPEED, roaming.speed.toString())
    }

    companion object {
        const val TITLES = "home_filter_keywords_title"
        const val AUTHORS = "home_filter_keywords_up"
        const val SPEED = "speed_percent"

        fun read(prefs: SharedPreferences): Options = Options(
            prefs.getBoolean("dock", true), prefs.getInt("margin", 16).coerceIn(0, 24),
            prefs.getBoolean("compact", false), prefs.getBoolean("reduce_motion", false),
            prefs.getBoolean("player", true),
            prefs.getBoolean("clear_fullscreen_shade", true),
            RoamingOptions.read(prefs),
            prefs.getBoolean("video_on_right", false),
        )

        fun fromFields(values: Map<String, String>): Options {
            require(values.keys == Options().fields().keys)
            fun flag(key: String) = values.getValue(key).toBooleanStrict()
            fun words(key: String) = keywordSet(values.getValue(key).also { require(it.length <= MAX_RULE_TEXT) })
            return Options(
                floating = flag("dock"),
                margin = values.getValue("margin").toInt().also { require(it in 0..24) },
                compact = flag("compact"),
                reduceMotion = flag("reduce_motion"),
                immersive = flag("player"),
                clearFullscreenShade = flag("clear_fullscreen_shade"),
                videoOnRight = flag("video_on_right"),
                roaming = RoamingOptions(
                    active = flag("roaming"),
                    selected = Enhancement.entries.filterTo(mutableSetOf()) { flag(it.key) },
                    titles = words(TITLES), authors = words(AUTHORS),
                    speed = values.getValue(SPEED).toInt().also { require(it in speedPercents) },
                ),
            )
        }

        fun defaults(group: Group): Map<String, String> {
            val keys = Enhancement.entries.filter { it.group == group }.mapTo(mutableSetOf()) { it.key }
            if (group == Group.FEED) keys.addAll(listOf(TITLES, AUTHORS))
            if (group == Group.PLAYBACK) keys.add(SPEED)
            return Options().fields().filterKeys { it in keys }
        }
    }
}
