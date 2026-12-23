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
    section("comment likes") { commentLikes("p2v", "a", "net", "c", null) }
    section("comment likes next") { commentLikes("v8w", "b", "mft", "g", "f") }
    section("comment likes experiment 3") { commentLikes("hbw", "c", "ift", "f", "e") }
}

/** 9.24's legacy Theseus UI maps one flag to the Comment3 rich-text timestamp style and handler.
 * Restrict it to a known UGC binding. Leave duration checks, click dispatch and playback untouched. */
internal class CommentTimeLinks(type: (String) -> Class<*>) {
    private val fragment = type("$COMMENT.ui.CommentV3FragmentImpl")
    private val handler = type("$SERVICE\$TheseusCommentExternalHandler").asSubclass(type("cov"))
    private val service = type(SERVICE)
    private val config = type("$SERVICE\$e\$b")
    private val provider = type("$THESEUS.ugc.UGCCommentProvider\$provideCommentData\$1")
        .asSubclass(type("$SERVICE\$e"))
    private val state = type("x2a")
    private val external = fragment.commentField("R", type("cov"))
    private val source = handler.commentField("c", service)
    private val current = handler.commentField("b", config)
    private val duration = config.commentField("d", Long::class.java)
    private val data = service.commentField("j", type("$SERVICE\$e"))
    private val pages = provider.commentField("d", List::class.java)
    private val archive = provider.commentField("a", state)
    private val interaction = state.commentField("p", Boolean::class.java)

    val setter = fragment.getDeclaredMethod("Hf", Boolean::class.java).also {
        require(it.returnType == Void.TYPE && !Modifier.isStatic(it.modifiers))
    }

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
    private val base = type("tso")
    val holder = type("twz2").asSubclass(base)
    private val item = type("com.bilibili.search2.api.SearchUpperItem")
    private val data = base.countGetter("getData", Any::class.java)
    private val fans = item.countGetter("getFans", Int::class.java)
    private val archives = item.countGetter("getArchives", Int::class.java)
    val formatter = holder.countGetter("q0", String::class.java)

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
    binder: String, method: String, layout: String, label: String, button: String?,
) {
    val item = type("$COMMENT.data.model.CommentItem")
    val thumb = type("$COMMENT.data.model.CommentItem\$ThumbUp")
    val binding = type(layout)
    val target = type(binder).getDeclaredMethod(method, item, binding)
    require(target.returnType == Void.TYPE && Modifier.isStatic(target.modifiers))
    val likes = item.commentField("n", thumb)
    val number = thumb.commentField("b", Long::class.java)
    val text = binding.commentField(label, type("com.bilibili.magicasakura.widgets.TintTextView"))
    val container = button?.let { binding.commentField(it, LinearLayout::class.java) }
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
