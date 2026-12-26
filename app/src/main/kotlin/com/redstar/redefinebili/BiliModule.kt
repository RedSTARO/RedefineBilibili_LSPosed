package com.redstar.redefinebili

import android.app.Activity
import android.app.Application
import android.app.Instrumentation
import android.content.pm.ApplicationInfo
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
                            Log.i(LOG_TAG, "module=$MODULE_VERSION host=$owner " +
                                "target=${app.applicationInfo.targetSdkVersion} sdk=${Build.VERSION.SDK_INT} " +
                                "process64=${Process.is64Bit()} framework=$frameworkName/$frameworkVersion")
                        }
                        // Roaming hooks match the real host classes and methods themselves.
                        register("roaming") { installRoaming(loader, app) }
                        optional("retire old shortcut") { retireSettingsShortcut(app) }
                        var module: ApplicationInfo? = null
                        register("settings identity") { module = moduleApplicationInfo }
                        optional("settings sync") { pages.sync(app, module) }
                    }
                }
                result
            }
            registered = true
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
    var installed = false
        private set
    private val bindings = mutableMapOf<Activity, WindowBinding>()
    private var settings: HostSettings? = null

    /** Live touch delegate for the resumed main page, used by the dispatch hook. */
    fun dockTouch(activity: Activity): DockTouchDelegate? = bindings[activity]?.touchDelegate()

    fun install(app: Application): Boolean {
        if (installed || app.packageName != owner || Application.getProcessName() != processName) return false
        app.registerActivityLifecycleCallbacks(this)
        installed = true
        return true
    }

    fun sync(app: Application, module: ApplicationInfo?) {
        settings = HostSettings(app, module).also { it.refresh() }
    }

    override fun onActivityCreated(page: Activity, state: Bundle?) = Unit

    override fun onActivityResumed(page: Activity) {
        if (!installed || page.packageName != owner || !supportsPage(page.javaClass)) return
        optional("attach") {
            settings?.refresh()
            bindings.getOrPut(page) { WindowBinding(page, HostViews(page)) }.start()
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
