# Android CLI 工作流适配

Google 的 `android` CLI（本机 `/usr/local/bin/android`，版本 `1.1.17205650`）已可用。本文记录本项目接入该工作流的已验证事实、已做的环境适配和推荐用法。所有命令均于 2026-12-21 在本机实测。

## 1. 已验证的环境基线

| 项 | 状态 |
|---|---|
| CLI | `/usr/local/bin/android`，v1.1.17205650 |
| CLI 管理的 SDK | `/home/redstar/Android/Sdk`；已装 `platforms/android-37.0`、`build-tools/37.0.0`、`platform-tools`（`android sdk install platforms/android-37.0 build-tools/37.0.0 platform-tools`） |
| JDK | 需 17+；本机 `~/.jdks/jdk-21.0.13.1+2` 可用。交互式 shell 由 `~/.bashrc`（redefinencm-dev 的 jvm-env.sh）提供 JAVA_HOME；非交互/代理调用需显式 `export JAVA_HOME` |
| 主机架构 | aarch64 Debian 13，无 `/lib64/ld-linux-x86-64.so.2`；x86_64 二进制经 `qemu-x86_64` + `~/.local/share/remote-build/cross` 的 glibc 运行 |

## 2. 已落地的环境适配（本机，不进仓库）

1. **`local.properties`**（已 gitignore）：`sdk.dir=/home/redstar/Android/Sdk`。
   没有它时 Gradle/CLI 都找不到 SDK：`android describe` 的模型导出会报 “SDK location not found”，`android build` 无法解析 Android 项目模型。加上后 `android describe` 能列出 debug/release 变体及 APK 路径（并写出 `app/build/AndroidProject.json`、`BasicAndroidProject.json`，可供自动化消费）。
2. **aapt2 的 qemu 包装**：`~/.local/share/remote-build/aapt2-qemu/aapt2`（shell 脚本，`exec qemu-x86_64 <cross glibc loader> --library-path <cross lib> ~/Android/Sdk/build-tools/37.0.0/aapt2 "$@"`）。
   原因：AGP 9.2.1 默认用 Maven 的 x86_64 aapt2，本机无 x86_64 动态加载器，daemon 启动失败。
   注意两点：AGP 9 校验覆盖路径**必须以 `aapt2` 结尾**（`endsWith(FN_AAPT2)`，取父目录作 aapt2 目录），脚本名不能带后缀；包装脚本可正常服务 aapt2 daemon 协议。
3. **用户级 Gradle 配置** `~/.gradle/gradle.properties`：
   `android.aapt2FromMavenOverride=/home/redstar/.local/share/remote-build/aapt2-qemu/aapt2`
   机器级生效，仓库无需改动；`./gradlew` 与 `android build` 共用。

## 3. 构建

```sh
export JAVA_HOME="$HOME/.jdks/jdk-21.0.13.1+2"; export PATH="$JAVA_HOME/bin:$PATH"

android describe --project_dir .                 # 项目模型：变体 + APK 路径
android build --build-working-dir app            # 默认目标 :app:assembleDebug
android build 'gradle://app?assembleRelease'     # 引用语法 system://path?target
android build --build-working-dir app -- assembleRelease   # 追加构建参数
```

仓库根目录直接 `android build` 会解析成根工程并跑 `:assembleDebug`（根工程无此任务而失败）；必须用 `--build-working-dir app` 或 `gradle://app?<task>` 引用。纯 `./gradlew` 同样受益（用户级覆盖生效），二者已实测 BUILD SUCCESSFUL。

## 4. 部署与设备交互

```sh
android install --device "$TEST_SERIAL" app/build/outputs/apk/debug/app-debug.apk   # 增量优化安装
android run --device "$TEST_SERIAL" app/build/outputs/apk/debug/app-debug.apk       # 部署并启动
android layout --device "$TEST_SERIAL" -o layout.json        # UI 树：package/text/content-desc/resource-id/interactions/center/bounds
android screen capture --device "$TEST_SERIAL" -o s.png      # 截图；--annotate 加编号
android input tap --device "$TEST_SERIAL" 'desc=模块设置'    # 选择器键：desc、id、text 等（content-desc/description 非法）
```

- 实测 `android run` 部署 debug 包并前台化 `DemoActivity`；首装为 Standard Install，更新走 delta。
- `android layout` 比旧 `adb shell uiautomator dump`（`.local/*.xmltree` 手工流程）信息更全：带交互能力、状态与中心坐标，可直接喂给 `android input`。
- 选择器点击要求目标应用在前台且元素匹配；`--match=first|single`、`--wait`、`--idle-timeout` 可调。
- 设备串口：`10.209.30.125:5555`、`10.209.31.97:*`、`emulator-5554`（Android 17）。**该设备当前有人同时使用（前台会被微信等抢走）**，验收时先确认前台再操作，且始终带 `--device`。

## 5. 产物检查与既有工具的关系

- `android analyze app/build/outputs/apk/release/app-release-unsigned.apk` 输出包名、版本、声明权限、AGP 版本、R8 开关与 dex 启发混淆率——适合发布前快查。
- `tools/check_module.py`（API 102 入口、作用域、组件与定义类冲突）与 `tools/pack_entry.py`、`tools/check_startup.py` 覆盖 LSPosed 集成特有检查，CLI 不认识 LSPosed 集成模式，**二者继续保留**，CLI 作补充而非替代。

## 6. 其他可用能力

- `android docs search "<关键词>"` / `android docs fetch kb://...`：官方知识库检索（首次自动下载索引），适合查 WindowInsets、折叠屏、媒体会话等适配资料。
- `android studio version-lookup|find-declaration|find-usages|analyze-file`：需 Android Studio（Quail+）在运行；可用于核对 androidx/libxposed 依赖版本与符号用法。本机当前未运行 Studio。
- `android profiler systemtrace|heapdump|leakcanary`：播放器卡顿、合成开销与泄漏测量，可服务沉浸播放验收。
- `android signals`：Crashlytics 崩溃/ANR 遥测；本项目尚未接 Crashlytics，属可选后续。
- `android emulator list|create|start|stop`：AVD 管理；本机当前无本地 AVD。
- `android skills list|add`：CLI 自带技能库（adaptive、agp-9-upgrade 等），代理执行安卓任务时可装用。
- **Journey 测试**：XML 描述验收步骤、由代理逐步执行并出报告。示例见 `journeys/preview-settings.xml`。

## 7. 注意事项

- `android describe`/模型导出依赖 Gradle 能找到 SDK（见第 2 节），否则报 “No Android project model available”。
- CLI 管理的 platform-tools 是 x86_64，在本机直接执行会因缺加载器失败；设备命令实测走系统 aarch64 adb（`/usr/bin/adb`），无需干预。若将来 CLI 强制用自带 adb，可按第 2 节同样方式加 qemu 包装。
- 覆盖属性 `android.aapt2FromMavenOverride` 带 experimental 警告，属预期。
- 集成版（`tv.danmaku.bili` 同包名不同签名）仍按 [INTEGRATE.md](INTEGRATE.md) 的 pack_entry 流程验收；CLI 的 install/run 面向模块包与预览包。