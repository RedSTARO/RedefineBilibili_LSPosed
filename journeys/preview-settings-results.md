# Journey: 预览包设置入口与悬浮底栏切换

执行设备：`198.18.0.1:34731`（23116PN5BC / shennong，Android 17 / API 37）。
执行日期：2026-12-21。执行方式：android-cli 技能逐步执行 `journeys/preview-settings.xml`。

## Results

### Action: 用 android run --device="$TEST_SERIAL" 部署并启动 app/build/outputs/apk/debug/app-debug.apk ✅
- **Commands**:
  - `android run --device=198.18.0.1:34731 app/build/outputs/apk/debug/app-debug.apk`
- **Comment**: Delta install（266.80 KB patch），部署成功并启动 `DemoActivity`。

### Action: 确认前台窗口包名为 com.redstar.redefinebili.debug（android layout） ✅
- **Commands**:
  - `android layout --device=198.18.0.1:34731 --flat`
- **Screenshot**: [journey-preview-home.png](../.local/test-2026-12-21/journey-preview-home.png)
- **Comment**: 前台窗口 `com.redstar.redefinebili.debug`（`active=true, focused=true`，标题「RedefineBili · 预览」）；悬浮胶囊底栏 4 项 + 发布动作，首页选中，动态带 99+ 角标。布局与截图一致。

### Action: 点击 content-desc 为「模块设置」的图标（android input tap 'desc=模块设置'） ✅
- **Commands**:
  - `android input tap --device=198.18.0.1:34731 'desc=模块设置'`
- **Comment**: 弹出「RedefineBili 设置」面板：悬浮导航（启用悬浮底栏/紧凑样式/减少动态效果/水平边距 8·16·24）、播放器显示（播放器状态栏沉浸/去除全屏顶部渐变）、漫游增强（启用漫游增强）与恢复默认/取消/应用。

### Action: 确认设置面板出现，且含「启用漫游增强」开关 ✅
- **Comment**: 面板含「启用漫游增强」Switch（默认关闭），符合 0.2.0 说明；提示文案「这里只预览设置。增强功能仅在 9.24.0 集成版生效。」

### Action: 点击悬浮底栏「收藏」标签，确认其选中态变化 ❌
- **Commands**:
  - `adb -s 198.18.0.1:34731 shell input tap 738 2295`
- **Comment**: 设置面板打开时点击底栏坐标，落点在面板卡片之外，被面板的"点击外部取消"消费：面板关闭、选中态仍为「首页」。补充对照：面板关闭后同一坐标点击「收藏，第 3 项，共 4 项」选中态正确变为 SELECTED。Journey 假设面板打开时底栏仍可点，而本应用的面板是可外部取消的对话框——应用与 journey 不一致，按规则记失败。

### Action: 点「确定」关闭设置面板并确认回到预览首页
- **Comment**: 未评估（journey 在上一动作失败后结束）。主面板按钮为「恢复默认 / 取消 / 应用」，无「确定」；「确定」只存在于漫游分组弹窗。补充对照：点「应用」可关闭面板并回到预览首页，底栏保持 4 项 + 发布、选中态不变。

## 结论

6 个动作中 4 个通过、1 个失败、1 个未评估。失败项源于设置面板的交互模型（外部取消）与 journey 文本假设不符；底栏标签切换本身在面板关闭后工作正常。建议 journey 增加"先关闭/应用面板再点底栏"或改点「应用」一步。