package com.redstar.redefinebili.roaming

import android.os.Looper
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.redstar.redefinebili.roaming.Enhancement.NUMBER_FORMAT
import com.redstar.redefinebili.roaming.Enhancement.TIME_AIRBORNE
import java.lang.reflect.Modifier

private const val COMMENT = "com.bilibili.app.comment3"
private const val THESEUS = "com.bilibili.ship.theseus"
private const val SERVICE = "$THESEUS.united.page.comment.TheseusCommentService"

internal fun RoamingHooks.installComments() {
    section("UGC comment time links") {
        val links = CommentTimeLinks(::type)
        before(links.setter, TIME_AIRBORNE, transform = links::arguments)
    }
    section("creator search counts") {
        val card = CommentCreatorCounts(::type)
        val firstLine = card.holder.commentField("f", TextView::class.java)
        after(card.formatter, NUMBER_FORMAT) { holder, _, result ->
            if (Looper.myLooper() != Looper.getMainLooper()) return@after result
            val text = card.expand(holder, result) ?: return@after result
            val label = firstLine.get(holder) as? TextView ?: return@after result
            // Both descriptions use 12sp. Reserve avatar + margins + the follow button in 3AS.xml.
            val metrics = label.resources.displayMetrics
            val width = (label.parent as? View)?.width?.takeIf { it > 0 } ?: metrics.widthPixels
            text.takeIf { label.paint.measureText(it) <= width - 175 * metrics.density } ?: result
        }
    }
    // Comment3's three native action bar layouts. The later two measure the label after this bind.
    section("comment likes") { commentLikes("etv", "p2v", "a", "c", null) }
    section("comment likes next") { commentLikes("byw", "v8w", "b", "g", "f") }
    section("comment likes experiment 3") { commentLikes("i0x", "hbw", "c", "f", "e") }
}

/** The legacy Theseus UI maps one flag to the Comment3 rich-text timestamp style and handler.
 * Restrict it to a known UGC binding. Leave duration checks, click dispatch and playback untouched. */
internal class CommentTimeLinks(type: (String) -> Class<*>) {
    private val fragment = type("$COMMENT.ui.CommentV3FragmentImpl")
    private val handler = type("$SERVICE\$TheseusCommentExternalHandler")
    private val service = type(SERVICE)
    private val config = type("$SERVICE\$e\$b")
    private val provider = type("$THESEUS.ugc.UGCCommentProvider\$provideCommentData\$1")
        .asSubclass(type("$SERVICE\$e"))
    private val source = handler.commentField("c", service)
    private val current = handler.commentField("b", config)
    private val duration = config.commentField("d", Long::class.java)
    private val data = service.commentField("j", type("$SERVICE\$e"))
    private val pages = provider.commentField("d", List::class.java)
    // Both setters can exist with identical JVM descriptors. Match the handler and
    // its UGC archive together before choosing the timestamp flag, never by name alone.
    private val binding = run {
        fun resolve(events: String, archive: String, method: String) = run {
            val api = type(events)
            require(api.isAssignableFrom(handler))
            val external = fragment.commentField("R", api)
            val state = provider.commentField("a", type(archive))
            val setter = fragment.getDeclaredMethod(method, Boolean::class.java)
            require(setter.returnType == Void.TYPE && !Modifier.isStatic(setter.modifiers))
            Triple(external, state, setter)
        }
        matchHost({ resolve("idw", "osa", "Ff") }, { resolve("cov", "x2a", "Hf") })
    }
    private val external = binding.first
    private val archive = binding.second
    private val interaction = archive.type.commentField("p", Boolean::class.java)
    val setter = binding.third

    fun arguments(receiver: Any?, args: List<Any?>): Array<Any?>? {
        if (receiver?.javaClass != fragment || args.singleOrNull() != false) return null
        val events = external.get(receiver) ?: return null
        if (events.javaClass != handler) return null
        val owner = source.get(events) ?: return null
        val video = data.get(owner) ?: return null
        if (video.javaClass != provider) return null
        val session = current.get(events) ?: return null
        if (duration.getLong(session) <= 0) return null
        // The stock UGC provider enables links for a single, non-interactive part only.
        val parts = pages.get(video) as? List<*> ?: return null
        val info = archive.get(video) ?: return null
        if (parts.isEmpty() || parts.size == 1 && !interaction.getBoolean(info)) return null
        return arrayOf(true)
    }
}

/** The user-result card's dedicated two-count formatter. Never hook a general number formatter. */
internal class CommentCreatorCounts(type: (String) -> Class<*>) {
    private val binding = run {
        fun resolve(name: String, parent: String, format: String) =
            type(name).asSubclass(type(parent)).countGetter(format, String::class.java)
        matchHost({ resolve("vo13", "rjp", "x0") }, { resolve("twz2", "tso", "q0") })
    }
    val holder = binding.declaringClass
    private val item = type("com.bilibili.search2.api.SearchUpperItem")
    private val data = holder.getMethod("getData").apply {
        require(returnType == Any::class.java && !Modifier.isStatic(modifiers))
        isAccessible = true
    }
    private val fans = item.countGetter("getFans", Int::class.java)
    private val archives = item.countGetter("getArchives", Int::class.java)
    val formatter = binding

    fun expand(receiver: Any?, result: Any?): String? {
        if (receiver?.javaClass != holder || result !is String || result.length > 32) return null
        val match = creatorLabel.matchEntire(result) ?: return null
        val model = data.invoke(receiver) ?: return null
        if (model.javaClass != item) return null
        val (left, separator, right, suffix) = match.destructured
        val followers = (fans.invoke(model) as Int).toLong()
        val videos = (archives.invoke(model) as Int).toLong()
        if (followers < 0 || videos < 0) return null
        if (left != followers.toString() && exactCommentCount(left, followers) == null) return null
        if (right != videos.toString() && exactCommentCount(right, videos) == null) return null
        return "$followers$separator$videos$suffix".takeUnless { it == result }
    }

    private fun Class<*>.countGetter(name: String, expected: Class<*>) = getDeclaredMethod(name).apply {
        require(returnType == expected && !Modifier.isStatic(modifiers))
        isAccessible = true
    }
}

private fun RoamingHooks.commentLikes(
    binder: String, alternate: String, method: String, label: String, button: String?,
) {
    val item = type("$COMMENT.data.model.CommentItem")
    val thumb = type("$COMMENT.data.model.CommentItem\$ThumbUp")
    val likes = item.commentField("n", thumb)
    val number = thumb.commentField("b", Long::class.java)
    val tint = type("com.bilibili.magicasakura.widgets.TintTextView")
    fun resolve(name: String) = type(name).declaredMethods.single {
        it.name == method && it.returnType == Void.TYPE && Modifier.isStatic(it.modifiers) &&
            it.parameterCount == 2 && it.parameterTypes[0] == item
    }.let { target ->
        val row = target.parameterTypes[1]
        Triple(target, row.commentField(label, tint), button?.let { row.commentField(it, LinearLayout::class.java) })
    }
    val (target, text, container) = matchHost({ resolve(binder) }, { resolve(alternate) })
    after(target, NUMBER_FORMAT) { _, args, result ->
        if (Looper.myLooper() != Looper.getMainLooper()) return@after result
        val row = args.getOrNull(1) ?: return@after result
        val view = text.get(row) as? TextView ?: return@after result
        val action = if (container == null) view else container.get(row) as? View ?: return@after result
        if (view.visibility != View.VISIBLE || action.visibility != View.VISIBLE) return@after result
        val old = view.text as? String ?: return@after result
        val count = likes.get(args.firstOrNull() ?: return@after result) ?: return@after result
        val full = exactCommentCount(old, number.getLong(count)) ?: return@after result
        val description = action.contentDescription as? String
        view.text = full
        // Preserve the host's localized action, including its like/unlike state.
        if (description != null && description.endsWith("，$old")) {
            action.contentDescription = description.dropLast(old.length) + full
        }
        result
    }
}

private fun Class<*>.commentField(name: String, expected: Class<*>) = getDeclaredField(name).apply {
    require(type == expected && !Modifier.isStatic(modifiers))
    isAccessible = true
}

private val creatorLabel = Regex("([0-9.万萬亿億]{1,10})(粉[丝絲]\u3000)([0-9.万萬亿億]{1,10})(个视频|個視頻)")
private val abbreviated = Regex("([1-9][0-9]{0,3})(?:\\.([0-9]{1,2}))?([万萬亿億])")

/** Only expand an existing, plausible localized abbreviation. Never infer digits from rounded text. */
internal fun exactCommentCount(text: String, count: Long): String? {
    if (count < 10_000 || text.length !in 2..8) return null
    val (whole, fraction, suffix) = abbreviated.matchEntire(text)?.destructured ?: return null
    val unit = if (suffix == "万" || suffix == "萬") 10_000L else 100_000_000L
    val step = unit / when (fraction.length) {
        0 -> 1
        1 -> 10
        else -> 100
    }
    val shown = (whole + fraction).toLong() * step
    if (count < unit || count < shown - step / 2 || count >= shown + step) return null
    return count.toString()
}
