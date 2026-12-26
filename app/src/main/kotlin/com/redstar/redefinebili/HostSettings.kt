package com.redstar.redefinebili

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ShortcutManager
import android.database.ContentObserver
import android.os.Bundle
import android.os.Process
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Remove only our former dynamic entry and disable any user-pinned copies. */
internal fun retireSettingsShortcut(app: Context) {
    val manager = app.getSystemService(ShortcutManager::class.java) ?: return
    val ids = listOf("redstar.redefinebili.settings")
    manager.removeDynamicShortcuts(ids)
    manager.disableShortcuts(ids, "请从 RedefineBili 模块或 RedSTAR 打开设置")
}

/** One observer per host process. No IPC in layout, hook callbacks or on the main thread. */
internal class HostSettings(private val app: Context, private val module: ApplicationInfo?) {
    private val worker = Executors.newSingleThreadExecutor()
    private val queued = AtomicBoolean()
    private val resolver = app.contentResolver
    private val observer = object : ContentObserver(null) {
        override fun onChange(selfChange: Boolean) = refresh()
    }
    private var observing = false

    fun refresh() {
        if (!queued.compareAndSet(false, true)) return
        worker.execute {
            queued.set(false)
            optional("settings snapshot") { sync() }
        }
    }

    private fun sync() {
        val pm = app.packageManager
        if (app.checkUriPermission(hostUri, Process.myPid(), Process.myUid(), READ) != PackageManager.PERMISSION_GRANTED) return
        val provider = pm.resolveContentProvider(requireNotNull(hostUri.authority), 0) ?: return
        val pkg = BuildConfig.APPLICATION_ID
        if (provider.packageName != pkg || provider.exported) return
        // Framework installations identify the exact installed module UID. An embedded build
        // has no installed-module UID, but its separate settings APK must have the host signer.
        if ((module?.packageName != pkg || module.uid != provider.applicationInfo?.uid) &&
            pm.checkSignatures(app.packageName, pkg) != PackageManager.SIGNATURE_MATCH) return
        if (!observing) {
            optional("persist settings grant") { resolver.takePersistableUriPermission(hostUri, READ) }
            optional("observe settings") {
                resolver.registerContentObserver(hostUri, false, observer)
                observing = true
            }
        }
        val client = resolver.acquireUnstableContentProviderClient(hostUri) ?: return
        client.use {
            val revision = receiveSettings(app.preferences()) { first -> client.call(READ_SETTINGS, null, first) }
            if (revision != null) client.call(ACK, revision, null)
        }
    }
}

/** Keep the old private file as the last good snapshot so both existing listeners still work. */
internal fun receiveSettings(prefs: SharedPreferences, read: (Bundle?) -> Bundle?): String? {
    val result = read(null) ?: return null
    val previous = Options.read(prefs)
    val response = if (result.getBoolean(IMPORT)) {
        read(if (prefs.all.isEmpty()) Bundle() else previous.bundle()) ?: return null
    } else result
    val fresh = response.getBundle(VALUES)?.options() ?: return null
    if (fresh != previous && !fresh.writeTo(prefs.edit()).commit()) return null
    return response.getString(ACK)
}
