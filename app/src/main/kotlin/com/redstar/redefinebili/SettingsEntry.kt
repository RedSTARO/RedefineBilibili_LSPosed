package com.redstar.redefinebili

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.util.Log

/** No extra exported component in the host, and no dependency on a visible tab. */
internal object SettingsEntry {
    const val ID = "redstar.redefinebili.settings"
    private const val ACTION = "$BILI.REDEFINE_BILI_SETTINGS"
    private const val LABEL = "模块设置"

    fun publish(page: Activity, owner: String) {
        if (page.packageName != owner) return
        val launcher = page.packageManager.getLaunchIntentForPackage(owner)?.component ?: return
        if (launcher != page.componentName) return
        publish(page, launcher)
    }

    /** Publishes at application creation like the sibling module, and re-adds whenever it was evicted. */
    internal fun publish(context: Context, launcher: ComponentName) {
        if (launcher.packageName != context.packageName) return
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return
        val existing = manager.dynamicShortcuts.firstOrNull { it.id == ID }
        if (existing != null && existing.activity == launcher && existing.shortLabel == LABEL &&
            existing.intent?.action == ACTION
        ) return
        val shortcut = ShortcutInfo.Builder(context, ID).setActivity(launcher)
            .setShortLabel(LABEL).setLongLabel("RedefineBili 设置").setRank(0)
            .setIcon(Icon.createWithResource(context, context.applicationInfo.icon))
            .setIntent(Intent(ACTION).setComponent(launcher).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP))
            .build()
        // Never displace a host shortcut; a trimmed one is re-added on the next attempt.
        if (existing == null &&
            (manager.dynamicShortcuts + manager.manifestShortcuts).count { it.activity == launcher } >=
            manager.maxShortcutCountPerActivity
        ) {
            Log.w(LOG_TAG, "Module settings shortcut deferred by host shortcuts")
            return
        }
        if (manager.addDynamicShortcuts(listOf(shortcut))) Log.i(LOG_TAG, "Module settings shortcut registered")
        else Log.w(LOG_TAG, "Module settings shortcut deferred")
    }

    fun consume(intent: Intent?, owner: String): Boolean {
        if (intent?.action != ACTION || intent.component?.packageName != owner ||
            intent.component?.className != MAIN ||
            intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return false
        intent.action = Intent.ACTION_MAIN
        intent.addCategory(Intent.CATEGORY_LAUNCHER)
        return true
    }
}
