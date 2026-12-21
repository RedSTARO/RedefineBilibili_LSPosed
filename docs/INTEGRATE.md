# NPatch 本机集成 · B 站 ARM64

集成版桌面名称 **RedefineBili**，只内嵌本项目 Release 模块 `com.redstar.redefinebili`，以 NPatch Integrated 模式加载，不依赖管理器或 Root，不是 B 站官方发行。默认采用下列 9.24.0 并存方案。首启协议由使用者自行处理。

## 9.24.0 并存版固定输入

默认 `official-coexist` 的安装 ID 是 `com.redstar.redefinebili.bili`，独立签名，不覆盖 `tv.danmaku.bili`，不继承原版数据。

| 输入 | 要求 |
|---|---|
| 宿主 `.local/integration/official.apk` | [哔哩哔哩下载中心](https://app.bilibili.com/) 的 [Android 64 位 APK](https://dl.hdslb.com/mobile/latest/android64/iBiliPlayer-bili.apk)，2026-12-18 核对版本为 **9.24.0 / 9240300**，SHA-256 `640808d91a9b8c51efe9056a984cddba3a67a99e2509dce52eb6b91dc0c1d09d`，原签证书 SHA-256 `93ba270f5521139ecafe4bb638ac5b1198bc548f62d9fd8f8580a079faf5910e`。滚动下载链接换版时脚本会拒绝，不自动切换渠道或版本。 |
| `.local/integration/jar-v1.1.0-876-release.jar` | [7723mod/NPatch](https://github.com/7723mod/NPatch) build 876，源码提交 `624973e`，[Actions 构建](https://github.com/7723mod/NPatch/actions/runs/48352968430)，SHA-256 `3131020aa5c78485bf6a6671d2d20d938a82a67b77830583b5a1c0277a46df32`。自行准备本地 JAR，公开旧版 Release 不可替代。 |
| 工具 | Python 3.11+、JDK 21、Android SDK Platform 37.0 / Build Tools 37.0.0。设置 `JAVA_HOME`（也可为打包单独设置 `JAVA21_HOME`）和 `ANDROID_HOME`。 |
| 签名 | 自备 PKCS12，默认路径 `.local/signing/release.p12`、别名 `redefinebili`。模块和集成包用同一证书；不使用官方发行证书。 |

打包参考 [RedefineNCM_NPatch](https://github.com/RedSTARO/RedefineNCM_NPatch) 的固定输入、独立签名、模块内嵌与冷启动检查。**不复用它的网易云安全检查兼容代码。** NPatch build 876 在关闭签名绕过时从外层 APK 加载代码；只把 DEX 放进内嵌 `origin.apk` 的入口模式在本机报 `HiltApplication` 找不到。这里保留 39 个逐字节不变的宿主 DEX，只追加一个标准 NPatch 引导 DEX；外层清单明确声明 NPatch 引导工厂。未改宿主代码、关闭宿主完整性检查或伪装签名。见[工具来源与许可](../THIRD_PARTY_NOTICES.md)。

## 构建和签名

在仓库根目录运行。签名口令请从可信终端读入 `REDEFINEBILI_STORE_PASS`，不要写入命令行、文档或 Git。模块构建和本机打包都不要求检出同级仓库。

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
mkdir -p .local/integration
module=.local/integration/RedefineBili-0.1.0-module-release.apk
python3 tools/check_module.py app/build/outputs/apk/release/app-release-unsigned.apk
"$JAVA_HOME/bin/java" -jar "$ANDROID_HOME/build-tools/37.0.0/lib/apksigner.jar" sign \
  --ks .local/signing/release.p12 --ks-key-alias redefinebili \
  --ks-pass env:REDEFINEBILI_STORE_PASS --key-pass env:REDEFINEBILI_STORE_PASS \
  --v4-signing-enabled false --out "$module" app/build/outputs/apk/release/app-release-unsigned.apk
python3 tools/pack_entry.py --module "$module" \
  --output .local/integration/RedefineBili-0.1.0-Bili-9.24.0-arm64.apk
unset REDEFINEBILI_STORE_PASS
```

打包前检查确切版本、原签及安装 ID，核对 API 102 入口、作用域、组件和定义类名冲突。打包后检验外包签名、引导配置、唯一的内嵌模块、原始 APK 和宿主 DEX 内容、对齐及清单隔离。自有权限、已注册的 Provider 和任务归属与原包分开；不改 `<queries>` 下的声明。默认不覆盖结果，复测同路径须显式传 `--overwrite`。脚本不执行安装、联网下载或设备修改。

## 指定设备验收

在有权测试的解锁 ARM64 设备上，先核对成功输出的包名、证书与摘要，再手动安装独立测试包。首装不用 `-r`；仅更新同一集成版时使用 `-r`。不卸载原版或清理用户数据。

```bash
adb -s "$TEST_SERIAL" install --user 0 .local/integration/RedefineBili-0.1.0-Bili-9.24.0-arm64.apk
python3 tools/check_startup.py -s "$TEST_SERIAL"
```

冷启动脚本只重启集成包，核对启动 ID、10 秒同一主进程、窗口焦点、同次日志的 NPatch 内嵌模式和模块版本。**通过不代表已进入首页**，首次启动可能仍显示协议页。窗口验收：在「首页 → 关注 → 会员购 → 首页」切换，检查原生底栏边距、选中态和滚动区末尾；长按桌面 **RedefineBili → 模块设置** 对比开与关。打开普通竖屏视频时，请对比**视频画面**是否进入状态栏下方，不把背景颜色变化计为画面生效；同时检查状态图标、返回／更多按钮和进度条位置。[设备记录](DEVICE.md)列出已验证项目。发布或分享第三方宿主及集成 APK 需要另行授权，仓库只保留模块源码和本地构建工具。
