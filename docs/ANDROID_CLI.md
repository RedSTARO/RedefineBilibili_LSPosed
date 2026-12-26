# Android CLI 工作流适配

## 1. 环境

准备 Android CLI、JDK 17 或 21、Android SDK Platform 37、Build Tools 37.0.0 和 platform-tools。将 `JAVA_HOME` 与 `ANDROID_HOME` 指向本机安装目录。也可以在未跟踪的 `local.properties` 设置 `sdk.dir`。

## 2. 架构与本机配置

若 ARM64 主机无法运行 Maven 提供的 x86_64 `aapt2`，请在用户级 Gradle 配置中用 `android.aapt2FromMavenOverride` 指定可用的 `aapt2`。文件名必须以 `aapt2` 结尾。不要把本机路径、代理或设备标识写入项目。

## 3. 构建

```sh
export PATH="$JAVA_HOME/bin:$PATH"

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

- 旧版实测 `android run` 部署 debug 包并前台化 `DemoActivity`；首装为 Standard Install，更新走 delta。新版入口改为统一设置，须先从「更多 → 打开本地预览」进入，预览页齿轮可返回同一套设置。
- `android layout` 比旧 `adb shell uiautomator dump`（`.local/*.xmltree` 手工流程）信息更全：带交互能力、状态与中心坐标，可直接喂给 `android input`。
- 选择器点击要求目标应用在前台且元素匹配；`--match=first|single`、`--wait`、`--idle-timeout` 可调。
- 用 `adb devices` 选定一台已授权的设备，设置 `TEST_SERIAL`。操作前检查目标应用是否在前台。

## 5. 产物检查与既有工具的关系

- `android analyze app/build/outputs/apk/release/app-release-unsigned.apk` 输出包名、版本、声明权限、AGP 版本、R8 开关与 dex 启发混淆率——适合发布前快查。
- `tools/check_module.py`（API 102 入口、作用域、组件与定义类冲突）与 `tools/pack_entry.py`、`tools/check_startup.py` 覆盖 LSPosed 集成特有检查，CLI 不认识 LSPosed 集成模式，**二者继续保留**，CLI 作补充而非替代。

历史集成版的 AndroidX 类名冲突限制见 [INTEGRATE.md](INTEGRATE.md)。验收步骤见 [preview-settings.xml](../journeys/preview-settings.xml)。
