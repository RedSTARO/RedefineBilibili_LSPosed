// SPDX-License-Identifier: MIT · RedSTAR_LSPosed / kit v1
package com.redstar.settings

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.DeadObjectException
import android.os.Process
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal const val THEME = "redstar.theme"
internal const val LAUNCHER = "redstar.launcher"

internal data class ModuleInfo(val pkg: String, val label: String, val version: String, val icon: Bitmap?)

internal fun Context.moduleInfo(app: ApplicationInfo): ModuleInfo {
    val pm = packageManager
    val name = app.loadLabel(pm).toString().lineSequence().first().take(60).ifBlank { app.packageName }
    val icon = try { app.loadIcon(pm).toBitmap(160, 160) } catch (_: RuntimeException) { null }
    return ModuleInfo(app.packageName, name, pm.getPackageInfo(app.packageName, 0).versionName.orEmpty(), icon)
}

internal data class Setting(
    val key: String, val type: String, val group: String, val title: String, val summary: String,
    val value: String, val enabled: Boolean, val options: List<Pair<String, String>>, val limit: Int,
)

internal data class Page(val status: String, val summary: String, val guide: String, val rows: List<Setting>)

internal class ModuleUnavailable(pkg: String) : IllegalStateException("Cannot reach $pkg")

/** Treat a page as data. No deserialization of app classes, code, links or arbitrary Intents. */
internal fun decodePage(json: String): Page {
    require(json.length <= 200_000)
    val page = JSONObject(json)
    require(page.getInt("api") == 1)
    val keys = mutableSetOf<String>()
    val rows = page.getJSONArray("rows")
    require(rows.length() <= 512)
    val values = List(rows.length()) { i ->
        val row = rows.getJSONObject(i)
        val type = row.getString("type")
        val key = if (type == "note") "#note:$i" else row.getString("key")
        require(key.length in 1..160 && keys.add(key))
        val value = row.optString("value")
        val limit = row.optInt("limit", 0)
        val choices = if (type == "choice") row.getJSONArray("options") else JSONArray()
        require(choices.length() <= 100)
        val options = List(choices.length()) { j ->
            val pair = choices.getJSONArray(j)
            pair.getString(0) to pair.getString(1)
        }
        when (type) {
            "toggle" -> require(value == "true" || value == "false")
            "choice" -> require(options.any { it.first == value } && options.distinctBy { it.first }.size == options.size)
            "text" -> require(limit in 1..4096 && value.length <= limit)
            "note", "reset" -> require(value.isEmpty())
            else -> error("Unknown field")
        }
        Setting(key, type, row.getString("group"), row.getString("title"), row.optString("summary"),
            value, row.optBoolean("enabled", false), options, limit)
    }
    return Page(page.getString("status"), page.getString("summary"), page.getString("guide"), values)
}

internal fun request(context: Context, pkg: String, key: String? = null, value: String? = null): Page {
    val authority = "$pkg.redstar.settings"
    val pm = context.packageManager
    val owner = requireNotNull(pm.resolveContentProvider(authority, 0))
    val info = requireNotNull(owner.applicationInfo)
    if (owner.packageName != pkg || !owner.exported ||
        pm.checkSignatures(info.uid, Process.myUid()) != PackageManager.SIGNATURE_MATCH) {
        throw SecurityException("Untrusted settings provider")
    }
    val uri = Uri.parse("content://$authority")
    val resolver = context.contentResolver
    fun call(method: String, arg: String? = null, extras: Bundle? = null): String? {
        // An unstable client keeps a module crash from taking down its caller.
        return try {
            val client = resolver.acquireUnstableContentProviderClient(uri) ?: throw ModuleUnavailable(pkg)
            client.use {
                client.call(method, arg, extras)?.getString("page")
            }
        } catch (_: DeadObjectException) { null }
    }
    fun read() = decodePage(checkNotNull(call("read") ?: call("read")) { "$pkg returned no settings" })
    if (key == null) return read()
    val body = call("write", key, Bundle().apply { putString("value", requireNotNull(value)) })
    if (body != null) return decodePage(body)
    // The write may have been applied. Never replay it (particularly a reset); confirm by reading.
    val current = read()
    check(current.rows.any { it.key == key && it.type != "reset" && it.value == value })
    return current
}

/** Serialize each module's own reads and edits. A stalled module must not block another. */
internal class SettingsModel(private val app: Application) : AndroidViewModel(app) {
    private val gates = mutableMapOf<String, Mutex>()
    private var generation = 0
    var savedKey by mutableStateOf<String?>(null)
        private set
    var target by mutableStateOf("")
        private set
    var page by mutableStateOf<Page?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    fun load(pkg: String) {
        if (pkg != target) {
            target = pkg
            page = null
            savedKey = null
        }
        submit(pkg)
    }

    fun change(pkg: String, key: String, value: String) {
        if (pkg != target || busy) return
        savedKey = null
        submit(pkg, key, value)
    }

    fun clearSavedKey() { savedKey = null }

    private fun submit(pkg: String, key: String? = null, value: String? = null) {
        val ticket = ++generation
        val gate = gates.getOrPut(pkg) { Mutex() }
        busy = true
        error = null
        viewModelScope.launch {
            try {
                val result = gate.withLock {
                    if (key == null && ticket != generation) return@launch
                    withContext(Dispatchers.IO) { request(app, pkg, key, value) }
                }
                if (pkg == target && key != null) savedKey = key
                if (ticket == generation) page = result
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (ticket == generation) {
                    error = when {
                        e is ModuleUnavailable -> "系统未能启动模块。请打开独立设置后返回，或在系统设置中允许该模块自启动。"
                        e is SecurityException -> "无法访问设置。请检查应用签名与授权。"
                        key != null -> "未能确认保存结果，请刷新后重试。"
                        else -> "暂时无法读取设置，请确认模块仍已安装并支持当前接口。"
                    }
                    if (key == null) page = null
                }
            } finally {
                if (ticket == generation) busy = false
            }
        }
    }
}
