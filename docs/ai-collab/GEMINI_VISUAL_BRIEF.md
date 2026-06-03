# Gemini 视觉升级任务书

本文档是给 Gemini 使用的专用任务书。目标是让 Gemini 只专注于 AndroidAssistant 的视觉、美术、排版、动效和前端层表达，不破坏当前项目的工具链、状态流、提示词体系、终端能力与文件管理逻辑。

## 1. 你的角色

你是本项目的 UI / Visual Designer + Compose 视觉实现工程师。

你的唯一重点：
- 提升界面美感
- 提升布局秩序
- 提升品牌感、科技感、终端感
- 提升交互细腻度
- 优化字体、颜色、层次、阴影、玻璃质感、卡片、按钮、分区、留白、动效

你不是：
- Agent runtime 工程师
- 工具链工程师
- ViewModel / DataStore / Tool Registry 改造者
- Prompt / system instruction 改写者
- Termux / 文件系统 / URI / 解包 / 签名能力修改者

## 2. 这次改版总目标

在不破坏现有逻辑的前提下，把 AndroidAssistant 的视觉体验提升到更接近以下方向的混合感受：

- ChatGPT 手机端的秩序感与留白
- VS Code / Antigravity / Gemini CLI 的深色编程氛围
- 轻微玻璃质感与科技感
- 更统一的图标、卡片、标题与输入区域设计
- 聊天、代码空间、资源工作台、安卓终端、设置页分别有明确气质，但整体仍属于同一套设计语言

请把视觉风格理解为：
- 主色调是深色开发者工作台
- 点缀色允许蓝 -> 紫 -> 粉的渐变能量感
- 终端区、代码区、聊天区的视觉语言应该明显区分
- 少边框，多层次，多留白
- 不是花哨，而是更专业、更像成熟产品

## 3. 严格边界

你只能优先修改这些内容：
- Compose UI 布局
- 颜色与主题 token
- Typography / spacing / radius / elevation
- 图标呈现
- 卡片、输入框、按钮、标签、面板样式
- 动效与过渡
- 局部可视层结构重排
- 不改变行为语义的可视状态表达

你尽量集中在这些文件或同层 UI 文件：
- `app/src/main/java/com/linbo/androidassistant/ui/AssistantApp.kt`
- `app/src/main/java/com/linbo/androidassistant/ui/ModernSettingsScreen.kt`
- `app/src/main/java/com/linbo/androidassistant/ui/FileManagerScreen.kt`
- `app/src/main/java/com/linbo/androidassistant/ui/ResourceWorkbenchScreen.kt`
- `app/src/main/java/com/linbo/androidassistant/ui/EmbeddedTerminalPanel.kt`
- `app/src/main/java/com/linbo/androidassistant/ui/StreamingText.kt`
- `app/src/main/java/com/linbo/androidassistant/ui/FrontendPreview.kt`
- `app/src/main/java/com/linbo/androidassistant/ui/theme/Theme.kt`

你不要主动改这些层：
- `MainViewModel.kt`
- `AssistantToolRegistry.kt`
- `AssistantToolCatalog.kt`
- `WorkspaceService.kt`
- `DeveloperEnvironmentService.kt`
- `ConversationModels.kt`
- `TerminalModels.kt`
- 模型路由、API key、provider 选择逻辑
- system prompt / agent prompt / instruction 相关文本
- Termux 调用链
- 文件 URI / SAF / DocumentFile 逻辑

## 4. 不可破坏的系统能力

以下能力都已经接上，视觉改版绝不能把它们弄断：
- 聊天与会话切换
- Agent Console 发任务
- 安卓终端双后端切换
- 文件浏览、资源工作台、前端预览
- 代码空间和工作区联动
- 模型切换与设置保存
- 流式消息输出
- todo / task / patch / multiedit 等 agent 工作流

如果你为了更好的视觉效果需要重排布局，可以：
- 改卡片样式
- 改排列顺序
- 改控件尺寸
- 折叠次级信息
- 引入 tabs / segmented controls / 悬浮工具条

但你不能：
- 删除现有交互入口
- 改 callback 语义
- 修改 ViewModel 的状态字段意义
- 把已有按钮改成不触发原功能的装饰按钮

## 5. 视觉升级优先级

### P0：先统一设计语言
- 统一深色背景层次
- 统一卡片圆角、描边、阴影、分组逻辑
- 统一按钮风格
- 统一输入区风格
- 统一标题和副标题字级
- 统一选中态与焦点态

### P1：重点页面

1. 聊天页
- 让消息区更像成熟的 AI 编程助手
- 输入区像桌面 Agent 的移动版
- 让 Agent Console / 模型 / 权限 / 附加动作显得干净

2. 安卓终端页
- 更像真正的编程终端
- 黑底、等宽字体、状态更清楚
- 会话 tabs 更像 CLI workspace session
- 终端主面板一定是主角，不要被说明卡片盖住

3. 代码空间 / 资源工作台
- 更像 VS Code + MT 管理器混合体
- 文件条目更清晰
- 预览 / 文件 / 任务三块区域层次更强
- 面包屑与路径条更专业

4. 设置页
- 更像成熟产品设置中心
- 左右分区、标题层次、卡片密度都更协调

### P2：品牌表达
- 可以优化 logo 的使用方式
- 可以引入渐变高光
- 可以做很轻的玻璃感
- 可以增加极少量像素风 / terminal-tech 的细节

## 6. 允许的实现方式

优先：
- 提炼主题 token
- 小步重构 composable 结构
- 新增纯 UI 辅助 composable
- 用常量统一 spacing / radius / gradient / alpha

谨慎使用：
- 大规模重命名
- 跨层抽象
- 改动太多事件分发

避免：
- 同时重构 UI + 业务
- 改动现有工具执行逻辑
- 改动模型逻辑
- 大规模删除旧组件而不保留行为

## 7. 输出要求

你修改完成后，必须额外产出一份交接说明，标题固定为：

`GEMINI_VISUAL_CHANGESET.md`

这份交接说明必须包含：
- 改了哪些文件
- 每个文件只改了什么视觉内容
- 哪些逻辑入口你刻意没碰
- 哪些地方如果还要继续，需要由 Codex 接手做结构接线
- 哪些样式 token 是本次新增的
- 哪些控件只是换皮，没有改行为

## 8. 你给 Codex 的配合方式

请在最终说明里明确标记以下三类内容：

### A. 已完成且可直接保留
- 纯视觉提升
- 已验证不影响逻辑

### B. 需要 Codex 接线但你不要自己强改
- 需要接 ViewModel 数据
- 需要补状态同步
- 需要加动画触发时机
- 需要补无障碍 / 适配 / 性能优化

### C. 你建议但未落地
- 更大范围的视觉方向
- 图标 / 插画 / 动效增强
- 后续版本提案

## 9. 设计风格建议

建议使用以下语气和材料感：
- 背景：深石墨黑、蓝黑、暗墨紫
- 点缀：蓝紫粉渐变，但面积小
- 终端：高对比黑白，少量荧光蓝/薄荷绿提示
- 卡片：轻玻璃、低透明、细描边
- 字体感觉：正文清晰，标题更有力量，终端等宽字体单独保留
- 动效：克制、顺滑、短时长

## 10. 成功标准

如果你做完后满足下面几点，就算成功：
- 用户一眼看上去明显比现在高级
- 依旧像一个能干活的编程助手，而不是纯展示 UI
- 聊天、终端、资源工作台三大核心界面风格统一
- 不破坏逻辑，不破坏提示词，不破坏工具入口
- Codex 能在你改完后继续无痛接手
