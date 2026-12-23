# 0.2.0 · 全屏去渐变和漫游增强

适配基线是[官网 Android 手机端 9.24.0 / 9240300](INTEGRATE.md)，只在已识别宿主的主进程启用。9.20.0 保留旧设置和适配，不显示本页新增选项。Debug 预览可以试设置和模拟全屏，不会把预览偏好写入客户端。

## 使用

1. 首次打开集成版后，长按桌面 **RedefineBili → 模块设置**。
2. **播放器显示 → 去除全屏顶部渐变** 默认开启。它与「播放器状态栏沉浸」、悬浮底栏和漫游增强互不依赖。想还原全屏控制器原有的顶部背景，只关闭这一项即可。
3. **启用漫游增强** 默认关闭，初次没有预选项。打开后点分组，勾选需要的功能，点「确定」，最后在主弹窗点「应用」。仅打开总开关不会自动打开任何子项。
4. 分组「取消」丢弃本组本次编辑；「重置本组」清空本组选择及关联的关键词或倍速，仍需点「应用」。主弹窗「取消」放弃本次全部修改。「恢复默认」直接重置全部模块选项。仅关闭总开关会保留选择和规则。
5. 刷新列表或重新打开相关页面。首页、开屏和 P2P 可能在启动时缓存，请重启客户端再比较，关闭时同理。偏好只保存在当前应用的模块专用本地设置中，不导入参考机数据。

## 全屏处理

`WindowBinding` 先读取当前 `ControlContainer` 的屏幕模式，再判断普通竖屏能否沉浸。进入 `VERTICAL_FULLSCREEN` 或 `LANDSCAPE_FULLSCREEN` 后撤下普通页的状态栏叠层与控件偏移，不把竖屏旧边距写回全屏。下拉临时显示时间或电量时仍按全屏处理。

[FullscreenPlayer](../app/src/main/kotlin/com/redstar/redefinebili/player/FullscreenPlayer.kt) 只处理当前控制器和详情工具栏旁已知的黑色渐变。新版 `PlayerInsetControllerWidget` 的顶部背景允许为空；旧版 `NormalPlayerInsetControllerWidget` 的顶部背景是固定字段，只改独立副本的透明度。详情页的 `shadow` 还要匹配原始渐变方向和颜色。保留底部进度条衬底、控件、手势与系统栏显隐，不改视频比例、不处理片源自带黑边。退出、停用或窗口解绑时只恢复仍由模块控制的背景，遇到未知皮肤或宿主换图不覆盖。普通页仍可保留图标对比度。

## 39 个可选项的覆盖范围

行为参考[偏好盘点](REFERENCE.md)和 [BiliRoamingX 的公开历史提交](https://github.com/BiliRoamingX/BiliRoamingX/tree/ae58109f3acdd53ec2d2b3fb439c2a2ef1886221/integrations/app/src/main/java/app/revanced/bilibili)。没有核实参考机 1.28.x 对应的源码提交；这里是面向 9.24 的独立实现，不是把 ReVanced 补丁嵌进模块。下表上游文件相对该提交的 `patches/`，配置另见 `settings/Settings.kt`。本项目[适配源码](../app/src/main/kotlin/com/redstar/redefinebili/roaming/)与[测试](../app/src/test/kotlin/com/redstar/redefinebili/roaming/)分开。

| 分组 | 功能与限制 | 历史对照 → 本地入口 / 测试 |
|---|---|---|
| 首页与开屏（8） | 精简底栏、隐藏扩展分页、补回追番和影视、隐藏游戏中心、顶部活动与个性化推荐引导、精简开屏。沿用原生顺序，保留首页、动态、我的、当前页及参考预设 ID；没有侧栏时不移除「我的」。只复用已有的本地分页，不动默认页、恢复中的页签和系统启动画面。 | `json/JSONPatch.java`、`protobuf/hooks/ResourceTopActivity.kt` → `HomeHooks.installHome`、`HomeTabs`、`HomeSplash` / `HomeTabsTest`、`HomeSplashTest` |
| 推荐、动态与直播（10） | 首页推荐按广告、横幅、游戏、竖屏、番剧、直播六类及标题或 UP 主关键词过滤。每行一个字面子串，区分大小写；不处理热门、相关推荐，整批将被清空时保留原列表。可隐藏动态同城、校园。直播仅限原生首页静态横幅及直播间新到的普通轮播；不动内联播放、通知或混合轮播。 | `json/PegasusPatch.java`、`protobuf/hooks/DynTab.kt`、`JSONPatch` 的直播横幅近似项 → `Feed.installFeed`、`LiveBanners.installLive` / `FeedTest`、`LiveBannersTest` |
| 视频详情（10） | 隐藏简介活动标签、活动分页、直播预约、弹幕氛围反馈、关注引导、充电按钮、UP 推荐广告浮层与广告弹幕、番剧活动推广入口、暂停页广告。点按收藏可复用本页原生长按选夹入口，仍由用户登录、选择、确认或取消，不自动提交。 | `protobuf/ViewUniteReplyHook.kt`、`okhttp/hooks/DmQoeShow.kt`、`ConfigPatch.kt` → `Detail.installDetail`、`Favorite.installFavorite` / `DetailTest`、`FavoriteTest` |
| 播放与字幕（6） | 将可识别的竖屏视频路由交给普通播放器。半屏跟随仅限 Theseus2 普通视频快速起播，且手选档位已保存、可用并属于 `16/32/64/80`，不强制最高画质。默认倍速可选 0.75、1.25、1.5、2 倍，已有宿主偏好优先。P2P 仅关闭已识别的 IJK 上传、热推和直播互传配置，不能保证其他进程或已缓存的路径。已启用的字幕可从常规档改为大字；隐藏背景只支持新版 Chronos 消息。 | `BLRoutePatch.kt`、`VideoQualityPatch.java`、`ConfigPatch.kt`、`SubtitlePatch.java` → `Share.installStoryRoutes`、`PlaybackHooks`、`UploadPreference`、`SubtitleHooks` / `ShareTest`、`PlaybackHooksTest`、`SubtitleHooksTest` |
| 评论与分享（5） | 旧 Theseus 普通视频的 Comment3 分 P / 互动视频时间点链接；展开已知中文缩写的评论点赞数和搜索用户卡片数量；已有 AV 号时优先显示；清理已知分享追踪参数；有可用网页时用普通链接替代小程序。不联网展开短链，不读剪贴板。 | `ForceCommentNavigablePatch.kt`、`NumberFormatPatch.kt`、`okhttp/hooks/ShareClick.kt` → `Comments.installComments`、`Share.installShare` / `CommentsTest`、`ShareTest` |

`RoamingOptions` 保存选择；`RoamingHooks` 仅为实际启用的选项注册回调，共用的目标只注册一次。后续按最新偏好判断，关闭后不再改写新调用。找不到类、字段或匹配的签名时跳过对应适配，不重试宿主操作。`PreferencesTest`、`RoamingHooksTest` 覆盖草稿、取消、重置、持久化、缺失类及开关切换。

**不包括**：自制侧栏、自选启动页、小窗与 HD 专属方向选项、通用字幕描边或缩放、全站数值替换、替换系统媒体通知、开放私有目录等。未覆盖所有 Compose / KNTR 替代页面。任一开关都不代表更改内容授权、账号权限、地区可用性或奖励条件。

## 验证与实机复测

2026-12-21 本地验证：94 项 JVM / Robolectric 测试、10 项打包工具测试通过；Debug、AndroidTest 和 R8 Release 构建成功，Lint 0 错误、5 警告，未签名模块通过结构检查。另按上述 9.24.0 APK 的 DEX 类签名生成本地空实现，分别单选、依次启用、整组启用和重复切换 39 项，匹配到 63 个不同的挂接点。空实现只校验反射注册，不运行客户端代码，也不能证明实际页面会执行这些方法。

复跑：`./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug :app:assembleRelease`，`python3 -B -m unittest discover -s tools -p 'test_*.py'`。`FullscreenPlayerTest` 使用两种控制器夹具，覆盖横竖往返、控件隐藏、重建、宿主换图及关闭恢复；`DetailPageTest` 需要在设备上运行。本轮未安装集成版或运行设备测试，以下实播检查仍待完成：

1. 按[集成指引](INTEGRATE.md)在专用测试设备确认模块与宿主版本。先关漫游增强，分别将普通页沉浸开、关，观察同一明亮画面的普通页 → 竖屏全屏 → 横屏全屏 → 普通页。全屏点按显示／隐藏控制栏，下拉再收起系统栏；检查顶部无渐变黑边、底部进度条仍可读可拖、按钮能点击、退出无双重留白。关闭去渐变开关，对比原始全屏衬底；再测试切后台、画中画、返回和重复旋转。
2. 每次先开一组。检查启动、切页、返回、刷新和追加加载。用不会命中的词、明确命中的词和覆盖整批的词对比，确认没有空白页或无限刷新。收藏只打开选夹后取消，验证没有自动操作；验证常规弹幕、弹幕开关和真实用户选择仍有效。
3. 用多 P 视频验证原有画质、手动倍速、字幕关闭／双语和评论跳转；对比分 P、时间戳、评论定位、带签名及非本站链接。分别取消编辑、关闭总开关、重置本组、恢复默认，重启后检查原功能和设置保留情况。
