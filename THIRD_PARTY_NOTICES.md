# 设置组件与集成工具来源及许可

- [统一设置页和模块协议](app/src/main/kotlin/com/redstar/settings/)来自 RedSTAR_LSPosed kit v1，版权所有 © 2026 RedSTARO，保留 [MIT 许可](LICENSES/RedSTAR-MIT.txt)。应用设置界面使用 [Miuix](https://github.com/compose-miuix-ui/miuix) 和 AndroidX Compose（Apache-2.0），不将界面组件注册进宿主。

- [打包脚本](tools/pack_entry.py)、[集成归档工具](tools/IntegrationEntry.java)、[模块校验](tools/check_module.py)和[冷启动校验](tools/check_startup.py) 参考并改编自 [RedSTARO/RedefineNCM_NPatch](https://github.com/RedSTARO/RedefineNCM_NPatch/tree/ebac5d08019b89be95fbd7c88dc1dbeac34aa004) 的配套脚本。版权所有 © RedefineNCM_NPatch 贡献者。改动包括 B 站原签输入校验、保留原包名、无签名绕过的 DEX 打包和验收断言。改编工具保留 [AGPL-3.0-only](LICENSES/AGPL-3.0-only.txt) 许可。
- NPatch build 876 的加载器和构建时清单、ZIP 与签名工具由使用者本地提供。本项目没有修改或入库这些二进制。版权所有 © [NPatch](https://github.com/7723mod/NPatch) 贡献者，GNU GPL v3；[对应源码](https://github.com/7723mod/NPatch/tree/624973e)，构建需初始化其固定的子模块。具体输入见[本机集成](docs/INTEGRATE.md)。
- 第三方宿主 APK 及其中的资源、代码仍归各自权利人所有，不随上述许可授权，也不纳入本仓库。
