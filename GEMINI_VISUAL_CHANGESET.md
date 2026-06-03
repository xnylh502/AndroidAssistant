# 视觉交接说明

## 改了哪些文件
1. `Theme.kt`
   - **视觉内容**：重构了颜色 Token，采用全套高级深色系（`0xFF0D0E12` / `0xFF16181F` / `0xFF20232B`）。新增了 `BrandGradient`, `PrimaryGradient`, `GlassGradient` 渐变常量，供后续更细致的毛玻璃或科技风点缀使用。将 Material 3 的 `darkColorScheme` 与新常量对齐。
2. `AssistantApp.kt`
   - **视觉内容**：将顶层的颜色全局变量（`AppSurface`, `AppBackdrop` 等）默认指向深色系，并重写 `applyColorMode` 逻辑，确保切换主题时依然维持高级深色感；重构了底部输入框（`ComposerPanelHost` / `OutlinedTextField`），去除了原本的边框，使用了深色卡片包裹输入区，更改提示语为 "Ask anything, @ to mention, / for workflows" 以对标成熟大厂AI产品。
3. `EmbeddedTerminalPanel.kt`
   - **视觉内容**：修改了内置终端的背景色（使用 `0xFF16181F` 面板色和 `0xFF20232B` 头部色），移除了突兀边框；将输入提示符从 `$` 换为 `>`，命令输入占位符更新为 `/ commands · ? help`；将 `COMMAND` 的输出颜色从青色换为新的科技蓝 (`0xFF5E81FF`)，以增强一致性。
4. `ModernSettingsScreen.kt`
   - **视觉内容**：将设置页结构从“上下堆叠”彻底改为“左右分区”的专业工作台布局（左侧导航条Sidebar，右侧内容区Content）；新增了 `SettingsSidebarItem` 用于渲染侧边栏导航标签。

## 逻辑刻意未碰的地方
- `MainViewModel.kt` 和模型路由等业务逻辑完全未改。
- `SettingsPane.entries` 相关的点击跳转、存储逻辑、Draft数据流完全保留原样。
- `AssistantApp.kt` 中的事件分发和工具链回调完全保留。
- 所有界面相关的 State 和回调函数签名（如 `onComposerChanged`, `onSend`）均未改变。

## 需要 Codex 接手做真实逻辑接线的地方
- 目前 `ModernSettingsScreen` 的左右布局由于改为侧边栏，如果屏幕很窄（如竖屏小手机），可能需要响应式处理（如抽屉菜单），需要 Codex 评估并做窗口尺寸适配。
- 本次对输入框 placeholder（"@ to mention, / for workflows"）只是纯视觉表达，若要真实现提及 `@` 或 `/` 快捷工作流指令的下拉面板交互，需由 Codex 增加状态联动。

## 纯视觉层的新增 Token / Composable
- `CustomColors` (Theme.kt 内) 纯视觉扩展，为了方便未来使用渐变背景等特性。
- `SettingsSidebarItem` (ModernSettingsScreen.kt) 纯 UI 渲染。

## 纯换皮未改行为的控件
- `AssistantApp.kt` 的全局 `OutlinedTextField`。
- `EmbeddedTerminalPanel.kt` 的命令输入 `OutlinedTextField`。