package com.redstar.redefinebili.roaming

import android.content.SharedPreferences
import com.redstar.redefinebili.optional
import java.lang.reflect.Executable
import java.lang.reflect.Method
import java.lang.reflect.Modifier

internal typealias Before = (Any?, List<Any?>) -> Array<Any?>?
internal typealias After = (Any?, List<Any?>, Any?) -> Any?

/** Probe complete signatures before installing a hook. Never retry registration or a host call. */
internal fun <T : Any> matchHost(vararg candidates: () -> T): T {
    require(candidates.isNotEmpty())
    for (index in 0 until candidates.lastIndex) {
        try {
            return candidates[index]()
        } catch (failure: Throwable) {
            when (failure) {
                is ClassNotFoundException, is NoSuchFieldException, is NoSuchMethodException,
                is ClassCastException, is IllegalArgumentException, is NoSuchElementException, is LinkageError -> continue
                else -> throw failure
            }
        }
    }
    return candidates.last().invoke() // Let the feature's section report a final mismatch.
}

/** The framework call is outside both exception guards. Never replay a failed host operation. */
internal class PresentationHook(
    target: Executable,
    private val active: () -> Boolean,
    private val before: Before? = null,
    private val after: After? = null,
) {
    private val parameters = target.parameterTypes
    private val boxed = parameters.map { it.boxed() }
    private val resultType = (target as? Method)?.returnType
    private val boxedResult = resultType?.boxed()
    private val label = "enhancement ${target.declaringClass.simpleName}.${target.name}"

    fun call(receiver: Any?, args: List<Any?>, proceed: (Array<Any?>?) -> Any?): Any? {
        if (!active()) return proceed(null)
        val replacement = if (before == null) null else optional(label) {
            before.invoke(receiver, args)?.takeIf { values ->
                values.size == parameters.size && values.indices.all { i ->
                    if (values[i] == null) !parameters[i].isPrimitive else boxed[i].isInstance(values[i])
                }
            }
        }
        val result = proceed(replacement)
        if (after == null) return result
        var output = result
        optional(label) {
            val changed = after.invoke(receiver, args, result)
            if ((changed == null && resultType?.isPrimitive == false) || boxedResult?.isInstance(changed) == true) {
                output = changed
            }
        }
        return output
    }

    private fun Class<*>.boxed() = if (isPrimitive) kotlin.javaObjectType else this
}

/** One process-local preference snapshot. Installation and preference changes run on the main thread. */
internal class RoamingHooks(
    val loader: ClassLoader,
    private val intercept: (Executable, PresentationHook) -> Unit,
) : SharedPreferences.OnSharedPreferenceChangeListener {
    @Volatile private var options = RoamingOptions()
    private val requested = mutableSetOf<Enhancement>()
    private val installed = mutableSetOf<Executable>()

    fun start(prefs: SharedPreferences) {
        prefs.registerOnSharedPreferenceChangeListener(this)
        onSharedPreferenceChanged(prefs, null)
    }

    override fun onSharedPreferenceChanged(prefs: SharedPreferences, key: String?) {
        optional("roaming preferences") { update(RoamingOptions.read(prefs)) }
    }

    internal fun update(fresh: RoamingOptions) {
        if (fresh == options) return
        options = fresh
        if (!fresh.active) return
        // Visit a group only for newly requested options. A shared target (e.g. a list builder)
        // is registered once and keeps checking all its flags, not just the first selection.
        val groups = fresh.selected.filter { requested.add(it) }.mapTo(mutableSetOf()) { it.group }
        for (group in groups) {
            section(group.title) {
                when (group) {
                    Group.HOME -> installHome()
                    Group.FEED -> {
                        installFeed()
                        installLive()
                    }
                    Group.DETAIL -> {
                        installDetail()
                        installFavorite()
                    }
                    Group.PLAYBACK -> {
                        installStoryRoutes()
                        installUploadPreference()
                        installPlayback()
                        installSubtitle()
                    }
                    Group.SHARE -> {
                        installShare()
                        installComments()
                    }
                }
            }
        }
    }

    fun type(name: String): Class<*> = Class.forName(name, false, loader)
    fun section(label: String, action: () -> Unit) { optional(label, action) }
    fun enabled(option: Enhancement) = options.enabled(option)
    fun feedTitles() = options.titles
    fun feedAuthors() = options.authors
    fun defaultSpeed() = options.speed / 100f

    fun before(target: Executable, vararg options: Enhancement, transform: Before) =
        install(target, options, before = transform)

    fun after(target: Executable, vararg options: Enhancement, transform: After) =
        install(target, options, after = transform)

    private fun install(target: Executable, flags: Array<out Enhancement>, before: Before? = null, after: After? = null) {
        require(flags.isNotEmpty() && !Modifier.isAbstract(target.modifiers))
        if (flags.none(::enabled) || !installed.add(target)) return
        val active = { flags.any { enabled(it) } }
        intercept(target, PresentationHook(target, active, before, after))
    }
}
