# 视觉改版安全边界清单

本文档用于约束任何“只负责美术和前端”的 AI，确保它不会破坏 AndroidAssistant 当前已经打通的结构与能力。

## 1. 允许改动

允许：
- Compose 布局结构微调
- 主题色、渐变、阴影、透明度、圆角
- 标题、标签、按钮、输入框、面板、卡片样式
- 动效、加载态、空态、视觉引导
- 图标位置与表现
- 信息分区方式
- 更专业的排版和留白

允许新增：
- 纯 UI helper composable
- 纯样式 token
- 纯展示型 sealed class / data class
- 和现有逻辑解耦的 UI 适配层

## 2. 禁止改动

禁止直接改动以下内容的业务语义：

### 逻辑与状态
- `MainViewModel.kt`
- `ConversationModels.kt`
- `TerminalModels.kt`
- DataStore 字段语义
- screen route 语义
- session / message / task / todo 的数据结构定义

### 工具链
- `AssistantToolRegistry.kt`
- `AssistantToolCatalog.kt`
- tool schema
- tool result JSON 结构
- Termux 命令桥接
- 权限模式逻辑

### 文件系统与工作区
- `WorkspaceService.kt`
- URI / SAF / DocumentFile 处理
- APK / archive / preview / import / extract 主流程语义

### 模型与提示词
- provider / baseUrl / apiKey / defaultModel 逻辑
- 模型标签与能力映射逻辑
- system prompt / instruction / tool prompt
- agent console 核心任务语义

## 3. 允许重排但不能消失的入口

以下入口允许换位置、换视觉，但不能被删掉，也不能变成失效控件：
- 发消息输入框
- Agent Console 入口
- 模型选择入口
- 权限模式入口
- 会话切换 / 归档 / 删除
- 安卓终端会话切换
- 文件 / 资源 / 预览 / 任务相关入口
- 设置页关键分组

## 4. 视觉 AI 的最佳工作方式

推荐：
- 先提取主题 token
- 再重做页面结构
- 保持 callback 和参数名尽量不变
- 尽量减少跨层修改
- 用新 composable 包住旧交互逻辑

不推荐：
- 为了“更干净”直接删功能
- 把行为写死在 UI 里
- 把原本依赖状态的界面改成纯假数据
- 改完以后不写交接说明

## 5. 如果必须动结构

如果视觉实现必须碰到结构，请遵守：
1. 优先保留原有函数签名
2. 优先保留原有 callback 名称
3. 优先保留原有 state source
4. 如果增加中间 UI 层，要让 Codex 能一眼看懂原始逻辑还在哪里
5. 所有“只是 UI 包装”的改动要在交接文档中写明

## 6. Gemini 改完后必须交给 Codex 的信息

必须交代：
- 哪些文件只做了美术
- 哪些视觉组件仍然依赖假数据或局部状态
- 哪些地方未来需要接 ViewModel
- 哪些风险点是响应式状态、滚动性能、窗口适配、横竖屏适配

## 7. Codex 的接手原则

当 Codex 接手 Gemini 的视觉成果时，遵循：
- 尽量保留 Gemini 已完成的视觉表达
- 只做必要接线
- 不反向把界面打回“工程风”
- 若必须改视觉细节，以不破坏整体设计语言为前提
- 接线优先，审美保留
