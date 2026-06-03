package com.linbo.editor.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linbo.editor.model.*
import com.linbo.editor.ui.theme.EditorColors
import com.linbo.editor.viewmodel.EditorUiState
import com.linbo.editor.viewmodel.EditorViewModel

/**
 * 侧边面板 — VS Code 的 Side Bar
 * 根据 ActivityBar 选择显示不同内容
 */
@Composable
fun SidePanel(
    state: EditorUiState,
    viewModel: EditorViewModel,
    colors: EditorColors,
    width: Dp,
) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(width)
            .background(colors.sidebarBackground)
    ) {
        // 面板标题
        SidePanelHeader(
            title = when (state.sidebarView) {
                SidebarView.EXPLORER -> "EXPLORER"
                SidebarView.SEARCH -> "SEARCH"
                SidebarView.SOURCE_CONTROL -> "SOURCE CONTROL"
                SidebarView.DEBUG -> "RUN AND DEBUG"
                SidebarView.EXTENSIONS -> "EXTENSIONS"
            },
            colors = colors,
        )

        // 面板内容
        when (state.sidebarView) {
            SidebarView.EXPLORER -> ExplorerPanel(state, viewModel, colors)
            SidebarView.SEARCH -> SearchPanelContent(state, viewModel, colors)
            SidebarView.SOURCE_CONTROL -> GitPanel(state, colors)
            SidebarView.DEBUG -> DebugPanel(colors)
            SidebarView.EXTENSIONS -> ExtensionsPanel(colors)
        }
    }

    // 右边框
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .width(1.dp)
            .background(colors.sidebarBorder)
    )
}

@Composable
private fun SidePanelHeader(title: String, colors: EditorColors) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(35.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = TextStyle(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.sidebarForeground.copy(alpha = 0.8f),
                letterSpacing = 1.sp,
            ),
        )
        Spacer(Modifier.weight(1f))
        // 操作按钮
    }
}

// ─── Explorer 面板 ─────────────────────────────────────

@Composable
fun ExplorerPanel(
    state: EditorUiState,
    viewModel: EditorViewModel,
    colors: EditorColors,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // 工作区名称折叠头
        CollapsibleSection(
            title = state.workspaceName.ifEmpty { "NO FOLDER OPENED" },
            colors = colors,
            actions = {
                Icon(
                    Icons.Outlined.NoteAdd,
                    contentDescription = "New File",
                    tint = colors.sidebarForeground.copy(alpha = 0.6f),
                    modifier = Modifier
                        .size(16.dp)
                        .clickable {
                            viewModel.dispatch(
                                EditorAction.CreateFile(state.workspacePath, "untitled")
                            )
                        },
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.Outlined.CreateNewFolder,
                    contentDescription = "New Folder",
                    tint = colors.sidebarForeground.copy(alpha = 0.6f),
                    modifier = Modifier
                        .size(16.dp)
                        .clickable {
                            viewModel.dispatch(
                                EditorAction.CreateFolder(state.workspacePath, "new-folder")
                            )
                        },
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.Outlined.Refresh,
                    contentDescription = "Refresh",
                    tint = colors.sidebarForeground.copy(alpha = 0.6f),
                    modifier = Modifier
                        .size(16.dp)
                        .clickable { viewModel.refreshFileTree() },
                )
            },
        ) {
            if (state.fileTreeLoading) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(100.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = colors.accentColor,
                    )
                }
            } else {
                FileTreeView(
                    nodes = state.fileTree,
                    activeFilePath = state.activeFile?.path,
                    colors = colors,
                    onNodeClick = { node ->
                        if (node.isDirectory) {
                            viewModel.toggleFileNode(node)
                        } else {
                            viewModel.dispatch(EditorAction.OpenFile(node.path))
                        }
                    },
                    onNodeLongClick = { /* 右键菜单 */ },
                )
            }
        }

        // OPEN EDITORS 折叠区
        if (state.tabs.isNotEmpty()) {
            CollapsibleSection(title = "OPEN EDITORS", colors = colors) {
                state.tabs.forEach { tab ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .background(
                                if (tab.id == state.activeTabId)
                                    colors.listActiveBackground
                                else Color.Transparent
                            )
                            .clickable { viewModel.dispatch(EditorAction.SelectTab(tab.id)) }
                            .padding(start = 16.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = "Close",
                            tint = colors.sidebarForeground.copy(alpha = 0.5f),
                            modifier = Modifier
                                .size(14.dp)
                                .clickable { viewModel.dispatch(EditorAction.CloseTab(tab.id)) },
                        )
                        Spacer(Modifier.width(6.dp))
                        if (tab.file.isModified) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(colors.modifiedIndicator, shape = androidx.compose.foundation.shape.CircleShape)
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            text = tab.file.name,
                            style = TextStyle(
                                fontSize = 13.sp,
                                color = if (tab.id == state.activeTabId)
                                    colors.sidebarForeground
                                else colors.sidebarForeground.copy(alpha = 0.7f),
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

// ─── Search 面板 ──────────────────────────────────────

@Composable
private fun SearchPanelContent(
    state: EditorUiState,
    viewModel: EditorViewModel,
    colors: EditorColors,
) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
        Spacer(Modifier.height(8.dp))

        // 搜索输入框
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = state.searchQuery,
                onValueChange = { viewModel.updateSearchQuery(it) },
                textStyle = TextStyle(
                    fontSize = 13.sp,
                    color = colors.inputForeground,
                ),
                cursorBrush = SolidColor(colors.editorCursorForeground),
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp)
                    .background(colors.inputBackground, shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                singleLine = true,
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (state.searchQuery.isEmpty()) {
                            Text(
                                "Search",
                                style = TextStyle(fontSize = 13.sp, color = colors.inputPlaceholder),
                            )
                        }
                        innerTextField()
                    }
                },
            )
        }

        // 搜索选项
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            SearchOptionButton("Aa", state.searchCaseSensitive, colors) { viewModel.toggleSearchCaseSensitive() }
            SearchOptionButton(".*", state.searchRegex, colors) { viewModel.toggleSearchRegex() }
            SearchOptionButton("W", state.searchWholeWord, colors) { viewModel.toggleSearchWholeWord() }
        }

        // 替换输入框
        AnimatedVisibility(visible = state.showReplace) {
            BasicTextField(
                value = state.replaceQuery,
                onValueChange = { viewModel.updateReplaceQuery(it) },
                textStyle = TextStyle(fontSize = 13.sp, color = colors.inputForeground),
                cursorBrush = SolidColor(colors.editorCursorForeground),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .padding(top = 4.dp)
                    .background(colors.inputBackground, shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                singleLine = true,
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (state.replaceQuery.isEmpty()) {
                            Text("Replace", style = TextStyle(fontSize = 13.sp, color = colors.inputPlaceholder))
                        }
                        innerTextField()
                    }
                },
            )
        }

        // 搜索按钮
        Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            TextButton(
                onClick = {
                    viewModel.dispatch(EditorAction.Find(state.searchQuery, state.searchRegex, state.searchCaseSensitive))
                },
                colors = ButtonDefaults.textButtonColors(contentColor = colors.accentColor),
            ) {
                Text("Search", fontSize = 12.sp)
            }
            TextButton(
                onClick = { viewModel.toggleShowReplace() },
                colors = ButtonDefaults.textButtonColors(contentColor = colors.sidebarForeground.copy(alpha = 0.7f)),
            ) {
                Text(if (state.showReplace) "Hide Replace" else "Replace", fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(8.dp))

        // 搜索结果
        if (state.isSearching) {
            Box(
                modifier = Modifier.fillMaxWidth().height(60.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.accentColor)
            }
        } else if (state.searchResults.isNotEmpty()) {
            Text(
                "${state.searchResults.size} results found",
                style = TextStyle(fontSize = 12.sp, color = colors.sidebarForeground.copy(alpha = 0.6f)),
                modifier = Modifier.padding(bottom = 4.dp),
            )
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(state.searchResults) { result ->
                    SearchResultItem(result, colors) {
                        viewModel.dispatch(EditorAction.OpenFile(result.filePath))
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchOptionButton(
    text: String,
    isActive: Boolean,
    colors: EditorColors,
    onClick: () -> Unit,
) {
    Text(
        text = text,
        style = TextStyle(
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = if (isActive) colors.accentColor else colors.sidebarForeground.copy(alpha = 0.5f),
        ),
        modifier = Modifier
            .padding(horizontal = 6.dp)
            .background(
                if (isActive) colors.accentColor.copy(alpha = 0.15f)
                else Color.Transparent,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(3.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
    )
}

@Composable
private fun SearchResultItem(result: SearchResult, colors: EditorColors, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 3.dp),
    ) {
        Text(
            text = result.fileName,
            style = TextStyle(fontSize = 12.sp, color = colors.sidebarForeground),
        )
        Text(
            text = "${result.lineNumber}: ${result.lineContent.trim()}",
            style = TextStyle(fontSize = 11.sp, color = colors.sidebarForeground.copy(alpha = 0.6f)),
            maxLines = 1,
        )
    }
}

// ─── Git 面板 ────────────────────────────────────────

@Composable
private fun GitPanel(state: EditorUiState, colors: EditorColors) {
    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        if (state.gitStatus.branch.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Outlined.AccountTree,
                        contentDescription = null,
                        tint = colors.sidebarForeground.copy(alpha = 0.4f),
                        modifier = Modifier.size(48.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "No Git repository found",
                        style = TextStyle(fontSize = 13.sp, color = colors.sidebarForeground.copy(alpha = 0.6f)),
                    )
                }
            }
        } else {
            Text(
                "Branch: ${state.gitStatus.branch}",
                style = TextStyle(fontSize = 13.sp, color = colors.sidebarForeground),
            )
        }
    }
}

// ─── Debug 面板 ──────────────────────────────────────

@Composable
private fun DebugPanel(colors: EditorColors) {
    Box(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Outlined.BugReport,
                contentDescription = null,
                tint = colors.sidebarForeground.copy(alpha = 0.4f),
                modifier = Modifier.size(48.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Run and Debug",
                style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.sidebarForeground),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "To customize Run and Debug create a launch.json file.",
                style = TextStyle(fontSize = 12.sp, color = colors.sidebarForeground.copy(alpha = 0.6f)),
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}

// ─── Extensions 面板 ─────────────────────────────────

@Composable
private fun ExtensionsPanel(colors: EditorColors) {
    Box(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Outlined.Extension,
                contentDescription = null,
                tint = colors.sidebarForeground.copy(alpha = 0.4f),
                modifier = Modifier.size(48.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Extensions",
                style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.sidebarForeground),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Search and install extensions to add new features.",
                style = TextStyle(fontSize = 12.sp, color = colors.sidebarForeground.copy(alpha = 0.6f)),
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}

// ─── 可折叠区域组件 ──────────────────────────────────

@Composable
private fun CollapsibleSection(
    title: String,
    colors: EditorColors,
    expanded: Boolean = true,
    actions: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    var isExpanded by remember { mutableStateOf(expanded) }

    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .background(colors.sidebarBackground)
                .clickable { isExpanded = !isExpanded }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (isExpanded) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.sidebarForeground,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = title,
                style = TextStyle(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.sidebarForeground,
                ),
            )
            Spacer(Modifier.weight(1f))
            if (actions != null && isExpanded) {
                Row { actions() }
            }
        }
        AnimatedVisibility(visible = isExpanded) {
            content()
        }
    }
}
