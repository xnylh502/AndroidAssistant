package com.linbo.editor.ui

import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.linbo.editor.core.CodeEditorManager
import com.linbo.editor.model.EditorAction
import com.linbo.editor.ui.theme.EditorColors
import com.linbo.editor.viewmodel.EditorUiState
import com.linbo.editor.viewmodel.EditorViewModel

/**
 * 编辑器面板 — 包裹 WebView 代码编辑器
 *
 * 使用 AndroidView 将 WebView 嵌入 Compose，
 * 通过 CodeEditorManager 实现双向通信
 */
@Composable
fun EditorPane(
    state: EditorUiState,
    viewModel: EditorViewModel,
    colors: EditorColors,
) {
    val context = LocalContext.current
    val activeTab = state.activeTab ?: return
    val activeTabId by rememberUpdatedState(activeTab.id)

    val editorManager = remember { CodeEditorManager(context) }
    var isReady by remember { mutableStateOf(false) }

    // 编辑器回调
    LaunchedEffect(editorManager) {
        editorManager.onReady = { isReady = true }
        editorManager.onContentChanged = { content ->
            viewModel.updateFileContent(activeTabId, content)
        }
        editorManager.onCursorChanged = { line, col ->
            viewModel.updateCursorPosition(activeTabId, line, col)
        }
        // Wire ViewModel actions to WebView
        viewModel.onUndoRequested = { editorManager.undo() }
        viewModel.onRedoRequested = { editorManager.redo() }
        viewModel.onFindRequested = { query -> editorManager.find(query) }
        viewModel.onReplaceRequested = { q, r -> editorManager.replace(q, r) }
        viewModel.onGoToLineRequested = { line -> editorManager.goToLine(line) }
    }

    // 当切换标签时加载新内容
    LaunchedEffect(activeTab.id, isReady) {
        if (isReady) {
            editorManager.setContent(activeTab.file.content, activeTab.file.language.modeId)
        }
    }

    LaunchedEffect(
        activeTab.file.path,
        state.highlightedFile?.filePath,
        state.highlightedFile?.addedLines,
        state.highlightedFile?.deletedLines,
        isReady,
    ) {
        if (!isReady) {
            return@LaunchedEffect
        }
        val highlightState = state.highlightedFile
        if (highlightState != null && highlightState.filePath == activeTab.file.path) {
            editorManager.setLineHighlights(
                addedLines = highlightState.addedLines,
                deletedLines = highlightState.deletedLines,
            )
        } else {
            editorManager.clearLineHighlights()
        }
    }

    // 当配置变更时同步到编辑器
    LaunchedEffect(state.config, isReady) {
        if (isReady) {
            editorManager.applyConfig(state.config)
        }
    }

    // 当主题变更时同步
    LaunchedEffect(state.isDarkTheme, isReady) {
        if (isReady) {
            editorManager.setTheme(state.isDarkTheme)
        }
    }

    // 当语言变更时同步
    LaunchedEffect(activeTab.file.language, isReady) {
        if (isReady) {
            editorManager.setLanguage(activeTab.file.language)
        }
    }

    // 清理
    DisposableEffect(Unit) {
        onDispose { editorManager.destroy() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.editorBackground)
    ) {
        AndroidView(
            factory = {
                editorManager.createWebView().apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // 加载提示
        if (!isReady) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "正在加载代码编辑器...",
                    style = TextStyle(
                        fontSize = 14.sp,
                        color = colors.editorForeground.copy(alpha = 0.5f),
                        fontFamily = FontFamily.Monospace,
                    ),
                )
            }
        }
    }
}

/**
 * 欢迎界面 — 无文件打开时显示
 * 对标 VS Code 的 Welcome Tab
 */
@Composable
fun WelcomeScreen(colors: EditorColors) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.editorBackground),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 24.dp),
        ) {
            // Logo/Brand
            Text(
                text = "{ }",
                style = TextStyle(
                    fontSize = 56.sp,
                    color = colors.accentColor.copy(alpha = 0.3f),
                    fontFamily = FontFamily.Monospace,
                ),
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = "Linodx Editor",
                style = TextStyle(
                    fontSize = 24.sp,
                    color = colors.editorForeground.copy(alpha = 0.2f),
                    fontFamily = FontFamily.Monospace,
                ),
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = "v1.0 — 移动端代码编辑器",
                style = TextStyle(
                    fontSize = 12.sp,
                    color = colors.editorForeground.copy(alpha = 0.15f),
                ),
            )

            Spacer(Modifier.height(32.dp))

            // 功能亮点
            WelcomeFeature("📁", "文件浏览器", "展开左侧面板浏览项目文件", colors)
            WelcomeFeature("🎨", "语法高亮", "支持 30+ 编程语言着色", colors)
            WelcomeFeature("⌨️", "快捷键工具栏", "移动端专用额外按键行", colors)
            WelcomeFeature("🔍", "查找替换", "支持正则、区分大小写搜索", colors)
            WelcomeFeature("💾", "自动括号", "自动匹配括号、引号、缩进", colors)
            WelcomeFeature("🖥️", "内置终端", "底部面板执行 Shell 命令", colors)

            Spacer(Modifier.height(32.dp))

            // 快捷入口
            Text(
                text = "── 快捷操作 ──",
                style = TextStyle(
                    fontSize = 11.sp,
                    color = colors.editorForeground.copy(alpha = 0.25f),
                    letterSpacing = 2.sp,
                ),
            )

            Spacer(Modifier.height(12.dp))

            WelcomeShortcut("打开文件", "点击侧栏文件树中的文件", colors)
            WelcomeShortcut("命令面板", "点击活动栏底部 ⚙️ 图标", colors)
            WelcomeShortcut("切换终端", "点击活动栏底部 🖥️ 图标", colors)
            WelcomeShortcut("全局搜索", "点击活动栏 🔍 图标", colors)
            WelcomeShortcut("切换主题", "命令面板 → Color Theme", colors)
        }
    }
}

@Composable
private fun WelcomeFeature(
    icon: String,
    title: String,
    description: String,
    colors: EditorColors,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = icon, fontSize = 18.sp, modifier = Modifier.width(32.dp))
        Column {
            Text(
                text = title,
                style = TextStyle(
                    fontSize = 13.sp,
                    color = colors.editorForeground.copy(alpha = 0.7f),
                ),
            )
            Text(
                text = description,
                style = TextStyle(
                    fontSize = 11.sp,
                    color = colors.editorForeground.copy(alpha = 0.35f),
                ),
            )
        }
    }
}

@Composable
private fun WelcomeShortcut(action: String, shortcut: String, colors: EditorColors) {
    Row(
        modifier = Modifier.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = action,
            style = TextStyle(
                fontSize = 13.sp,
                color = colors.accentColor,
            ),
            modifier = Modifier.width(160.dp),
        )
        Text(
            text = shortcut,
            style = TextStyle(
                fontSize = 12.sp,
                color = colors.editorForeground.copy(alpha = 0.5f),
                fontFamily = FontFamily.Monospace,
            ),
        )
    }
}
