package kntr.common.share.domain.v1

enum class ShareModeV1 { WeChatMiniProgram, QQMiniProgram, Link, Text }

class ShareContent(val content: String?, val link: String?, val mode: ShareModeV1)
