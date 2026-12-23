package com.redstar.redefinebili

import android.app.Activity
import android.app.Application
import android.app.Instrumentation
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.util.Log
import android.view.MotionEvent
import com.redstar.redefinebili.navigation.DockTouchDelegate
import com.redstar.redefinebili.roaming.RoamingHooks
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import io.github.libxposed.api.error.XposedFrameworkError
import java.lang.reflect.Constructor

/** The framework API is compileOnly. Keep all references here, outside the standalone preview. */
class BiliModule : XposedModule() {
    private var process: String? = null
    private var registered = false
    // SharedPreferences holds listeners weakly. Keep it alive for the lifetime of the host process.
    private var roaming: RoamingHooks? = null

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        if (!param.isSystemServer) process = param.processName
    }

    override fun onPackageReady(param: PackageReadyParam) {
        val mainProcess = process ?: return
        val owner = param.packageName
        if (registered || !inScope(owner, mainProcess, param.isFirstPackage)) return
        val info = optional("Application identity") { param.applicationInfo } ?: return
        if (info.packageName != owner || info.processName != mainProcess) return
        val loader = optional("Host loader") { param.classLoader } ?: return
        if (optional("Host identity") { isBiliHost(loader) } != true) return
        val pages = HostPages(owner, mainProcess)
        register("lifecycle") {
            val target = Instrumentation::class.java.getMethod("callApplicationOnCreate", Application::class.java)
            hook(target).intercept { chain ->
                // Host exceptions must propagate unchanged. Never invoke proceed twice on a failure.
                val result = chain.proceed()
                val app = chain.getArg(0) as? Application
                if (app != null && app.packageName == owner && !pages.installed) {
                    val installed = optional("application") { pages.install(app) }
                    if (installed == true) {
                        optional("module identity") {
                            Log.i(LOG_TAG, "module=$MODULE_VERSION host=${pages.hostVersion} " +
                                "target=${app.applicationInfo.targetSdkVersion} sdk=${Build.VERSION.SDK_INT} " +
                                "process64=${Process.is64Bit()} framework=$frameworkName/$frameworkVersion")
                        }
                        if (pages.build == BUILD_924) register("roaming") { installRoaming(loader, app) }
                        // Mirror the sibling module: publish the long-press settings entry at creation.
                        optional("settings shortcut") { pages.launcher(app)?.let { SettingsEntry.publish(app, it) } }
                    }
                }
                result
            }
            registered = true
        }
        if (registered) register("settings intents") {
            // Android 15+ can deliver via the public ComponentCaller overload without calling
            // the old overload. Normalize the action once even if one delegates to the other.
            val deliveries = Instrumentation::class.java.methods.filter { method ->
                val types = method.parameterTypes
                method.name == "callActivityOnNewIntent" && types.size in 2..3 &&
                    types[0] == Activity::class.java && types[1] == Intent::class.java &&
                    (types.size == 2 || types[2].name == "android.app.ComponentCaller")
            }
            for (target in deliveries) register("settings intent/${target.parameterCount}") {
                hook(target).intercept { chain ->
                    val page = chain.getArg(0) as? Activity
                    val intent = chain.getArg(1) as? Intent
                    if (page != null) optional("shortcut delivery") { pages.onNewIntent(page, intent) }
                    chain.proceed()
                }
            }
        }
        if (registered) register("dock taps") { observeDockTaps(loader, pages) }
    }

    /** The floating row follows a landing finger on wide screens; host dispatch stays untouched. */
    private fun observeDockTaps(loader: ClassLoader, pages: HostPages) {
        val main = loader.loadClass(MAIN).asSubclass(Activity::class.java)
        val method = try {
            main.getDeclaredMethod("dispatchTouchEvent", MotionEvent::class.java)
        } catch (e: NoSuchMethodException) {
            Activity::class.java.getMethod("dispatchTouchEvent", MotionEvent::class.java)
        }
        require(method.returnType == Boolean::class.javaPrimitiveType)
        hook(method).intercept { chain ->
            val event = chain.getArg(0) as? MotionEvent ?: return@intercept chain.proceed()
            val action = event.actionMasked
            val dock = (chain.thisObject as? Activity)?.let(pages::dockTouch)
            if (dock == null) return@intercept chain.proceed()
            dock.beforeTouch(event)
            // Never replace, dispatch again, or consume any part of the host's gesture.
            val result = chain.proceed()
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) dock.afterTouch()
            result
        }
    }

    private fun installRoaming(loader: ClassLoader, app: Application) {
        if (roaming != null) return
        val adapters = RoamingHooks(loader) { target, adapter ->
            register("enhancement ${target.name}") {
                val constructor = target is Constructor<*>
                hook(target).intercept { call ->
                    adapter.call(if (constructor) null else call.thisObject, call.args) { args ->
                        if (args == null) call.proceed() else call.proceed(args)
                    }
                }
            }
        }
        roaming = adapters
        adapters.start(app.preferences())
    }

    private fun register(name: String, install: () -> Unit) {
        try {
            optional(name, install)
        } catch (e: XposedFrameworkError) {
            Log.w(LOG_TAG, "$name unavailable: ${e.javaClass.simpleName}")
        }
    }
}

private class HostPages(private val owner: String, private val processName: String) : Application.ActivityLifecycleCallbacks {
    var build = 0L
        private set
    var installed = false
        private set
    var hostVersion: String? = null
        private set
    private val bindings = mutableMapOf<Activity, WindowBinding>()

    /** Live touch delegate for the resumed main page, used by the dispatch hook. */
    fun dockTouch(activity: Activity): DockTouchDelegate? = bindings[activity]?.touchDelegate()

    fun install(app: Application): Boolean {
        if (installed || app.packageName != owner || Application.getProcessName() != processName) return false
        val info = app.packageManager.getPackageInfo(owner, 0)
        if (info.packageName != owner) return false
        val candidate = info.longVersionCode
        if (!supportsHostBuild(owner, candidate)) return false
        build = candidate
        hostVersion = "${info.versionName}/$build"
        app.registerActivityLifecycleCallbacks(this)
        installed = true
        return true
    }

    fun onNewIntent(page: Activity, intent: Intent?) {
        if (!installed || page.packageName != owner || page.javaClass.name != MAIN ||
            !SettingsEntry.consume(intent, owner)) return
        page.window.decorView.post {
            optional("settings") {
                page.getSystemService(android.content.pm.ShortcutManager::class.java)
                    ?.reportShortcutUsed(SettingsEntry.ID)
            }
            optional("settings dialog") { showSettings(page, build) }
        }
    }

    /** The desktop launch component of the integrated package. */
    fun launcher(app: Application): ComponentName? =
        app.packageManager.getLaunchIntentForPackage(owner)?.component?.takeIf { it.packageName == owner }

    override fun onActivityCreated(page: Activity, state: Bundle?) {
        if (state == null) optional("shortcut delivery") { onNewIntent(page, page.intent) }
    }

    override fun onActivityResumed(page: Activity) {
        if (!installed || page.packageName != owner ||
            !supportsPage(owner, build, page.javaClass.name)) return
        optional("attach") {
            val onFocus: (() -> Unit)? = if (page.javaClass.name == MAIN) {
                { SettingsEntry.publish(page, owner) }
            } else null
            bindings.getOrPut(page) { WindowBinding(page, HostViews(page, build), onFocus) }.start()
        }
    }

    override fun onActivityPaused(page: Activity) {
        optional("pause") { bindings.remove(page)?.stop() }
    }

    override fun onActivityDestroyed(page: Activity) = onActivityPaused(page)
    override fun onActivityStarted(page: Activity) = Unit
    override fun onActivityStopped(page: Activity) = Unit
    override fun onActivitySaveInstanceState(page: Activity, state: Bundle) = Unit
}
