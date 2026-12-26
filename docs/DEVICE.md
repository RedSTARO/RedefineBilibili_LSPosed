# 设备与兼容性验证记录

> 以下为统一设置迁移前的历史记录。当前版本不再发布或消费宿主桌面快捷方式，独立设置与升级步骤见[使用和预览](../README.md#使用和预览)。历史设备结果不代表新同步通道已完成实机验收。

## 2026-12-26 · 0.3.0 独立模块 · 2608BPX34C

在测试机上（lhasa，Android 17 / API 37）保留原签 `tv.danmaku.bili`，由 LSPosed 2.2.3 加载模块。宿主为 9.25.0；下文版本号只标识测试样本，不是启用条件。当前入口检查目标包名、主进程和启动 Activity 类型。各页再按视图关系和实测几何匹配，增强分别核对目标的类、方法、字段和参数。单项不匹配不阻止其余功能启动。

### 故事视频横屏换边（真机）

已打开「横屏分栏：左详情，右视频」。在原生故事页展开评论，以屏幕实际坐标而非平移前的布局参数确认：

| 节点 | 屏幕范围（px） |
|---|---|
| `story_activity_root` | `[0,0][2364,1672]` |
| `fl_right_side_container`（评论栏） | `[0,140][1031,1672]` |
| `story_bottom_pager`（评论内容） | `[0,310][1031,1672]` |
| `story_page_container`、`story_view_pager`（视频页） | `[1031,0][2364,1672]` |
| `container_top_back`、`container_top_search` | `[1051,141][1178,262]`、`[2105,141][2226,262]` |

收起评论后翻页区恢复到整个窗口。宿主会自行缩窄翻页区，而视频渲染层仍可保持全宽；[StoryPlayer](../app/src/main/kotlin/com/redstar/redefinebili/player/StoryPlayer.kt) 移动视频页共同父容器及已展开的评论栏，不缩放渲染层。此项在先安装的分栏修复包上实测；此后底栏和漫游适配另行验证。

### 漫游适配（离线）

从两份原签 APK 的 DEX 提取类、继承关系、接口和成员签名，在本地 JVM 生成空实现。用实际模块注册逻辑逐项单选、整组启用、增量切换、关闭重开，并检查重复注册。9.25.0 样本修复前仅有 31 个不同的挂接点，23 个选项没有匹配；修复后结果如下：

| 样本 | 首页 | 推荐、动态与直播 | 详情 | 播放与字幕 | 评论与分享 | 有匹配的选项 |
|---|---:|---:|---:|---:|---:|---:|
| 9.24.0 | 9 | 7 | 21 | 13 | 13 | 39/39 |
| 9.25.0 | 9 | 7 | 21 | 13 | 13 | 39/39 |

每份样本均为 63 个不同的挂接点。另对照了评论时间点设置、收藏点击与长按、推荐刷新和追加、快速起播及字幕序列化的实际调用。空实现不执行宿主业务代码，也不代表 39 项都已完成真机实播验收。复测步骤见[漫游增强](ROAMING.md#验证与实机复测)。

### 构建与设备更新

- JVM / Robolectric 135 项及打包工具 12 项全部通过。Debug、AndroidTest、R8 Release 构建成功，Lint 0 错误、6 警告；本次没有在设备上运行 AndroidTest。Debug 和 Release 编译输出的离线注册清单一致。
- 未签名和签名 Release 均通过模块结构检查。以同一证书更新 `com.redstar.redefinebili`，本地与设备侧 APK 的 SHA-256 均为 `823a0a99f7a8d7a863246141c7db437b8fe329dc19de3f65996446b0a95c781c`，B 站原包路径与摘要不变。
- 设备时间 15:03:08 安装，15:03:42 观察到新的宿主主进程加载 0.3.0、注册设置快捷方式，Compose 底栏从 1672 px 调整至 970 px，底边距 22 px。相同设备上更新前的 31 条 `unavailable` 在本次启动日志中未再出现。竖屏故事页未分栏时，翻页区保留 1672 × 2364 全窗口。

---

以下为历史构建与设备记录，旧的版本限制和测试范围不适用于当前模块。

## 2026-12-21 0.2.0 全功能实机回归

测试机为 23116PN5BC（shennong，Android 17 / API 37）。系统自动息屏和 MIUI GreezeManager 可能使插桩启动超时；请在专用测试机上确认应用处于前台。

### 工程回归（主机侧）

| 项 | 结果 |
|---|---|
| Gradle 全量构建 | BUILD SUCCESSFUL（JVM 单测、Lint、Debug、AndroidTest、Release）。 |
| JVM 单测 | 94/94，0 失败 0 跳过。 |
| 打包工具测试 | `python3 -B -m unittest discover -s tools` 10/10。 |
| Lint | 0 错误、6 警告（Gradle/依赖版本三条、两个自绘 View 构造器、一处 setText 文案），与既有基线同族。 |
| `tools/check_module.py` | 未签名 Release 与已签名模块均通过（API 102 元数据、作用域、无组件/权限）。 |
| 产物一致性 | 新构建 Release 与 `.local/integration/RedefineBili-0.2.0-module-release.apk` 的 classes.dex SHA-256 一致；模块与集成包同证书（CN=RedefineBili Local Test，证书 SHA-256 `3bae2de0…b66`）。 |
| 集成版安装 | `RedefineBili-0.2.0-Bili-9.24.0-arm64.apk`（SHA-256 `8f82556b…0d9`）以 `-r` 更新 `tv.danmaku.bili` 槽位（原 0.1.0 集成版同证书）；设备端摘要与本地件一致。 |
| `tools/check_startup.py` | PASS：pid 存活、10 秒前台获焦、`module=0.2.0 host=9.24.0/9240300`、LSPosed 内嵌、无管理器。 |

### 插桩测试（androidTest，19 项）

设备约束使单遍全跑不稳定：失败项全部为 `startActivitySync` 45 秒启动超时（主线程 deferred 或 MIUI 转换竞争），**无断言失败**。最佳单遍 10/19（`run 7`）。按 Activity 类型分两遍后全过：

| 遍 | 内容 | 结果 |
|---|---|---|
| A | WindowTest 3 项 Demo 用例 + DockFollowTest + HostDockTransitionTest | OK (10 tests) |
| B | WindowTest 2 项 Player 用例 + DetailPageTest 7 项 | OK (9 tests) |

保活循环须与被测启动目标同类（A 遍投 DemoActivity、B 遍投 PlayerActivity）且不在等待窗口内混投异类 Activity，否则 MIUI 转换管理器使跨类启动挂起；`cmd greezer thaw` 可解冻但不释放已挂起的启动请求。

### 预览包（debug）界面回归

- `tools/check_preview.py` 全通过：3–6 项 × 有无发布共 8 布局、选中与角标、取消发布、关闭/重开悬浮栏与 8/16/24 dp 边距（42/0/63/42 px）、重启持久化、播放预览与全屏往返、开关独立与持久化。
- `journeys/preview-settings.xml`：步骤 1–4 通过；步骤 5 失败（设置面板打开时点底栏被"外部取消"消费，选中态不变；面板关闭后同点正确选中收藏）；步骤 6 未评估（主面板按钮为恢复默认/取消/应用，无「确定」）。见 [journeys/preview-settings-results.md](../journeys/preview-settings-results.md)。

### 集成版功能实机验证

| 场景 | 结果 |
|---|---|
| 设置入口 | 快捷方式 Intent 投递 `MainActivityV2` 弹出三组设置；四主开关默认值正确（悬浮/沉浸/去渐变开、漫游关）。 |
| 悬浮底栏开关 | 开：点击行 `(42,2253)–(1038,2379)`、胶囊悬浮；关：`(0,2274)–(1080,2400)` 原生全宽；重开恢复。与 0.1.0 记录同几何。 |
| 播放器状态栏沉浸（实播 A/B） | 开：视频像素出现在状态栏带内（y=60 处 `(900,60)` 为亮色 `(232,232,232)`）；关：黑色状态栏带、画面自 y≈126 起。开关有可见差异，实播验收通过。 |
| 去除全屏顶部渐变 | 横屏全屏 `ROTATION_90` 正常；控件齐全（顶部返回/点赞/分享/更多，底部进度条、弹幕输入、倍速）。开与关在被测明亮片源上顶部均无渐变压暗——该宿主状态下两种开关无可见差异（新版控制器顶部背景可为空），记为观察项而非失败。 |
| 漫游增强 | 总开关开→出现分组行与「· 已选 N 项」计数；首页与开屏 8 项、视频详情 10 项与候选表一致且初次无预选项；勾选两项→确定→应用→**重启客户端后总开关与两项勾选均持久**；重置本组清空计数；恢复默认回到全默认（漫游关）。 |
| 实播稳定性 | 两个公开视频均正常起播与控件可用；详情页内容区多次「页面加载失败，请重试」（信息流/评论加载网络抖动），播放不受影响。与 12-20 记录相比播放失败未复现。 |

### 本轮未验收

宽屏换边（本机竖屏手机不触发）、TalkBack、深浅色与大字体、分屏/画中画/三键导航、16 种开关组合全矩阵（仅单项与持久化抽查）、原签环境与其他宿主版本。

## 2026-12-21 实机回归 · 桌面长按设置入口与悬浮底栏

测试机（shennong，23116PN5BC，Android 17 / API 37，arm64-v8a，1080 × 2400、420 dpi）。将其 `tv.danmaku.bili` 槽位更新为最新 official-original 集成版：模块 `RedefineBili-0.1.0-module-release.apk` SHA-256 `eabac2bb5a7993837e38918d0279b519858c84374f055b232c526e88e7ffaf25`，集成包 `RedefineBili-0.1.0-Bili-9.24.0-arm64.apk` SHA-256 `09134938b9ee4f774c7802097b3ed00c8ee8e0ef87dc2ae2c365a074474d6688`。原 9.24.0 官方件先卸载再装集成版，桌面标签变为 **RedefineBili**。

| 项目 | 结果 |
|---|---|
| 冷启动 | 主进程存活并获焦，日志 `module=0.1.0 host=9.24.0/9240300 target=35 sdk=37 process64=true framework=NPatch/v1.0.7`。 |
| 长按设置入口 | 应用创建即 `Module settings shortcut registered`；向已在前台的 MainActivityV2 投递 `tv.danmaku.bili.REDEFINE_BILI_SETTINGS`（SINGLE_TOP），弹出「RedefineBili 设置」，含「悬浮导航」（启用悬浮底栏／紧凑样式／减少动态效果／水平边距 8·16·24）与「播放与字幕」（播放器状态栏沉浸）及恢复默认／取消／应用。HyperOS 桌面同步了 RedefineBili 标签与快捷方式信息。 |
| 悬浮底栏 | 首页 `bottom_navigation` 外框 `(42,2214)–(1038,2379)`，呈悬浮胶囊；切到会员购再回首页，外框不变（与 9.24 集成版三页一致）。 |
| 设置联动 | 关闭「启用悬浮底栏」并应用 → 外框恢复 `(0,2235)–(1080,2400)`（原生全宽）；重开并应用 → 恢复 `(42,2214)–(1038,2379)`。「播放器状态栏沉浸」保持开启，未被联动。 |

工程回归：JVM 单测 27/27，Lint 0 错误、既有警告不变。加载与弹层过渡期偶见 `dock inactive` 调试日志，属宿主重排瞬时态；静止后底栏稳定，无反复回退。

## 2026-12-20 宽屏触点换边 · 集成版更新待复测

悬浮底栏新增宽屏随手指换边，语义对齐 RedefineNCM 同名功能：宽屏（安全宽度 ≥ 600 dp，横屏 ≥ 520 dp，且两侧留得下 48 dp）收成紧凑胶囊并初始贴右；手指落在底栏以外的页面时，触点落下即按落点半区滑到对应侧，不等抬手、不拦截原有点击与滑动；点按底栏本身、弹层遮挡、无焦点或触摸探索时不换边；按住底栏暂停滑动、抬手恢复；窄屏保持居中整条不换边；窗口变窄或页面不可导航时回原布局。新增 [DockPlacement.kt](../app/src/main/kotlin/com/redstar/redefinebili/navigation/DockPlacement.kt) 与 [DockSlide.kt](../app/src/main/kotlin/com/redstar/redefinebili/navigation/DockSlide.kt)，FloatingDock 与 HostDock 只持有偏移量并校验宿主是否改写过它；触摸入口为 BiliModule 的 dispatchTouchEvent 钩子与预览 Activity 转发，不消费事件。

| 项目 | 结果 |
|---|---|
| 单元测试 | JVM 27/27（新增 DockPlacementTest 5 项、DockSlideTest 6 项）。 |
| Lint / 构建 | 0 错误；5 条既有警告（Gradle/依赖版本、两个自绘 View 构造器、两处文案）。Debug、AndroidTest、Release 均通过。 |
| androidTest | 新增 [DockFollowTest](../app/src/androidTest/kotlin/com/redstar/redefinebili/navigation/DockFollowTest.kt)（宽屏换边、窄屏不动、点按底栏不换边）；本机 MIUI 冻结与锁屏使插桩启动超时，改由用户实机复测。 |
| 集成版 | 同证书重打包：`RedefineBili-0.1.0-Bili-9.24.0-arm64.apk` SHA-256 `1c78567206a5a8b29a160cb7c0b0a788eae46923bc7f1239570469b00b019a37`；模块 `RedefineBili-0.1.0-module-release.apk` SHA-256 `1417174d83714d483d2ad5833151e31dc772718ba57a37e44cd8b269f0ee5573`。打包工具仅产出官方包名档（`official-original`），故以 `-r` 更新 2608BPX34C的 `tv.danmaku.bili` 槽位为 9240300 集成版；`com.redstar.redefinebili.bili` 并存槽位保持 12-18 旧版未动。冷启动通过：同一主进程 10 秒、前台获焦、LSPosed 内嵌模块初始化。 |
| 待复测 | 宽屏触点换边动画、窄屏居中、模块设置关闭后恢复、横竖屏往返。 |

## 9.24.0 集成版：跨标签底栏与画面贴顶

本轮在同一台 23116PN5BC（Android 17、1080 × 2400、420 dpi）就地更新独立集成版。`com.redstar.redefinebili.bili` 仍为 `9240300`。安装文件与本机修复版 SHA-256 均为 `34b87ef39f3fc072940c26b808817245b7c38441b320f53ea77dd2435727a3e0`；冷启动通过 10 秒进程存活、前台和模块加载检查。原包 `tv.danmaku.bili` 仍为 `9200300`，APK 摘要与首次验收相同；没有改签、覆盖或卸载。

| 项目 | 验证结果 |
|---|---|
| 首页 ↔ 关注／会员购 | 旧版切到全高页面时，内容不再提供首页的底部留白，导致同一个 `TabHost` 复原成全宽。新版仅对已识别的活动区提供避让。通过实际触摸在「首页 → 关注 → 首页 → 会员购 → 首页」往返，原按钮对象不变、选中态正确。开启时三页外框均为 `(42,2214)–(1038,2379)`；关闭后均为 `(0,2235)–(1080,2400)`。开启时关注和会员购视口到 y=2242，点击行从 y=2253 开始，留有 11 px 间距。测试后还原了原设置。 |
| 其他页面 | 此机点「我的」后实测进入独立的 `VertexActivity`，未识别到同一个原生栏，不强行添加。已隐藏的栏、装扮栏及未知布局保持宿主行为。 |
| 普通竖屏详情 | 旧版的真实视频 Surface 上缘在 y=126，简介从 y=734 开始；只延伸黑底不会带来画面沉浸。新版只在确认是唯一的顶部预留、且渲染、进度和详情结构匹配时，让宿主重新排版；保持画面比例，状态栏时间／图标可见，顶部工具栏继续避让。独立真机窗口用 Android `SurfaceView` 绘制测试帧，对比关闭 → 开启 → 关闭：画面只在开启时透过状态栏，画幅不变，详情紧跟画面，工具栏留在安全区。 |
| 集成版实播复测 | 最新包打开三个公开视频时均未取得有效的播放控制层及视频渲染层，界面出现「加载失败」和重试。关闭沉浸后的补测仍未取得可比较的画面，随后恢复原设置；目前不能归因播放失败，也不能宣称真实 B 站视频已通过贴顶，需用能正常播放的普通竖屏视频复测。 |

工程构建和 APK 校验通过，JVM 16/16，Android 真机窗口回归 17/17，Lint 0 错误、5 警告。窗口回归覆盖原控件的点击、状态切换、未知页面降级、Surface 合成与留白恢复。

## LSPosed Integrated · 官网 9.24.0（首次验收）

在同一台 Android 17 / ARM64 设备上安装并验证了 [LSPosed 本机集成版](INTEGRATE.md)：`com.redstar.redefinebili.bili`，安装件 SHA-256 `852931a7dd6a955b53515431cc7b06ea0d3d45f05c77b5a73a5125052043734d`。原有 `tv.danmaku.bili` 仍为 9.20.0（`9200300`），安装件 SHA-256 仍为 `921407a26f7d847fbfe26dc97321974331122c6eef1095639c9c4d184eb59475`。本轮只安装和更新独立集成包及独立预览，没有在原版加载模块、继承原版数据或登录账号。

| 场景 | 真机结果 |
|---|---|
| 冷启动 | 用户自行处理首启协议。此后复测桌面入口，通过 `check_startup.py` 的同一主进程存活 10 秒、前台获焦及模块日志检查。日志确认宿主 `9.24.0/9240300`、`framework=NPatch/v1.0.7`、无管理器模式、签名绕过级别 `0`。该运行时自报版本与打包器 build 876 是不同标识。另一次复测虽有主进程和模块日志，但集成窗口未获焦，未计作通过。 |
| 首页底栏 | 原生 `TabHost` 外框默认 `(42,2214)–(1038,2379)`；从模块设置关闭后恢复为 `(0,2235)–(1080,2400)`，相邻的沉浸开关未被联动关掉。恢复默认后回到原 42 px 边距，冷启动后仍为悬浮布局。 |
| 设置入口 | Android 17 上改为首页窗口获焦后补注册，并识别新旧两种 Intent 投递重载。系统快捷方式列表确认 `模块设置` 已注册在集成包；通过同一快捷方式 Intent 在前台打开真实设置窗，验证了应用与恢复。未逐一验收各厂商桌面长按菜单的显示。 |
| 普通竖屏详情 | 用只发往集成包的公开视频链接进入 `UnitedBizDetailsActivity`，前台同次日志确认背景适配。后续真机测量证实，第一版的真实渲染视图仍在 y=126，不能将其计为画面沉浸。返回键当次进入宿主的中转页，未确认直接回首页。 |

当时的构建通过 Debug、AndroidTest、Release 及模块 APK 结构检查；JVM 16/16，独立预览的真机窗口测试 5/5，Lint 0 错误、5 警告。初次入口模式的缺类故障与最终方案的区别见[集成说明](INTEGRATE.md)。

## 9.24 实机测试

2026-12-18，23116PN5BC，Android 17 / API 37，arm64-v8a，1080 × 2400、420 dpi。取自 [哔哩哔哩下载中心](https://app.bilibili.com/)当天的 [Android 64 位渠道](https://dl.hdslb.com/mobile/latest/android64/iBiliPlayer-bili.apk)，9.24.0 / `9240300`，单 APK，256,265,234 字节，SHA-256 `640808d91a9b8c51efe9056a984cddba3a67a99e2509dce52eb6b91dc0c1d09d`。下载入口会更新，复测应核对版本和摘要。原下载件 APK v2/v3 验签通过，签名与设备上的 9.20.0 不同。

- **隔离**：只改下载件的清单来隔离包名、组件、权限名、Provider 及任务，设置独立桌面名和 `testOnly`，使用本地测试签名。除清单和签名元数据外，逐项比对的 24,595 个条目内容一致，包括 DEX、资源和原生库。`com.redstar.bili.uitest` 与原包 `tv.danmaku.bili` 分属不同 UID。原包测试前后均为 `9200300`，安装文件 SHA-256 一致。未卸载原应用、复用原应用数据或修改框架作用域。
- **方法**：测试副本首次冷启动到协议页，`am start -W` 返回 `COLD`、1198 ms。首次设置由用户处理。由只指向副本的同签名 Android Instrumentation 运行项目的 `WindowBinding`、`HostViews` 和两个控制器，按前台生命周期挂载及恢复。用实际绘制后的控件尺寸和选中态判断结果，不以 `am start` 或仪器化进程的退出码代替 UI 断言。`com.redstar.bili.uitest` 不在正式模块的宿主白名单中；这些记录与上面的集成版验收不同。
- **失败基线**：未加载任何控制器时，副本在进入首页后已有 `SIGSEGV`、`SIGABRT` 和自行退出记录。测试中也遇到过启动超时及进程中断。尚无足够证据归因于具体组件、签名或设备；不将副本的故障推断为原签客户端故障。没有更改完整性检查。本次仅核实下列成功观测的窗口行为，不作稳定性或性能结论。

### 首页：原生五项 TabHost

`MainActivityV2` 的 `coordinatorLayout` 下为 `content` 和 `bottom_navigation`。后者实际类型为 `com.bilibili.lib.homepage.widget.TabHost`，不是此前在 9.20 观察到的单子项 Compose 容器。165 px 高的外框包含隐藏装扮层、分隔线和底部对齐的 126 px 点击行。仅对已确认的默认结构裁剪该行；显示装扮、层级不符、触摸区过小或宿主接管布局时退回原样。

实测发现宿主会在重排时将 `content.paddingBottom` 写回 126 px。改为保留原 padding，只通过内容容器底边距补差。本机本次底部 Insets 为 0，默认补 `21 + 11 = 32` px。下表为同一次运行中等待重新测量后取得的值；五项均为原对象，第一项选中，未重建按钮或改写业务路由。

| 状态 | 点击行左上角与宽高（px） | 内容容器 / 首页子布局高（px） | 额外底边距（px） |
|---|---|---|---|
| 默认 16 dp，及同一窗口重算 30 次后 | `(42,2253)`，996 × 126 | 2368 / 2242 | 32 |
| 关闭 | `(0,2274)`，1080 × 126 | 2400 / 2274 | 0 |
| 重开并选 24 dp | `(63,2253)`，954 × 126 | 2368 / 2242 | 32 |
| 恢复默认 | `(42,2253)`，996 × 126 | 2368 / 2242 | 32 |
| 解除绑定 | `(0,2274)`，1080 × 126 | 2400 / 2274 | 0 |

**触摸对照仅部分通过。** 首次模拟点击未改变选中项，检查窗口发现可点击的开屏层仍覆盖首页。等开屏自然结束、窗口获焦后，分别在原布局和悬浮布局下向副本窗口派发触摸，均观测到选中项从第 1 项「首页」切到第 5 项「我的」，按钮对象未变。此时宿主把底部 padding 从 126 改为 0，悬浮栏撤销裁剪和额外边距。两组均未取得回到首页的观测值，随后仪器化中断，同期有副本原生崩溃。不能据此认定往返、所有标签或长按已通过。

最终代码将宿主临时收回留白与永久布局不匹配分开处理。留白恢复后可重新启用，这个往返分支在同结构 Android 测试窗口验证；副本上重新等待开屏结束后复测通过的是上表六组首页状态。

### 竖屏普通详情：状态栏背景

由副本包内 `ACTION_VIEW` 打开公开普通视频，进入 `UnitedBizDetailsActivity`。实际父子关系符合 `TheseusAncestorLayout`、`video_area` / `video_container` 和兄弟 `appbar` / `collapsing_toolbar` / `nav_top_bar`。状态栏与挖孔的安全高度均为 126 px，只算一次。播放器原有黑色不透明背景从 y=126 开始，`TouchAwareToolbar` 高 147 px，测量后为 `INVISIBLE`，但父层可见、未折叠。原先按整个工具栏不可见退出，会导致沉浸不生效。

当时只在无需移动控件且有单个状态栏间隙时延伸纯色背景，仍由宿主控制工具栏显隐。实测控制器开启 → 关闭 → 重开 → 解绑依次为生效 → 撤销 → 生效 → 撤销。系统栏保持可见，工具栏平移为 0；开关切换前后 `SurfaceInternalView` 均在 `(0,126)`，1080 × 608。这只验证了背景，不代表真实视频画面已进入状态栏区域。

### 集成前的工程回归

- 最终 Debug、AndroidTest、Release 构建通过；JVM 15/15，零跳过。Lint 为 0 错误、5 警告、1 建议。调试签名及设备预览安装件摘要核对通过。未签名 Release 只有原包作用域，未打入预览页面、副本包名或临时测量器。
- [窗口仪器化测试](../app/src/androidTest/kotlin/com/redstar/redefinebili/WindowTest.kt)首次运行启动预览页超时，正常启动预览后重跑成功；最终构建 `OK (5 tests)`。新增原生装扮占位与点击行分离、留白撤销与恢复、装扮出现时回退，以及自动隐藏工具栏时的背景延伸与清理。这 5 项属于独立测试窗口，不是 5 项原签客户端测试。

## 9.20 与独立预览基线（2026-12-17）

历史版本仅作[功能对照](REFERENCE.md)。首轮验证悬浮导航和播放器沉浸，独立包 `com.redstar.redefinebili.debug` 和仪器化测试在 23116PN5BC 上运行，未在已有宿主启用任何加载器或重签宿主。

- 通过桌面主入口 `tv.danmaku.bili/.MainActivityV2` 冷启动已有 9.20.0 (9200300)，`am start -W` 返回 `Status: ok`、`TotalTime: 1085` ms（单次宿主观测，不与预览做性能比较）。启动时有推荐资料选择弹层，未填写或确认选项。原生树和无障碍树在弹层下仍能看见导航结构，并不等于此时实际可点。
- `app:id/coordinatorLayout` 内有 `app:id/content` 和 `app:id/tab_host`。后者是 `tv.danmaku.bili.home.components.bottomtab.WindowAwareComposeView`，只有一个 `androidx.compose.ui.platform.AndroidComposeView` 子项。其 5 个虚拟区域对应首页（选中）、关注（有角标）、中间动作、会员购、我的，边界 `[0,2274][1080,2400]`，每项 216 × 126 px。126 px 对应 48 dp。实际树不是旧资源布局里的独立 TabHost，不按内容文案定位，也不假定不同版本的标签 ID 一致。
- 普通详情页面适配依据是本机包里的 `layout/theseus_united_video_details` 与类定义，**不是实际播放时的运行树**。`TheseusAncestorLayout` 下的 `video_area` 包含 `video_container`，兄弟层依次为 `appbar` → `collapsing_toolbar` → `nav_top_bar` (`TouchAwareToolbar`)。直播、故事模式、平板布局和其他版本均不当作已支持。

## 0.1.0 代码和失败策略（历史）

参考同级 RedefineNCM_NPatch 的标准 Gradle Wrapper、API 102 元数据、进程筛选、Application 生命周期和不覆盖宿主快捷方式的设置入口。模块只注册生命周期和设置 Intent，宿主调用各执行一次；不复用网易云业务实现或安全兼容代码。生产构建不带预览 Activity、Compose、ReVanced、网络、悬浮窗权限或 libxposed API 实现。

| 路径 | 实现与回退 |
|---|---|
| [模块入口](../app/src/main/kotlin/com/redstar/redefinebili/BiliModule.kt) / [窗口识别](../app/src/main/kotlin/com/redstar/redefinebili/WindowBinding.kt) | 仅正式手机包两个精确构建及集成包 9240300 的主进程，核对 Activity 类。布局不匹配时保持原样，不拦截全局触摸或替换 Insets 监听器。暂停、销毁和窗口分离时解除绑定。 |
| [宿主底栏](../app/src/main/kotlin/com/redstar/redefinebili/navigation/HostDock.kt) | 直接缩进、圆角裁剪、抬高现有整行。按活动页面的现有留白算增量，仅在已确认的全高关注／会员购页面补完整留白；测量不符、容器忽略边距或属性被宿主改写即退出。内部点击、长按、角标、选中效果仍由原 Compose 内容或原生 TabHost 提供。不叠加第二层可触导航。 |
| [View 胶囊](../app/src/main/kotlin/com/redstar/redefinebili/navigation/FloatingDock.kt) | 预览的普通 ViewGroup 走原子控件布局和背景 Drawable，沿用同一批事件与状态；按原宽高和已用 Insets 算边距，降级后仍不足 48 dp 即还原。 |
| [播放器](../app/src/main/kotlin/com/redstar/redefinebili/player/ImmersivePlayer.kt) / [整页重排](../app/src/main/kotlin/com/redstar/redefinebili/player/DetailPage.kt) | 仅普通竖屏详情。9.24 的已确认结构只消除一次整页顶部预留，再复测渲染、进度和详情接缝，并给顶部工具栏保留安全位置。不直接操作 Surface，不读取或缩放视频帧，不更改系统栏可见性；未知交互层或尺寸变化时撤销。未匹配这一结构的旧适配仍只处理背景与工具栏，不报告画面贴顶。 |
| [设置](../app/src/main/kotlin/com/redstar/redefinebili/Preferences.kt) | 两项独立开关默认开，修改仅写当前应用本地偏好。预览从右上角进入；集成版通过桌面图标的「模块设置」进入，仅在有名额时添加，不挤掉原快捷方式。 |

## 独立预览首轮验证结果（2026-12-17）

- 使用 JDK 21、Gradle 9.4.1、AGP 9.2.1、SDK 37.0 / Build Tools 37.0.0 构建。开发机为 Linux arm64，使用本地 SDK 已配置的 aapt2 包装程序。调试包签名验证通过；Release 未签名，APK 内有 `META-INF/xposed/` 三项元数据及唯一入口定义，未打入框架 API 类和调试页面。
- `:app:testDebugUnitTest`：14 通过，0 失败、0 跳过。包括进程/版本、宽窄边界、触摸区、系统栏去重、工具栏增量避让及不可用布局。`:app:lintDebug`：0 错误；5 警告（测试依赖更新、两个代码创建的 View 构造器、两处文案本地化），1 条快捷方式统计建议。
- [仪器化测试](../app/src/androidTest/kotlin/com/redstar/redefinebili/WindowTest.kt)：指定测试机 `OK (3 tests)`。验证控件身份、选中和角标、关闭与重开、单子项容器 30 次刷新无边距累加、宿主新值不被恢复覆盖、兄弟工具栏 30 轮应用及撤销。后两项使用同结构的测试控件，不加载第三方客户端。
- 首次预览冷启动在 Android 17 上因读取 `window.insetsController` 过早失败，已改为先初始化 decor。修复后观察到 `LaunchState: COLD`、`TotalTime: 1231` ms，进程存活且预览首屏可交互。默认 5 项，首项 `[42,2211][241,2379]`，水平 16 dp、底部 8 dp、栏高 64 dp。点动态后未读角标消失，发布取消仍选中动态。
- [界面回归](../tools/check_preview.py) 在指定测试机通过。3–6 项各自含发布、无发布共 8 种布局；关闭底栏后左边距从 42 px 变成 0，强制重启预览仍为 0。重开并选 24 dp 实测 63 px，恢复默认回到 42 px。两个开关独立；全屏可分别用系统返回和页面按钮退出，再返回首页时只有一条导航。另测打开搜索键盘时导航节点消失，关闭搜索后恢复。
- 预览播放器对比：在状态栏内避开系统图标的 `(30,114)` 采样，沉浸开启 → 关闭 → 恢复默认为 `#0F1522 → #000000 → #0F1522`。三次返回键 `[0,131][126,257]`、进度条 `[126,596][954,733]`、全屏键 `[954,601][1080,727]` 均相同。这是静态插画和播放器背景的验证，不代表真实媒体播放测试。
- 将源码和 Gradle 配置单独复制到空目录，沿用公共 SDK 与依赖缓存离线构建，120 个任务全部执行成功。设备已安装的预览包与本轮调试产物 SHA-256 一致：`24c69d77d60d37edfbe264afdbccf11ce56b1fc92ad4831ac243e13faba58aa3`。该值只对应本次签名构建，不要求其他环境使用相同调试签名。

## 0.1.0 尚未验收（历史）

未验收原签环境、其他版本和长期稳定性。9.20.0 仍为候选，未确认运行时内容留白、容器边距及详情工具栏的贴顶与回退条件。完整标签往返、全屏转场、实际音视频与字幕、深浅色、大字体、TalkBack、分屏、画中画、三键导航和与原版对照的性能矩阵均未完成验收。
