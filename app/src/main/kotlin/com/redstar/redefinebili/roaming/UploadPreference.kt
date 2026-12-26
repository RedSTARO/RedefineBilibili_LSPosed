package com.redstar.redefinebili.roaming

/** Only player-specific preference readers, never the app-wide flag or network stack. */
internal fun RoamingHooks.installUploadPreference() {
    val online = "tv.danmaku.ijk.media.player.P2P\$OnlineConfigProvider"
    val flag = "com.bilibili.ijk.p2p.IJKP2PSwitch\$Flag"
    fun provider(name: String, alternate: String? = null, contract: String = online) {
        section("player upload preference $name") {
            val api = type(contract)
            val key = if (contract == flag) "get" else "getBoolean"
            fun reader(owner: String) = type(owner).asSubclass(api)
                .getDeclaredMethod(key, String::class.java, Boolean::class.java).also {
                    require(it.returnType == Boolean::class.java && !java.lang.reflect.Modifier.isStatic(it.modifiers))
                }
            val getter = if (alternate == null) reader(name) else matchHost({ reader(name) }, { reader(alternate) })
            after(getter, Enhancement.DISABLE_P2P_UPLOAD) { _, args, result ->
                if (isUploadFlag(args.firstOrNull() as? String)) false else result
            }
        }
    }
    provider("com.bilibili.ijk.p2p.legacy.DeviceDecisionConfigProvider")
    provider("tv.danmaku.ijk.media.player.P2P\$1")
    provider("com.bilibili.inline.biz.IjkOptionInit\$initIjkOption\$2\$a")
    provider("f742", "dp22")
    provider("acw0", "pbv0")
    provider("jmt0", "oms0", flag)
}

internal fun isUploadFlag(key: String?) = when (key) {
    "ijkplayer.p2p_upload", "ijkplayer.p2p_hot_push", "ijkplayer.p2p_live_download_upload" -> true
    else -> false
}
