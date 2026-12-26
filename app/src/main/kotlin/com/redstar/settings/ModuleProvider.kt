// SPDX-License-Identifier: MIT · RedSTAR_LSPosed / kit v1
package com.redstar.settings

import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process
import org.json.JSONArray
import org.json.JSONObject

/** The real settings activity and both non-launcher intent filters stay enabled. */
object Launcher {
    private fun alias(context: Context) = ComponentName(context.packageName, "${context.packageName}.RedStarLauncher")

    fun visible(context: Context): Boolean {
        val pm = context.packageManager
        val component = alias(context)
        val info = pm.getActivityInfo(component, PackageManager.MATCH_DISABLED_COMPONENTS)
        check(info.targetActivity != null)
        return when (pm.getComponentEnabledSetting(component)) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> info.enabled
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            else -> false
        }
    }

    fun setVisible(context: Context, visible: Boolean) {
        if (visible(context) == visible) return
        val state = if (visible) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        context.packageManager.setComponentEnabledSetting(alias(context), state, PackageManager.DONT_KILL_APP)
        check(visible(context) == visible)
    }
}

/** One snapshot. A write is resolved against a fresh snapshot, never a key supplied to a prefs file. */
class SettingsPage(
    private val summary: String,
    private val guide: String,
    private val status: String = "模块设置",
    build: SettingsPage.() -> Unit,
) {
    private val rows = JSONArray()
    private val actions = mutableMapOf<String, (String) -> Unit>()

    init { build() }

    private fun field(
        type: String, key: String, group: String, title: String, summary: String,
        value: String, enabled: Boolean, action: (String) -> Unit,
    ): JSONObject {
        require(rows.length() < 512 && key.length in 1..160 && key !in actions && !key.startsWith("#note:"))
        actions[key] = { require(enabled); action(it) }
        return JSONObject().put("type", type).put("key", key).put("group", group)
            .put("title", title).put("summary", summary).put("value", value).put("enabled", enabled)
            .also { rows.put(it) }
    }

    fun toggle(key: String, group: String, title: String, checked: Boolean, summary: String = "",
               enabled: Boolean = true, change: (Boolean) -> Unit) {
        field("toggle", key, group, title, summary, checked.toString(), enabled) { change(it.toBooleanStrict()) }
    }

    fun choice(key: String, group: String, title: String, value: String, options: Map<String, String>,
               summary: String = "", enabled: Boolean = true, change: (String) -> Unit) {
        require(options.size <= 100 && value in options)
        val entries = JSONArray()
        options.forEach { (id, label) -> entries.put(JSONArray().put(id).put(label)) }
        field("choice", key, group, title, summary, value, enabled) {
            require(it in options); change(it)
        }.put("options", entries)
    }

    fun text(key: String, group: String, title: String, value: String, summary: String = "",
             enabled: Boolean = true, limit: Int = 2048, change: (String) -> Unit) {
        require(limit in 1..4096 && value.length <= limit)
        field("text", key, group, title, summary, value, enabled) {
            require(it.length <= limit); change(it)
        }.put("limit", limit)
    }

    fun reset(key: String, group: String, title: String, action: () -> Unit) {
        field("reset", key, group, title, "", "", true) { require(it == "reset"); action() }
    }

    fun note(group: String, title: String, summary: String = "") {
        require(rows.length() < 512)
        rows.put(JSONObject().put("type", "note").put("group", group).put("title", title).put("summary", summary))
    }

    internal fun common(context: Context) {
        val display = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
        val themes = linkedMapOf("SYSTEM" to "跟随系统", "LIGHT" to "浅色", "DARK" to "深色")
        choice("redstar.theme", "更多", "外观", display.getString("theme", null)?.takeIf { it in themes }
            ?: "SYSTEM", themes) { display.edit().putString("theme", it).apply() }
        toggle("redstar.launcher", "更多", "显示桌面图标", Launcher.visible(context),
            "隐藏后仍可从 RedSTAR 或 LSPosed 打开") { Launcher.setVisible(context, it) }
    }

    internal fun update(key: String, value: String) = requireNotNull(actions[key]).invoke(value)

    internal fun json(): String = JSONObject().put("api", 1).put("summary", summary).put("status", status)
        .put("guide", guide).put("rows", rows).toString().also { check(it.length <= 200_000) }
}

/** Export only typed settings, never arbitrary prefs, Intents, shell commands or hook control. */
abstract class ModuleProvider : ContentProvider() {
    protected abstract fun settings(context: Context): SettingsPage

    @Synchronized
    final override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val app = requireNotNull(context)
        val uid = Binder.getCallingUid()
        if (uid != Process.myUid() && (callingPackage != "com.redstar.lsposed" ||
                app.packageManager.checkSignatures(uid, Process.myUid()) != PackageManager.SIGNATURE_MATCH)) {
            throw SecurityException("Untrusted settings client")
        }
        val token = Binder.clearCallingIdentity()
        return try {
            fun snapshot() = settings(app).apply { common(app) }
            when (method) {
                "read" -> Unit
                "write" -> snapshot().update(requireNotNull(arg), requireNotNull(extras?.getString("value")))
                else -> throw IllegalArgumentException("Unsupported settings method")
            }
            Bundle().apply { putString("page", snapshot().json()) }
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    final override fun onCreate() = true
    final override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                             selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    final override fun getType(uri: Uri): String? = null
    final override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    final override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    final override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
