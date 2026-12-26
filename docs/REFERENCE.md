# 历史功能对照

本页保留首轮适配的行为边界、验收建议及公开上游路径，不记录任何设备的偏好值或个人规则。当前版本的实现范围以[适配清单](ROAMING.md)为准。

| 设置 / 场景 | 预期验证与冲突处理 | 历史对照（相对于 `patches/`） | 建议 / 确认 |
|---|---|---|---|
| 首页 → 底部显示、默认页、侧栏 | 集合不表示顺序；旧实现先筛 ID 再把“我的”移到侧栏。只装饰最终原栏，不在未知版本硬塞标签、不自动新增发布；测试首页重选、取消动作、返回、角标 | `json/JSONPatch.java#customizeHomeTab`；默认页版本待核 | 首轮只兼容现有布局；改名单及侧栏另确认 |
| 首页 → 顶部分页 | 分别验证顶部标签、游戏、活动、个性化引导，未找到保留原样 | `json/JSONPatch.java#configTab`、`protobuf/hooks/ResourceTopActivity.kt` | 暂缓 / 待确认 |
| 首页 → 推荐过滤 | 只影响已确认的推荐分类，不把它当底部菜单、不自动扩至热门或相关推荐；空列表应能撤销 | `json/PegasusPatch.java` | 暂缓 / 待确认 |
| 动态、直播 | 只处理同城、校园、直播横幅；不影响返回与其它分页 | `protobuf/hooks/DynTab.kt`；直播项待核 | 暂缓 / 待确认 |
| 播放器 → 半屏、方向、小窗 | 历史枚举 1 表示跟随全屏，不代表强制最高；旧版方向项有 HD 条件，小窗父开关待核。与状态栏透明分开验收 | `VideoQualityPatch.java`、`BLRoutePatch.kt`；小窗项待核 | 暂缓 / 待确认 |
| 视频详情 → 界面 | 按对应标签、提示、预约、充电和展示位逐项验收；不能误隐藏播放器控件 | `protobuf/ViewUniteReplyHook.kt`、`okhttp/hooks/DmQoeShow.kt` 等；新版展示位待核 | 暂缓 / 待确认 |
| 详情、个人页、分享 | 分开核对收藏选择、时间点、数量、AV 号、分享参数、原生通知、开屏；不能改业务登录或授权 | `ConfigPatch.kt`、`ForceCommentNavigablePatch.kt`、`NumberFormatPatch.kt`、`okhttp/hooks/ShareClick.kt`、`MusicNotificationPatch.kt`、`json/JSONPatch.java` | 暂缓 / 待确认 |
| 其他开关及运行态 | 提示、运行状态、隐私与系统行为不属于导航或沉浸。尤其不在新模块开放私有数据目录 | `settings/Settings.kt`（项目根相对路径见下）；新版含义待核 | 不纳入首轮 |
| 非本期客户端显示范围 | 不修改播放限制、可见性权限、奖励、账户操作或访问控制 | 仅登记 | 不纳入 |

## 上游核对

[BiliRoamingX/BiliRoamingX](https://github.com/BiliRoamingX/BiliRoamingX/tree/ae58109f3acdd53ec2d2b3fb439c2a2ef1886221) 可核对的 `main` 为 `ae58109f3acdd53ec2d2b3fb439c2a2ef1886221`（2024-09-24），未查到 `1.28.4` 对应标签。历史源码位置是 `integrations/app/src/main/java/app/revanced/bilibili/`，历史枚举及标题是 `patches/src/main/resources/bilibili/host/values/{arrays,strings}.xml`。该提交根目录为 [GPL v3 许可文本](https://github.com/BiliRoamingX/BiliRoamingX/blob/ae58109f3acdd53ec2d2b3fb439c2a2ef1886221/LICENSE)。**对应的上游提交、许可及逐函数映射待核实**，不从历史版直接拷贝，不把与新版等价当作已验证事实。
