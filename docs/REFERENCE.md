# 参考机设置盘点 · 2026-12-17

| 角色 | 系统 | 客户端 `tv.danmaku.bili` | 漫游集成版本线索 | 安装形式 |
|---|---|---|---|---|
| 参考 | Android 17 / API 37，arm64-v8a | 9.18.0 (9180300) | 1.28.4，`classes32.dex` | 单 base，系统报告安装器为小米应用包安装程序 |
| 测试 | Android 17 / API 37，arm64-v8a | 9.20.0 (9200300) | 1.28.6，`classes35.dex` | 同上 |

两边都有 `app.revanced.bilibili.content.BiliDocumentsProvider`。版本号来自包含此类的 DEX 中的版本常量，不是已核实的源码标签；渠道、构建分支待核。两者都不是未修改的官方基线，也不是相同版本，不能据此声称跨版本兼容。

## 数据范围

参考机已开启文档提供方。通过其只读接口确认 `databases` 目录没有按漫游命名的库；实际设置在 `shared_prefs/biliroaming.xml`，与上游的 `utils/Constants.java` → `settings/Setting.kt` → `utils/CrossProcessPreferences.kt` 一致。流式读取的偏好文件 3527 字节，共 58 项：43 个 true、8 个 false、3 组集合、4 个字符串（其中一个私有标识已排除）。不复制原文件、不读取账号或历史数据库，不把个人标识、凭证或规则写入仓库。未在参考机安装、写入或重置。

以下仅是**显式存储值**。缺失键不能解释为关闭；未锁定版本的默认值、父子依赖、重启要求与实际界面效果均需另验。开关为真也不表示该版本、该机型实际生效。

## 清单与验收建议

本表保留 0.1.0 首轮盘点时的状态，当时只验证悬浮底栏和普通竖屏播放器沉浸。表中的「暂缓」等不是当前版本状态。**0.2.0 新增的五组可选增强和独立全屏去渐变见[适配清单](ROAMING.md)**。上游路径仅作历史对照，不是锁版源码。

| 设置 / 场景 | 参考值 | 预期验证与冲突处理 | 历史对照（相对于 `patches/`） | 建议 / 确认 |
|---|---|---|---|---|
| 首页 → 底部显示、默认页、侧栏 | `showing_bottom_items={2877,200,420,3608}`，`prefer_bottom_tab=home`，`drawer=true` | 集合不表示顺序；旧实现先筛 ID 再把“我的”移到侧栏。只装饰最终原栏，不在未知版本硬塞标签、不自动新增发布；测试首页重选、取消动作、返回、角标 | `json/JSONPatch.java#customizeHomeTab`；默认页版本待核 | 首轮只兼容现有布局；改名单及侧栏另确认 |
| 首页 → 顶部分页 | `customize_home_tab={korea,other_tabs}`，`add_bangumi`、`add_movie`、`purify_game`、`block_top_activity`、`block_recommend_guidance` 开 | 分别验证顶部标签、游戏、活动、个性化引导，未找到保留原样 | `json/JSONPatch.java#configTab`、`protobuf/hooks/ResourceTopActivity.kt` | 暂缓 / 待确认 |
| 首页 → 推荐过滤 | `customize_home_recommend={game,advertisement,banner,vertical,bangumi,live}` | 只影响已确认的推荐分类，不把它当底部菜单、不自动扩至热门或相关推荐；空列表应能撤销 | `json/PegasusPatch.java` | 暂缓 / 待确认 |
| 动态、直播 | `purify_city`、`purify_campus`、`hide_live_banner` 开 | 只处理同城、校园、直播横幅；不影响返回与其它分页 | `protobuf/hooks/DynTab.kt`；直播项待核 | 暂缓 / 待确认 |
| 播放器 → 半屏、方向、小窗 | `half_screen_quality=1`；`not_lock_orientation`、`replace_story_video`、`mini_follow_full`、`mini_danmaku` 开，`mini_subtitle` 关 | 历史枚举 1 表示跟随全屏，不代表强制最高；旧版方向项有 HD 条件，小窗父开关待核。与状态栏透明分开验收 | `VideoQualityPatch.java`、`BLRoutePatch.kt`；小窗项待核 | 暂缓 / 待确认 |
| 视频详情 → 界面 | `block_activity_label`、`block_activity_tab`、`block_live_order`、`block_dm_feedback`、`block_fan_guide`、`remove_elec_button`、`block_up_rcmd_ads`、`block_bangumi_page_ads`、`block_play_pause_ad` 开 | 按对应标签、提示、预约、充电和展示位逐项验收；不能误隐藏播放器控件 | `protobuf/ViewUniteReplyHook.kt`、`okhttp/hooks/DmQoeShow.kt` 等；新版展示位待核 | 暂缓 / 待确认 |
| 详情、个人页、分享 | `old_fav`、`time_airborne`、`number_format`、`enable_av`、`purify_share`、`music_notification`、`purify_splash` 开 | 分开核对收藏选择、时间点、数量、AV 号、分享参数、原生通知、开屏；不能改业务登录或授权 | `ConfigPatch.kt`、`ForceCommentNavigablePatch.kt`、`NumberFormatPatch.kt`、`okhttp/hooks/ShareClick.kt`、`MusicNotificationPatch.kt`、`json/JSONPatch.java` | 暂缓 / 待确认 |
| 其他开关及运行态 | `show_hint_new`、`bg_playing_enabled`、`enable_doc_provider`、`delay_download_modules`、`block_update`、`disable_p2p_upload`、`disallow_collect_privacy_info`、`check_comment`、`teenagers_mode_dialog` 开 | 提示、运行状态、隐私与系统行为不属于导航或沉浸。尤其不在新模块开放私有数据目录 | `settings/Settings.kt`（项目根相对路径见下）；新版含义待核 | 不纳入首轮 |
| 非本期客户端显示范围 | `play_arc_conf`、`ignore_blacklist`、`fix_space`、`skip_reward_ad`、`auto_receive_coupon` 开 | 不修改播放限制、可见性权限、奖励、账户操作或访问控制 | 仅登记 | 不纳入 |
| 其余显式关闭或默认 | `full_splash`、`custom_splash`、`disable_non_official_alert`、`disable_main_page_story`、`save_comment_image`、`disable_auto_refresh`、`force_tablet_mode` 关；`display_size=0` | 保留客户端行为；不从残留子键反推父开关 | `settings/Settings.kt` | 不纳入 |

## 上游核对

[BiliRoamingX/BiliRoamingX](https://github.com/BiliRoamingX/BiliRoamingX/tree/ae58109f3acdd53ec2d2b3fb439c2a2ef1886221) 可核对的 `main` 为 `ae58109f3acdd53ec2d2b3fb439c2a2ef1886221`（2024-09-24），未查到 `1.28.4` 对应标签。历史源码位置是 `integrations/app/src/main/java/app/revanced/bilibili/`，历史枚举及标题是 `patches/src/main/resources/bilibili/host/values/{arrays,strings}.xml`。该提交根目录为 [GPL v3 许可文本](https://github.com/BiliRoamingX/BiliRoamingX/blob/ae58109f3acdd53ec2d2b3fb439c2a2ef1886221/LICENSE)。**参考机对应提交、许可及逐函数映射待核实**，不从历史版直接拷贝，不把与新版等价当作已验证事实。
