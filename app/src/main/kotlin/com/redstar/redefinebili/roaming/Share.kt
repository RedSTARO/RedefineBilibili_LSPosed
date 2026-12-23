package com.redstar.redefinebili.roaming

import java.net.URI
import java.net.URISyntaxException

private const val NUMBER = "[1-9][0-9]{0,18}"
private const val BV = "BV1[1-9A-HJ-NP-Za-km-z]{9}"
private val bvId = Regex(BV)
private val numericPath = Regex("/$NUMBER/?")
private val videoPath = Regex("/video/(?:av$NUMBER|$BV)/?")
private val otherPath = Regex("/(?:bangumi/play/(?:ep|ss)|opus/|read/cv|dynamic/)$NUMBER/?")
private val shortPath = Regex("/[a-zA-Z0-9_-]+/?")
private val linkInText = Regex("""https?://[^\s<>\"，。！？、；：）】」』]+""")
private val tracing = setOf(
    "share_source", "share_medium", "share_plat", "share_session_id", "share_tag", "share_from",
    "share_times", "share_channel", "share_id", "share_uid", "share_timestamp",
    "share_track_id", "spm_id_from", "spm_id", "vd_source", "bbid", "unique_k", "buvid",
    "from_spmid", "plat_id", "is_story_h5",
    "utm_source", "utm_medium", "utm_campaign", "utm_content", "utm_term",
)
private val protectedQuery = setOf("sign", "w_rid", "signature", "token", "share_token", "access_key", "auth_key")

private fun parse(raw: String): URI? = try {
    URI(raw)
} catch (_: URISyntaxException) {
    null
}

private fun URI.isShareLink(): Boolean {
    if (scheme != "https" && scheme != "http" || rawAuthority != host || host == null) return false
    return when (host) {
        "b23.tv", "bili2233.cn" -> shortPath.matches(rawPath)
        "www.bilibili.com", "m.bilibili.com", "bilibili.com" ->
            videoPath.matches(rawPath) || otherPath.matches(rawPath)
        "t.bilibili.com", "space.bilibili.com", "live.bilibili.com" -> numericPath.matches(rawPath)
        else -> false
    }
}

/** Null forbids even a path rewrite. Preserve raw values, including encoded separators and duplicates. */
private inline fun stripQuery(raw: String, uri: URI, removeDefaultPart: Boolean = false, remove: (String) -> Boolean): String? {
    val query = uri.rawQuery ?: return raw
    val parts = query.split('&')
    for (part in parts) {
        val key = part.substringBefore('=')
        if ('%' in key || key.lowercase() in protectedQuery) return null
    }
    // Ambiguous repeated p values can select a different part if even one is removed.
    val singlePart = removeDefaultPart && parts.count { it.substringBefore('=') == "p" } == 1
    val kept = parts.filterNot { singlePart && it == "p=1" || remove(it) }
    if (kept.size == parts.size) return raw
    val suffix = uri.rawFragment?.let { "#$it" }.orEmpty()
    val result = if (kept.isEmpty()) "" else "?" + kept.joinToString("&")
    return raw.substringBefore('?') + result + suffix
}

internal fun cleanShareLink(raw: String): String {
    if ('?' !in raw) return raw
    val uri = parse(raw)?.takeIf { it.isShareLink() } ?: return raw
    return stripQuery(raw, uri, removeDefaultPart = videoPath.matches(uri.rawPath)) {
        it.substringBefore('=') in tracing
    } ?: raw
}

internal fun cleanShareText(text: String) = if ('?' !in text) text else linkInText.replace(text) {
    val raw = it.value.trimEnd(')', ']', '.', ',', ';', '!')
    cleanShareLink(raw) + it.value.substring(raw.length)
}

internal fun ordinaryVideoRoute(raw: String): String {
    if (!raw.startsWith("bilibili://story/") && "=story" !in raw) return raw
    val uri = parse(raw) ?: return raw
    val internal = uri.scheme == "bilibili" && (uri.rawAuthority == "story" || uri.rawAuthority == "video") &&
        numericPath.matches(uri.rawPath)
    val web = (uri.scheme == "https" || uri.scheme == "http") && uri.rawAuthority == "www.bilibili.com" &&
        videoPath.matches(uri.rawPath)
    if (!internal && !web) return raw
    val stripped = stripQuery(raw, uri) { it == "-Arouter=story" || it == "-Atype=story" } ?: return raw
    return if (uri.rawAuthority == "story") "bilibili://video/" + stripped.removePrefix("bilibili://story/") else stripped
}

/** Prefer the AV value supplied by this client, without synthesizing an ID for missing data. */
internal fun displayId(av: String?, bv: String?, original: String?): String? {
    if (av == null || bv == null || original != bv || !bvId.matches(bv)) return original
    val number = av.removePrefix("av")
    if (number.isEmpty() || number.first() == '0' || number.any { it !in '0'..'9' }) return original
    return if (number.toLongOrNull() != null) av else original
}

internal fun RoamingHooks.installStoryRoutes() = section("story routes") {
    // Both RouteRequest.Builder(String) and RouteRequest.Builder(android.net.Uri) converge here.
    val uri = type("com.bilibili.lib.brouter.uri.Uri")
    val companion = uri.getField("Companion").get(null) ?: return@section
    val parseUri = companion.javaClass.getMethod("parse", String::class.java)
    val request = type("com.bilibili.lib.brouter.api.internal.DefaultRouteRequest\$a")
    val rewrite: Before = rewrite@{ _, args ->
        val original = args[0]?.toString() ?: return@rewrite null
        val target = ordinaryVideoRoute(original)
        if (target == original) null else arrayOf(parseUri.invoke(companion, target) ?: return@rewrite null)
    }
    before(request.getDeclaredConstructor(uri), Enhancement.REPLACE_STORY_VIDEO, transform = rewrite)
    // RouteRequest.Builder.setTargetUri also replaces the target after construction.
    val builder = type("com.bilibili.lib.brouter.api.internal.AbstractRouteRequest\$a")
    val redirect = builder.getDeclaredMethod("j", uri)
    require(redirect.returnType == builder && builder.isAssignableFrom(request))
    before(redirect, Enhancement.REPLACE_STORY_VIDEO, transform = rewrite)
}

internal fun RoamingHooks.installShare() {
    for (name in listOf("com.bilibili.droid.BVCompat", "kntr.base.utils.compat.BVCompat")) {
        section("AV display") {
            val chooser = type(name).getDeclaredMethod("a", String::class.java, String::class.java)
            require(chooser.returnType == String::class.java)
            after(chooser, Enhancement.ENABLE_AV) { _, args, result ->
                displayId(args[0] as? String, args[1] as? String, result as? String)
            }
        }
    }
    for (name in listOf("com.bilibili.lib.sharewrapper.online.api.ShareClickResult", "kntr.common.share.domain.v1.ShareContent")) {
        section("share $name") {
            val model = type(name)
            val link = model.getMethod("getLink")
            val content = model.getMethod("getContent")
            require(link.returnType == String::class.java && content.returnType == String::class.java)
            after(link, Enhancement.PURIFY_SHARE) { _, _, value -> (value as? String)?.let(::cleanShareLink) }
            after(content, Enhancement.PURIFY_SHARE) { _, _, value -> (value as? String)?.let(::cleanShareText) }
            val legacy = name.endsWith("ShareClickResult")
            val mode = model.getMethod(if (legacy) "getShareMode" else "getMode")
            val web = if (legacy) 3 else mode.returnType.getField("Link").get(null) ?: return@section
            after(mode, Enhancement.MINI_PROGRAM) { item, _, original ->
                val isMini = if (legacy) original == 7 else when ((original as? Enum<*>)?.name) {
                    "WeChatMiniProgram", "QQMiniProgram" -> true
                    else -> false
                }
                if (isMini && (link.invoke(item) as? String)?.let(::parse)?.isShareLink() == true) web else original
            }
        }
    }
}
