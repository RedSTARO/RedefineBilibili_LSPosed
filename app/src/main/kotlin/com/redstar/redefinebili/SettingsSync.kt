package com.redstar.redefinebili

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
import android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle

internal val hostUri: Uri = Uri.parse("content://${BuildConfig.APPLICATION_ID}.host/snapshot")
internal const val READ = FLAG_GRANT_READ_URI_PERMISSION
internal const val READ_SETTINGS = "read-v1"
internal const val ACK = "received-v1"
internal const val IMPORT = "import"
internal const val VALUES = "values"

private val officialSigner = "93ba270f5521139ecafe4bb638ac5b1198bc548f62d9fd8f8580a079faf5910e"
    .chunked(2).map { it.toInt(16).toByte() }.toByteArray()

/** Only the official client and the locally built, same-signer integration are eligible. */
internal fun Context.trustedClient(pkg: String, uid: Int): Boolean {
    if (pkg != BILI && pkg != INTEGRATED_BILI) return false
    val pm = packageManager
    if (pm.getPackageUid(pkg, 0) != uid) return false
    return pm.checkSignatures(packageName, pkg) == PackageManager.SIGNATURE_MATCH ||
        (pkg == BILI && pm.hasSigningCertificate(pkg, officialSigner, PackageManager.CERT_INPUT_SHA256))
}

/** A grant makes the module visible to an Android 11+ client without modifying its manifest. */
internal fun Context.authorizeClients(): Set<String> = listOf(BILI, INTEGRATED_BILI).filterTo(mutableSetOf()) { pkg ->
    try {
        val uid = packageManager.getPackageUid(pkg, 0)
        if (!trustedClient(pkg, uid)) return@filterTo false
        if (checkUriPermission(hostUri, -1, uid, READ) != PackageManager.PERMISSION_GRANTED) {
            grantUriPermission(pkg, hostUri, READ or FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        checkUriPermission(hostUri, -1, uid, READ) == PackageManager.PERMISSION_GRANTED
    } catch (_: PackageManager.NameNotFoundException) {
        false
    } catch (_: RuntimeException) {
        false
    }
}

internal fun Options.bundle() = Bundle().apply { fields().forEach { (key, value) -> putString(key, value) } }
internal fun Bundle.options(): Options = Options.fromFields(keySet().associateWith { requireNotNull(getString(it)) })

/** Serialize UI writes with one-time import even when the client starts while the page is open. */
internal object SettingsStore {
    private const val EDITED = "sync.edited"
    private const val READER = "sync.reader"
    private const val REVISION = "sync.revision"
    private const val IMPORTED = "sync.imported"

    @Synchronized
    fun snapshot(prefs: SharedPreferences) = Options.read(prefs) to prefs.getString(READER, null)

    @Synchronized
    fun edit(prefs: SharedPreferences, changes: Map<String, String>) {
        val updated = Options.fromFields(Options.read(prefs).fields() + changes)
        val editor = updated.writeTo(prefs.edit()).remove(READER)
            .putLong(REVISION, prefs.getLong(REVISION, 0L) + 1L)
        if (!prefs.getBoolean(IMPORTED, false)) {
            editor.putStringSet(EDITED, prefs.getStringSet(EDITED, emptySet()).orEmpty() + changes.keys)
        }
        check(editor.commit())
    }

    @Synchronized
    fun readForHost(prefs: SharedPreferences, pkg: String, first: Bundle?): Bundle {
        var options = Options.read(prefs)
        if (!prefs.getBoolean(IMPORTED, false)) {
            if (first == null) return Bundle().apply { putBoolean(IMPORT, true) }
            // No editor or arbitrary key/value operations are exposed to the host. A single
            // validated legacy snapshot can only fill fields the user has not yet touched.
            if (!first.isEmpty) {
                val edited = prefs.getStringSet(EDITED, emptySet()).orEmpty()
                val previous = first.options().fields()
                options = Options.fromFields(previous + options.fields().filterKeys { it in edited })
            }
            check(options.writeTo(prefs.edit()).putBoolean(IMPORTED, true).remove(EDITED).commit())
        }
        return Bundle().apply {
            putBundle(VALUES, options.bundle())
            if (prefs.getString(READER, null) != pkg) putString(ACK, prefs.getLong(REVISION, 0L).toString())
        }
    }

    @Synchronized
    fun received(prefs: SharedPreferences, pkg: String, revision: String) {
        // A delayed confirmation for a previous edit must not mark the current one as read.
        if (prefs.getBoolean(IMPORTED, false) && prefs.getLong(REVISION, 0L).toString() == revision) {
            prefs.edit().putString(READER, pkg).apply()
        }
    }
}

/** Private, fixed-URI, grant-only bridge. The manager protocol lives in a separate provider. */
class HostProvider : ContentProvider() {
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val app = requireNotNull(context)
        val pkg = callingPackage
        val uid = Binder.getCallingUid()
        if (pkg == null || app.checkCallingUriPermission(hostUri, READ) != PackageManager.PERMISSION_GRANTED ||
            !app.trustedClient(pkg, uid)) throw SecurityException("Untrusted client")
        if (method == ACK && arg != null && extras == null) {
            SettingsStore.received(app.preferences(), pkg, arg)
            return Bundle.EMPTY
        }
        require(method == READ_SETTINGS && arg == null)
        return SettingsStore.readForHost(app.preferences(), pkg, extras)
    }

    override fun onCreate() = true
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                       selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
