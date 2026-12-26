# LSPosed 本机集成 · B 站 ARM64（历史流程）

> **当前带统一设置页的模块不适用下述打包流程。** 本地离线检查确认，新增的 AndroidX / Compose 依赖在原签客户端中已有同名定义，`pack_entry.py` 的 `check_classpaths` 会拒绝打包。保留原有检查，不绕过类冲突；旧集成包不含新同步代码，仅另装模块无法迁移旧集成包。请使用标准 [LSPosed 独立模块](../README.md#使用和预览)。下文仅记录旧版测试环境。

集成版桌面名称 **RedefineBili**，只内嵌本项目 Release 模块 `com.redstar.redefinebili`，以 LSPosed Integrated 模式加载，不依赖管理器或 Root，不是 B 站官方发行。首启协议由使用者自行处理。

## 原包名版输入

当前脚本只提供 `official-original`，安装 ID **`tv.danmaku.bili`**。与官方版同包名、不同签名，**不能并存，也不能覆盖安装官方版**。请使用未安装冲突包的专用测试设备，不要为测试卸载原版或清空数据。

| 输入 | 要求 |
|---|---|
| 宿主 `.local/integration/official.apk` | [哔哩哔哩下载中心](https://app.bilibili.com/) 的原签 Android ARM64 单 APK，或用 `--host` 指定本地文件。校验包名、启动页、组件工厂和原签证书 SHA-256 `93ba270f5521139ecafe4bb638ac5b1198bc548f62d9fd8f8580a079faf5910e`。不限定客户端版本；复现实验可用 `--host-sha256` 额外指定输入摘要。 |
| `.local/integration/jar-v1.1.0-876-release.jar` | [7723mod/NPatch](https://github.com/7723mod/NPatch) build 876，源码提交 `624973e`，[Actions 构建](https://github.com/7723mod/NPatch/actions/runs/48352968430)，SHA-256 `3131020aa5c78485bf6a6671d2d20d938a82a67b77830583b5a1c0277a46df32`。自行准备本地 JAR，公开旧版 Release 不可替代。 |
| 工具 | Python 3.11+、JDK 21、Android SDK Platform 37.0 / Build Tools 37.0.0。设置 `JAVA_HOME`（也可为打包单独设置 `JAVA21_HOME`）和 `ANDROID_HOME`。 |
| 签名 | 自备 PKCS12，默认路径 `.local/signing/release.p12`、别名 `redefinebili`。模块和集成包用同一证书；不使用官方发行证书。 |

打包参考 [RedefineNCM_NPatch](https://github.com/RedSTARO/RedefineNCM_NPatch) 的独立签名、模块内嵌与冷启动检查。**不复用它的网易云安全检查兼容代码。** LSPosed build 876 在关闭签名绕过时从外层 APK 加载代码；只把 DEX 放进内嵌 `origin.apk` 的入口模式在本机报 `HiltApplication` 找不到。这里保留所有逐字节不变的宿主 DEX，只追加一个标准 LSPosed 引导 DEX；外层清单明确声明 LSPosed 引导工厂。未改宿主代码、关闭宿主完整性检查或伪装签名。见[工具来源与许可](../THIRD_PARTY_NOTICES.md)。

## 构建和签名

在仓库根目录运行。签名口令请从可信终端读入 `REDEFINEBILI_STORE_PASS`，不要写入命令行、文档或 Git。模块构建和本机打包都不要求检出同级仓库。

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
mkdir -p .local/integration
module=.local/integration/RedefineBili-module-release.apk
apk=.local/integration/RedefineBili-arm64.apk
python3 tools/check_module.py app/build/outputs/apk/release/app-release-unsigned.apk
"$JAVA_HOME/bin/java" -jar "$ANDROID_HOME/build-tools/37.0.0/lib/apksigner.jar" sign \
  --ks .local/signing/release.p12 --ks-key-alias redefinebili \
  --ks-pass env:REDEFINEBILI_STORE_PASS --key-pass env:REDEFINEBILI_STORE_PASS \
  --v4-signing-enabled false --out "$module" app/build/outputs/apk/release/app-release-unsigned.apk
python3 tools/pack_entry.py --module "$module" --output "$apk"
unset REDEFINEBILI_STORE_PASS
```

打包前检查实际启动页、原签及安装 ID，核对 API 102 入口、作用域、组件和定义类名冲突。打包后检验外包签名、引导配置、唯一的内嵌模块、原始 APK 和宿主 DEX 内容、对齐及清单。宿主的版本信息、权限、Provider 和任务归属沿用原包声明，不做并存隔离。默认不覆盖结果，复测同路径须显式传 `--overwrite`。脚本不执行安装、联网下载或设备修改。

## 指定设备验收

仅在获授权的专用 ARM64 测试设备上执行。确认 `TEST_SERIAL`、上一步输出的 `apk` 路径、包名、证书与摘要。以下为首装；仅更新签名一致的集成测试版时使用 `-r`。如发现其他签名的同名包，请停止。

```bash
adb -s "${TEST_SERIAL:?}" install --user 0 "${apk:?}"
python3 tools/check_startup.py -s "$TEST_SERIAL" --apk "$apk"
```

冷启动脚本先比对已安装 APK 和 `--apk` 的 SHA-256，一致后才重启集成包，核对启动 ID、10 秒同一主进程、窗口焦点、同次日志的 LSPosed 内嵌模式和模块初始化回调。**通过不代表已进入首页**，首次启动可能仍显示协议页。漫游增强关闭时，在「首页 → 关注 → 会员购 → 首页」切换，检查原生底栏边距、选中态和滚动区末尾。普通竖屏请核对**视频画面**是否进入状态栏下方，不能只看背景颜色变化。横竖全屏与分组选项按[回归清单](ROAMING.md)验收。[旧版设备记录](DEVICE.md)不能替代本次实播。发布或分享第三方宿主及集成 APK 需要另行授权，仓库只保留模块源码和本地构建工具。
