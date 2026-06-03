package com.linbo.editor.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linbo.editor.model.*
import com.linbo.editor.ui.theme.EditorColors
import com.linbo.editor.viewmodel.EditorUiState
import com.linbo.editor.viewmodel.EditorViewModel

/**
 * 底部面板 — 对标 VS Code 的 Panel Area
 *
 * ┌──────────────────────────────────────────────┐
 * │ TERMINAL │ OUTPUT │ PROBLEMS │ DEBUG CONSOLE  │
 * ├──────────────────────────────────────────────┤
 * │                                              │
 * │  $ npm run build                             │
 * │  > webpack 5.90.0 compiled successfully      │
 * │                                              │
 * │  $ _                                         │
 * └──────────────────────────────────────────────┘
 */
@Composable
fun BottomPanel(
    state: EditorUiState,
    viewModel: EditorViewModel,
    colors: EditorColors,
    height: Dp,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
    ) {
        // 顶部边框
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.panelBorder)
        )

        // 面板标签栏
        PanelTabBar(
            activeTab = state.bottomPanelTab,
            errorCount = state.errorCount,
            warningCount = state.warningCount,
            colors = colors,
            onTabSelect = { viewModel.dispatch(EditorAction.SwitchBottomTab(it)) },
            onClose = { viewModel.dispatch(EditorAction.ToggleBottomPanel) },
        )

        // 面板内容
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.panelBackground)
        ) {
            when (state.bottomPanelTab) {
                BottomPanelTab.TERMINAL -> TerminalPanel(state, viewModel, colors)
                BottomPanelTab.OUTPUT -> OutputPanel(state, colors)
                BottomPanelTab.PROBLEMS -> ProblemsPanel(state, viewModel, colors)
                BottomPanelTab.DEBUG_CONSOLE -> DebugConsolePanel(colors)
            }
        }
    }
}

@Composable
private fun PanelTabBar(
    activeTab: BottomPanelTab,
    errorCount: Int,
    warningCount: Int,
    colors: EditorColors,
    onTabSelect: (BottomPanelTab) -> Unit,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(35.dp)
            .background(colors.panelBackground)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PanelTab("TERMINAL", BottomPanelTab.TERMINAL, activeTab, colors, onTabSelect)
        PanelTab("OUTPUT", BottomPanelTab.OUTPUT, activeTab, colors, onTabSelect)
        PanelTab("PROBLEMS", BottomPanelTab.PROBLEMS, activeTab, colors, onTabSelect, badge = errorCount + warningCount)
        PanelTab("DEBUG CONSOLE", BottomPanelTab.DEBUG_CONSOLE, activeTab, colors, onTabSelect)

        Spacer(Modifier.weight(1f))

        // 关闭面板按钮
        Icon(
            Icons.Outlined.Close,
            contentDescription = "Close Panel",
            tint = colors.editorForeground.copy(alpha = 0.5f),
            modifier = Modifier
                .size(18.dp)
                .clickable(onClick = onClose),
        )
    }
}

@Composable
private fun PanelTab(
    text: String,
    tab: BottomPanelTab,
    activeTab: BottomPanelTab,
    colors: EditorColors,
    onSelect: (BottomPanelTab) -> Unit,
    badge: Int = 0,
) {
    val isActive = tab == activeTab
    Column(
        modifier = Modifier
            .clickable { onSelect(tab) }
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = text,
                style = TextStyle(
                    fontSize = 11.sp,
                    fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
                    color = if (isActive) colors.editorForeground else colors.editorForeground.copy(alpha = 0.5f),
                    letterSpacing = 0.5.sp,
                ),
            )
            if (badge > 0) {
                Spacer(Modifier.width(4.dp))
                Badge(
                    containerColor = colors.badgeBackground,
                    contentColor = colors.badgeForeground,
                ) {
                    Text(badge.toString(), fontSize = 9.sp)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        // 底部高亮条
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(if (isActive) colors.accentColor else Color.Transparent)
        )
    }
}

// ─── 终端面板 ────────────────────────────────────────

@Composable
private fun TerminalPanel(
    state: EditorUiState,
    viewModel: EditorViewModel,
    colors: EditorColors,
) {
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.terminalBackground)
    ) {
        // 终端工具栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    state.terminalTitle,
                    style = TextStyle(
                        fontSize = 11.sp,
                        color = colors.terminalForeground.copy(alpha = 0.78f),
                    ),
                )
                if (state.terminalCwd.isNotBlank()) {
                    Text(
                        state.terminalCwd,
                        style = TextStyle(
                            fontSize = 9.sp,
                            color = colors.terminalForeground.copy(alpha = 0.46f),
                        ),
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (state.terminalRunning) {
                Text(
                    "running",
                    style = TextStyle(
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = Color(0xFF73C991),
                    ),
                )
                Spacer(Modifier.width(8.dp))
            }
            Icon(
                Icons.Outlined.Add,
                contentDescription = "New Terminal",
                tint = colors.terminalForeground.copy(alpha = 0.5f),
                modifier = Modifier.size(16.dp).clickable { viewModel.newTerminalSession() },
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Outlined.DeleteOutline,
                contentDescription = "Clear",
                tint = colors.terminalForeground.copy(alpha = 0.5f),
                modifier = Modifier.size(16.dp).clickable { viewModel.clearTerminal() },
            )
        }

        // 终端输出
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        ) {
            items(state.terminalLines) { line ->
                Text(
                    text = line.text,
                    style = TextStyle(
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        color = when {
                            line.isCommand -> colors.terminalForeground
                            line.isError -> Color(0xFFF85149)
                            else -> colors.terminalForeground.copy(alpha = 0.85f)
                        },
                    ),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
                )
            }
        }

        // 终端输入行
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .background(colors.terminalBackground)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "$ ",
                style = TextStyle(
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFF73C991),
                    fontWeight = FontWeight.Bold,
                ),
            )
            BasicTextField(
                value = state.terminalInput,
                onValueChange = { viewModel.updateTerminalInput(it) },
                textStyle = TextStyle(
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.terminalForeground,
                ),
                cursorBrush = SolidColor(colors.terminalCursor),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                singleLine = true,
                onTextLayout = { },
            )
            Icon(
                Icons.Filled.Send,
                contentDescription = "Execute",
                tint = colors.accentColor,
                modifier = Modifier
                    .size(18.dp)
                    .clickable { viewModel.submitTerminalInput() },
            )
        }
    }

    // 自动滚动到底部
    LaunchedEffect(state.terminalLines.size) {
        if (state.terminalLines.isNotEmpty()) {
            listState.animateScrollToItem(state.terminalLines.lastIndex)
        }
    }
}

// ─── 输出面板 ────────────────────────────────────────

@Composable
private fun OutputPanel(state: EditorUiState, colors: EditorColors) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Linodx Editor",
                style = TextStyle(fontSize = 11.sp, color = colors.editorForeground.copy(alpha = 0.7f)),
            )
        }
        LazyColumn(modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
            items(state.outputLines) { line ->
                Text(
                    text = line,
                    style = TextStyle(
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colors.editorForeground.copy(alpha = 0.85f),
                    ),
                    modifier = Modifier.padding(vertical = 1.dp),
                )
            }
        }
    }
}

// ─── 问题面板 ────────────────────────────────────────

@Composable
private fun ProblemsPanel(
    state: EditorUiState,
    viewModel: EditorViewModel,
    colors: EditorColors,
) {
    if (state.diagnostics.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "No problems detected",
                style = TextStyle(fontSize = 13.sp, color = colors.editorForeground.copy(alpha = 0.5f)),
            )
        }
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            items(state.diagnostics) { diagnostic ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.dispatch(EditorAction.OpenFile(diagnostic.filePath)) }
                        .padding(vertical = 3.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        when (diagnostic.severity) {
                            DiagnosticSeverity.ERROR -> Icons.Filled.Error
                            DiagnosticSeverity.WARNING -> Icons.Filled.Warning
                            DiagnosticSeverity.INFO -> Icons.Filled.Info
                            DiagnosticSeverity.HINT -> Icons.Outlined.Lightbulb
                        },
                        contentDescription = null,
                        tint = when (diagnostic.severity) {
                            DiagnosticSeverity.ERROR -> Color(0xFFF85149)
                            DiagnosticSeverity.WARNING -> Color(0xFFE2C08D)
                            DiagnosticSeverity.INFO -> Color(0xFF3794FF)
                            DiagnosticSeverity.HINT -> Color(0xFF73C991)
                        },
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        diagnostic.message,
                        style = TextStyle(fontSize = 12.sp, color = colors.editorForeground),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                    )
                    Text(
                        "${diagnostic.filePath.substringAfterLast("/")}:${diagnostic.line}",
                        style = TextStyle(fontSize = 11.sp, color = colors.editorForeground.copy(alpha = 0.5f)),
                    )
                }
            }
        }
    }
}

// ─── 调试控制台 ──────────────────────────────────────

@Composable
private fun DebugConsolePanel(colors: EditorColors) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "Debug Console",
            style = TextStyle(fontSize = 13.sp, color = colors.editorForeground.copy(alpha = 0.5f)),
        )
    }
}
