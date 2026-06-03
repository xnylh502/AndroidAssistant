# AndroidAssistant (Linodx) — AI 接力移交文档

> 本文件记录当前 AI 完成的所有工作(框架/骨架)与待下一位 AI 补全的具体实现。
> 构建已验证通过：`assembleDebug` → `BUILD SUCCESSFUL`，输出 `app-debug.apk (23MB)`。

---

## 一、项目概览

| 属性 | 值 |
|------|----|
| 语言/框架 | Kotlin, Jetpack Compose Material3, MVVM |
| 构建 | AGP 8.5.2, Kotlin 1.9.24, compileSdk 35, minSdk 23, JVM 17 |
| 模块 | `app` (主应用) + `editor` (CodeMirror 6 WebView 代码编辑器) |
| 关键依赖 | OkHttp 4.12, kotlinx-serialization-json 1.6.3, DataStore, DocumentFile (SAF) |
| Agent 系统 | 33+ 工具, 最大 20 轮 tool call, 3 种访问模式 (PLANNING/READ_ONLY/FULL_ACCESS) |
| Termux 集成 | RUN_COMMAND Intent + PendingIntent 回调 + 前台 Service 轮询流式输出 |

---

## 二、已完成的工作

### ✅ 前端 UI 改进

| 改动 | 文件 | 位置 | 状态 |
|------|------|------|------|
| 3 球玻璃思考动画 | `AssistantApp.kt` | `TypingIndicator` composable (~行2180) | 完成 |
| 会话长按菜单 (归档/删除) | `AssistantApp.kt` | `SessionRow` composable (~行686) | 完成 |
| Agent Console 入口 | `AssistantApp.kt` | ACTIONS 面板 PickerRow (~行2365) | 完成 |
| onOpenTerminal 回调链 | `AssistantApp.kt` | MainContent → ChatScreen → ComposerPanelHost | 完成 |
| SidebarContent 归档/删除回调 | `AssistantApp.kt` | 新增 onArchiveSession/onDeleteSession 参数 | 完成 |

### ✅ 新建 UI 组件 (骨架已建，尚未接入路由)

| 组件 | 文件 | 行数 | 说明 |
|------|------|------|------|
| FileManagerScreen | `ui/FileManagerScreen.kt` | 536 | MT 管理器风格文件浏览器：路径面包屑、快速访问栏、APK 提取、文件图标/颜色 |
| EmbeddedTerminalPanel | `ui/EmbeddedTerminalPanel.kt` | 292 | VS Code 风格嵌入式终端面板：深色主题、等宽字体、运行指示器 |
| StreamingText | `ui/StreamingText.kt` | 146 | 流式文本动画组件：自适应速度、终端彩色化 |

### ✅ 后端/工具链增强

| 改动 | 文件 | 说明 |
|------|------|------|
| 6 个新工具描述符 | `tools/AssistantToolCatalog.kt` | extract_archive, browse_apk_contents, probe_coding_tools, install_coding_tools, file_manager_navigate, run_background_task |
| 6 个新工具定义 + 桩实现 | `tools/AssistantToolRegistry.kt` | JSON Schema 定义已完成，execute 映射已注册，实现为 stub |
| archiveSessionById | `MainViewModel.kt` 行439 | 归档会话，更新 UI 状态 |
| deleteSessionById | `MainViewModel.kt` 行458 | 删除会话，更新 UI 状态 |

---

## 三、待下一位 AI 完成的工作

### 🔴 优先级 1：接入新 UI 组件到应用路由

#### 3.1 FileManagerScreen 接入
- **当前**: `AppScreen.FILES` 路由映射到 `ResourceWorkbenchScreen`
- **目标**: 替换或增加选项卡，让用户可以切换到 `FileManagerScreen`
- **位置**: `AssistantApp.kt` 的 `MainContent` composable 中的 `when (uiState.currentScreen)` 分支
- **注意**: FileManagerScreen 回调 (onOpenFile, onExtractApk 等) 需要连接到 ViewModel 方法

#### 3.2 EmbeddedTerminalPanel 接入到 ChatScreen
- **当前**: 组件已创建，未显示
- **目标**: 在 ChatScreen 底部（消息列表下方、Composer 上方）嵌入，AI 执行 tool call 时自动展开
- **触发**: 通过 `onOpenTerminal` 回调 (已沿 MainContent → ChatScreen → ComposerPanelHost 传递)
- **数据源**: 需要在 `MainViewModel` 中添加 `terminalLines: List<TerminalOutputLine>` 状态

#### 3.3 StreamingText 替换当前消息渲染
- **当前**: MessageBubble 使用普通 Text 渲染
- **目标**: 对流式输出的消息使用 `StreamingText` 组件
- **位置**: `AssistantApp.kt` 中的 `MessageBubble` composable

### 🔴 优先级 2：工具链桩函数实现

每个桩函数都有 `// TODO: 后续AI需补全` 标记，位于 `AssistantToolRegistry.kt` 最后 120 行：

| 工具 | 实现要点 |
|------|----------|
| `extractArchive` | 调用 Termux: `unzip` / `tar xzf`，解压到目标目录，返回文件列表 |
| `browseApkContents` | 调用 `unzip -l` 或 `aapt dump` 列出 APK/ZIP 内容，过滤 filter 参数 |
| `probeCodingTools` | 对每个工具运行 `which <tool>` 或 `command -v <tool>`，返回 installed/missing 分类 |
| `installCodingTools` | 通过 `pkg install` 安装指定工具列表，或执行完整 coding_assistant profile |
| `fileManagerNavigate` | 运行 `ls -la <path>` 获取文件列表 + 元数据，格式化返回 |
| `runBackgroundTask` | 启动 Termux 后台进程，将输出写入 TerminalOutputLine 流 |

**实现模式参考**: 查看现有 `executeShellCommand` 方法 (AssistantToolRegistry.kt ~行881)，它已经封装了 Termux Intent 调用。新工具应复用此基础设施。

### 🟡 优先级 3：额外增强

| 工作项 | 说明 |
|--------|------|
| MCP (Model Context Protocol) 支持 | 现有 `McpTransport.kt` + `McpService.kt` 已有骨架，需补全 tool list/call 协议 |
| Termux 流式输出优化 | 当前前台 Service 轮询方式延迟较高，考虑 LocalSocket 或 fifo 管道 |
| 深色主题完善 | `Theme.kt` 目前仅有亮色方案，可添加深色变体 |
| Agent Console 完整交互 | 当前仅有入口(路由到 AGENT_CONSOLE screen)，需实现 console UI |

---

## 四、关键文件索引

```
app/src/main/java/com/linbo/androidassistant/
├── ui/
│   ├── AssistantApp.kt          (~172KB) — 主 UI, 所有 Composable
│   ├── FileManagerScreen.kt     (536行) — NEW: MT管理器风格文件浏览器
│   ├── EmbeddedTerminalPanel.kt (292行) — NEW: 嵌入式终端面板
│   ├── StreamingText.kt         (146行) — NEW: 流式文本动画
│   └── Theme.kt                         — Material3 主题 (亮色, 青色 #4AA8A8)
├── tools/
│   ├── AssistantToolCatalog.kt  (313行) — 工具描述符注册表 (含6个新工具)
│   └── AssistantToolRegistry.kt (2261行) — 工具JSON Schema + 执行 (含6个桩函数)
├── model/
│   ├── ConversationModels.kt            — AppScreen, MessageRole, ConversationSession, AssistantUiState
│   └── TerminalModels.kt               — TerminalOutputLine, TerminalLineKind, TerminalSession
├── MainViewModel.kt             (~2700行) — 核心 ViewModel (含新增 archive/delete 方法)
├── data/
│   ├── WorkspaceService.kt              — 文件系统操作 (SAF)
│   └── DeveloperEnvironmentService.kt   — Termux 环境检测/安装
└── MainActivity.kt                      — 单 Activity 入口
```

---

## 五、构建与测试

```bash
# 构建 Debug APK
cd AndroidAssistant
./gradlew assembleDebug

# APK 路径
app/build/outputs/apk/debug/app-debug.apk

# 清理
./gradlew clean
```

**注意**: 需要在 `local.properties` 中配置 API Key：
```properties
GEMINI_API_KEY=xxx
YUNWU_API_KEY=xxx
DEEPSEEK_API_KEY=xxx
MINIMAX_API_KEY=xxx
```

---

## 六、设计原则

- **不可变性**: 状态更新通过 `copy()` 创建新对象
- **SAF (Storage Access Framework)**: 所有文件操作通过 DocumentFile，不硬编码路径
- **Termux 集成**: 通过 RUN_COMMAND Intent，不直接访问 Termux 文件系统
- **工具执行**: 所有工具都通过 `permissionDenied()` 检查 `accessMode.canWrite`
- **错误处理**: 工具返回统一的 `ToolExecutionResult`，包含 `{ ok, error?, message? }` JSON 负载
