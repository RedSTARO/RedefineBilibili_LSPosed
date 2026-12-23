package com.redstar.redefinebili.roaming

/** Only 9.24 player-specific preference readers, never the app-wide flag or network stack. */
internal fun RoamingHooks.installUploadPreference() {
    val online = "tv.danmaku.ijk.media.player.P2P\$OnlineConfigProvider"
    val flag = "com.bilibili.ijk.p2p.IJKP2PSwitch\$Flag"
    for (name in listOf(
        "com.bilibili.ijk.p2p.legacy.DeviceDecisionConfigProvider", "tv.danmaku.ijk.media.player.P2P\$1",
        "com.bilibili.inline.biz.IjkOptionInit\$initIjkOption\$2\$a", "dp22", "pbv0", "oms0",
    )) {
        section("player upload preference $name") {
            val owner = type(name)
            val isFlag = type(flag).isAssignableFrom(owner)
            require(isFlag || type(online).isAssignableFrom(owner))
            val getter = owner.getDeclaredMethod(if (isFlag) "get" else "getBoolean", String::class.java, Boolean::class.java)
            require(getter.returnType == Boolean::class.java)
            after(getter, Enhancement.DISABLE_P2P_UPLOAD) { _, args, result ->
                if (isUploadFlag(args.firstOrNull() as? String)) false else result
            }
        }
    }
}

internal fun isUploadFlag(key: String?) = when (key) {
    "ijkplayer.p2p_upload", "ijkplayer.p2p_hot_push", "ijkplayer.p2p_live_download_upload" -> true
    else -> false
}
