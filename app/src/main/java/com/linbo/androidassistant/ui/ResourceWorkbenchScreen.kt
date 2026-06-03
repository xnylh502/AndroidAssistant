package com.linbo.androidassistant.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.AppShortcut
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.linbo.androidassistant.ui.theme.AuroraBackground
import com.linbo.androidassistant.ui.theme.AppPrimary
import com.linbo.androidassistant.ui.theme.AppPrimaryVariant
import com.linbo.androidassistant.ui.theme.AppSecondary
import com.linbo.androidassistant.ui.theme.AppDarkOutline
import com.linbo.androidassistant.model.ApkTaskState
import com.linbo.androidassistant.model.AssistantUiState
import com.linbo.androidassistant.model.ResourceMode
import com.linbo.androidassistant.model.ResourceNode
import com.linbo.androidassistant.model.ResourcePreviewKind
import com.linbo.androidassistant.model.ResourcePreviewState
import com.linbo.androidassistant.model.ResourceType
import com.linbo.androidassistant.model.ResourceWorkspaceState
import com.linbo.androidassistant.model.TerminalLineKind
import com.linbo.androidassistant.model.TerminalSession
import kotlin.math.max

private enum class WorkbenchPane { BROWSER, PREVIEW, TASKS }

@Composable
fun ResourceWorkbenchScreen(
    uiState: AssistantUiState,
    onPickWorkspace: () -> Unit,
    onPickFileWorkspace: () -> Unit,
    onPickInstalledAppWorkspace: () -> Unit,
    onUseDeviceStorage: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onRefreshWorkspace: () -> Unit,
    onOpenDirectory: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onBack: () -> Unit,
    onEditorChanged: (String) -> Unit,
    onSaveFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val workspace = uiState.resourceWorkspace
    val preview = uiState.resourcePreview
    val currentTerminal = uiState.terminalSessions.firstOrNull { it.id == uiState.currentTerminalSessionId }
        ?: uiState.terminalSessions.firstOrNull()
    var activePane by remember(workspace?.rootId, workspace?.currentMode, preview?.path) {
        mutableStateOf(defaultWorkbenchPane(workspace, preview))
    }

    AuroraBackground(modifier = modifier.fillMaxSize()) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (workspace == null) {
            ResourceWorkbenchEmptyState(
                onPickWorkspace = onPickWorkspace,
                onPickFileWorkspace = onPickFileWorkspace,
                onPickInstalledAppWorkspace = onPickInstalledAppWorkspace,
                onUseDeviceStorage = onUseDeviceStorage,
                onRequestAllFilesAccess = onRequestAllFilesAccess,
            )
            return@Column
        }

        WorkspacePathBar(workspace, preview, onRefreshWorkspace, onBack)
        WorkbenchToolbar(
            onPickWorkspace,
            onPickFileWorkspace,
            onPickInstalledAppWorkspace,
            onUseDeviceStorage,
            onRequestAllFilesAccess,
            onRefreshWorkspace,
            canSave = preview?.editable == true && uiState.currentEditorContent != uiState.currentEditorOriginalContent,
            isSaving = uiState.isSavingFile,
            onSaveFile = onSaveFile,
        )

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(20.dp),
            color = Color.Transparent,
            border = BorderStroke(
                1.dp,
                Brush.verticalGradient(
                    colors = listOf(AppPrimary.copy(alpha = 0.25f), BorderLight.copy(alpha = 0.30f)),
                ),
            ),
        ) {
            Box(
                modifier = Modifier.background(
                    Brush.verticalGradient(
                        colors = listOf(AppSurface.copy(alpha = 0.88f), Color(0xFF0E0F14).copy(alpha = 0.92f)),
                    ),
                ),
            ) {
            Column(modifier = Modifier.fillMaxSize()) {
                WorkbenchPaneSwitcher(activePane, { activePane = it }, workspace, preview, uiState.apkTaskState, currentTerminal)
                HorizontalDivider(color = BorderLight)
                when (activePane) {
                    WorkbenchPane.BROWSER -> ResourceBrowserPane(
                        workspace = workspace,
                        nodes = uiState.resourceNodes,
                        loading = uiState.resourceNodesLoading,
                        selectedPath = preview?.path ?: workspace.currentPath,
                        onOpenDirectory = { activePane = WorkbenchPane.BROWSER; onOpenDirectory(it) },
                        onOpenFile = { activePane = WorkbenchPane.PREVIEW; onOpenFile(it) },
                        modifier = Modifier.fillMaxSize(),
                    )
                    WorkbenchPane.PREVIEW -> ResourcePreviewPane(
                        workspace = workspace,
                        preview = preview,
                        editorContent = uiState.currentEditorContent,
                        editorOriginalContent = uiState.currentEditorOriginalContent,
                        onEditorChanged = onEditorChanged,
                        modifier = Modifier.fillMaxSize(),
                    )
                    WorkbenchPane.TASKS -> ResourceBottomPanel(uiState.apkTaskState, currentTerminal, Modifier.fillMaxSize())
                }
            }
            }
        }
    }
    }
}

@Composable
private fun ResourceWorkbenchEmptyState(
    onPickWorkspace: () -> Unit,
    onPickFileWorkspace: () -> Unit,
    onPickInstalledAppWorkspace: () -> Unit,
    onUseDeviceStorage: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        border = BorderStroke(
            1.dp,
            Brush.verticalGradient(
                colors = listOf(AppPrimary.copy(alpha = 0.25f), BorderLight.copy(alpha = 0.35f)),
            ),
        ),
    ) {
        Box(
            modifier = Modifier.background(
                Brush.verticalGradient(
                    colors = listOf(AppSurface.copy(alpha = 0.88f), Color(0xFF0E0F14).copy(alpha = 0.92f)),
                ),
            ),
        ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("资源工作台", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
            Text("先接入文件夹、单文件、APK 或已安装应用。接入后，这里会变成统一的文件工作台。", color = TextSecondary)
            ResourceActionChipRow(
                listOf(
                    ActionChipItem("文件夹", Icons.Outlined.FolderOpen, onPickWorkspace),
                    ActionChipItem("文件 / APK", Icons.Outlined.Description, onPickFileWorkspace),
                    ActionChipItem("已安装应用", Icons.Outlined.Android, onPickInstalledAppWorkspace),
                    ActionChipItem("手机存储", Icons.Outlined.Folder, onUseDeviceStorage),
                    ActionChipItem("授权文件", Icons.Outlined.CheckCircle, onRequestAllFilesAccess),
                ),
            )
        }
        }
    }
}

@Composable
private fun WorkspacePathBar(
    workspace: ResourceWorkspaceState,
    preview: ResourcePreviewState?,
    onRefreshWorkspace: () -> Unit,
    onBack: () -> Unit,
) {
    val currentPath = when {
        preview != null -> preview.path
        workspace.currentMode == ResourceMode.APK_CONTAINER && workspace.currentPath.isBlank() -> workspace.apkFilePath ?: workspace.displayName
        else -> workspace.currentPath.ifBlank { workspace.localMirrorPath }
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        border = BorderStroke(
            0.8.dp,
            Brush.verticalGradient(
                colors = listOf(Color.White.copy(alpha = 0.10f), BorderLight.copy(alpha = 0.30f)),
            ),
        ),
    ) {
        Box(
            modifier = Modifier.background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF16181F).copy(alpha = 0.70f), Color(0xFF0E0F14).copy(alpha = 0.60f)),
                ),
            ),
        ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(workspace.displayName.ifBlank { "未命名工作区" }, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(currentPath.ifBlank { "/" }, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            StatusPill(modeLabel(workspace.currentMode))
            AssistChip(
                onClick = onRefreshWorkspace,
                label = { Text("刷新") },
                leadingIcon = { Icon(Icons.Outlined.Refresh, null) },
                colors = AssistChipDefaults.assistChipColors(containerColor = AppSurface, labelColor = TextPrimary, leadingIconContentColor = TextPrimary),
            )
            AssistChip(
                onClick = onBack,
                label = { Text("上一级") },
                colors = AssistChipDefaults.assistChipColors(containerColor = AppSurface, labelColor = TextPrimary),
            )
        }
        }
    }
}

@Composable
private fun WorkbenchToolbar(
    onPickWorkspace: () -> Unit,
    onPickFileWorkspace: () -> Unit,
    onPickInstalledAppWorkspace: () -> Unit,
    onUseDeviceStorage: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onRefreshWorkspace: () -> Unit,
    canSave: Boolean,
    isSaving: Boolean,
    onSaveFile: () -> Unit,
) {
    ResourceActionChipRow(
        buildList {
            add(ActionChipItem("文件夹", Icons.Outlined.FolderOpen, onPickWorkspace))
            add(ActionChipItem("文件 / APK", Icons.Outlined.Description, onPickFileWorkspace))
            add(ActionChipItem("已安装应用", Icons.Outlined.Android, onPickInstalledAppWorkspace))
            add(ActionChipItem("手机存储", Icons.Outlined.Folder, onUseDeviceStorage))
            add(ActionChipItem("授权文件", Icons.Outlined.CheckCircle, onRequestAllFilesAccess))
            add(ActionChipItem("刷新", Icons.Outlined.Refresh, onRefreshWorkspace))
            if (canSave || isSaving) add(ActionChipItem(if (isSaving) "保存中" else "保存", Icons.Outlined.Save, onSaveFile))
        },
    )
}

@Composable
private fun ResourceActionChipRow(chips: List<ActionChipItem>) {
    val scrollState = rememberScrollState()
    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(scrollState), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        chips.forEach { chip ->
            AssistChip(
                onClick = chip.onClick,
                label = { Text(chip.label) },
                leadingIcon = { Icon(chip.icon, null) },
                colors = AssistChipDefaults.assistChipColors(containerColor = AppSurface, labelColor = TextPrimary, leadingIconContentColor = TextPrimary),
            )
        }
    }
}

private data class ActionChipItem(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val onClick: () -> Unit,
)

@Composable
private fun WorkbenchPaneSwitcher(
    activePane: WorkbenchPane,
    onSelectPane: (WorkbenchPane) -> Unit,
    workspace: ResourceWorkspaceState,
    preview: ResourcePreviewState?,
    apkTaskState: ApkTaskState?,
    terminal: TerminalSession?,
) {
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PaneChip(
            text = "文件",
            selected = activePane == WorkbenchPane.BROWSER,
            detail = "${workspace.displayName} · ${workspace.currentMode.name}",
            modifier = Modifier.weight(1f),
        ) { onSelectPane(WorkbenchPane.BROWSER) }
        PaneChip(
            text = "预览",
            selected = activePane == WorkbenchPane.PREVIEW,
            detail = preview?.title ?: "未打开文件",
            modifier = Modifier.weight(1f),
        ) { onSelectPane(WorkbenchPane.PREVIEW) }
        PaneChip(
            text = "任务",
            selected = activePane == WorkbenchPane.TASKS,
            detail = apkTaskState?.status ?: if (terminal?.running == true) "终端运行中" else "空闲",
            modifier = Modifier.weight(1f),
        ) { onSelectPane(WorkbenchPane.TASKS) }
    }
}

@Composable
private fun PaneChip(
    text: String,
    selected: Boolean,
    detail: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) AppPrimary.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.03f),
        border = BorderStroke(
            0.8.dp,
            if (selected) Brush.horizontalGradient(listOf(AppPrimary.copy(alpha = 0.40f), AppPrimaryVariant.copy(alpha = 0.30f))) else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.03f))),
        ),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ResourceBrowserPane(
    workspace: ResourceWorkspaceState,
    nodes: List<ResourceNode>,
    loading: Boolean,
    selectedPath: String?,
    onOpenDirectory: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = Color.Transparent,
            border = BorderStroke(0.8.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.03f)))),
        ) {
            Box(modifier = Modifier.background(Brush.verticalGradient(listOf(Color(0xFF16181F).copy(alpha = 0.60f), Color(0xFF0E0F14).copy(alpha = 0.50f))))) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(browserTitle(workspace), style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(browserPath(workspace), style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            }
        }
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(16.dp),
            color = Color.Transparent,
            border = BorderStroke(0.8.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.02f)))),
        ) {
            Box(modifier = Modifier.background(Brush.verticalGradient(listOf(Color(0xFF13141C).copy(alpha = 0.50f), Color(0xFF0E0F14).copy(alpha = 0.40f))))) {
            when {
                loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = AccentOrange) }
                nodes.isEmpty() -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("当前目录没有可显示内容", color = TextSecondary) }
                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(nodes, key = { it.id }) { node ->
                        ResourceNodeRow(node, selectedPath == node.path) {
                            if (node.type == ResourceType.DIRECTORY) onOpenDirectory(node.path) else onOpenFile(node.path)
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun ResourceNodeRow(node: ResourceNode, isSelected: Boolean, onClick: () -> Unit) {
    val icon = when {
        node.type == ResourceType.DIRECTORY -> Icons.Outlined.Folder
        node.type == ResourceType.APK_FILE || node.type == ResourceType.INSTALLED_APP -> Icons.Outlined.Android
        node.previewKind == ResourcePreviewKind.IMAGE -> Icons.Outlined.Image
        node.previewKind == ResourcePreviewKind.WEB -> Icons.Outlined.Description
        node.previewKind == ResourcePreviewKind.TEXT -> Icons.Outlined.Article
        else -> Icons.Outlined.InsertDriveFile
    }
    Column(
        modifier = Modifier.fillMaxWidth().background(if (isSelected) ToolBubble else Color.Transparent).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, contentDescription = null, tint = if (isSelected) AccentOrange else TextPrimary)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(node.name, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(buildNodeSummary(node), style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (node.previewKind == ResourcePreviewKind.WEB) {
                AssistChip(
                    onClick = onClick,
                    label = { Text("预览") },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = AccentOrange.copy(alpha = 0.12f),
                        labelColor = AccentOrange,
                    ),
                )
            }
            if (node.type == ResourceType.DIRECTORY) Text(">", color = TextSecondary, style = MaterialTheme.typography.titleMedium)
        }
        HorizontalDivider(color = BorderLight)
    }
}

@Composable
private fun ResourcePreviewPane(
    workspace: ResourceWorkspaceState,
    preview: ResourcePreviewState?,
    editorContent: String,
    editorOriginalContent: String,
    onEditorChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = Color.Transparent,
            border = BorderStroke(0.8.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.03f)))),
        ) {
            Box(modifier = Modifier.background(Brush.verticalGradient(listOf(Color(0xFF16181F).copy(alpha = 0.60f), Color(0xFF0E0F14).copy(alpha = 0.50f))))) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(preview?.title ?: "当前工程概览", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(
                    preview?.relativePath?.ifBlank { preview.path } ?: workspace.localMirrorPath,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            }
        }
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(16.dp),
            color = Color.Transparent,
            border = BorderStroke(0.8.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.02f)))),
        ) {
            Box(modifier = Modifier.background(Brush.verticalGradient(listOf(Color(0xFF13141C).copy(alpha = 0.50f), Color(0xFF0E0F14).copy(alpha = 0.40f))))) {
            if (preview == null) {
                ResourceWorkspaceOverview(workspace)
            } else {
                when (preview.kind) {
                    ResourcePreviewKind.TEXT -> {
                        val currentText = if (editorContent.isNotBlank() || editorOriginalContent.isNotBlank()) editorContent else preview.textContent.orEmpty()
                        CodeEditorPreview(
                            path = preview.path,
                            text = currentText,
                            editable = preview.editable,
                            onChange = onEditorChanged,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    ResourcePreviewKind.WEB -> FrontendPreviewCard(preview, Modifier.fillMaxSize())
                    ResourcePreviewKind.IMAGE -> ImagePreviewCard(preview, Modifier.fillMaxSize())
                    else -> BinaryPreviewCard(preview, Modifier.fillMaxSize())
                }
            }
        }
    }
}
}

@Composable
private fun ResourceWorkspaceOverview(workspace: ResourceWorkspaceState) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("当前工程概览", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Text("根路径：${workspace.localMirrorPath.ifBlank { "/" }}", color = TextSecondary)
        Text("当前模式：${modeLabel(workspace.currentMode)}", color = TextSecondary)
        workspace.apkProjectDir?.takeIf { it.isNotBlank() }?.let {
            Text("APK 工程目录：$it", color = TextSecondary)
        }
        Text(
            text = when (workspace.currentMode) {
                ResourceMode.APK_CONTAINER -> "现在先处于 APK 容器模式。你可以先看容器结构，解包完成后工作台会自动切换到 APK 工程模式。"
                ResourceMode.APK_PROJECT -> "现在已经进入 APK 工程模式。AI 的搜索、读取、修改、重打包和签名都会默认围绕这个工程目录运行。"
                ResourceMode.BROWSE -> "现在是普通文件浏览模式。点击左侧文件即可查看源码、预览图片或查看二进制信息。"
            },
            color = TextPrimary,
        )
    }
}

@Composable
private fun CodeEditorPreview(
    path: String,
    text: String,
    editable: Boolean,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var codeText by remember(path) { mutableStateOf(text) }
    LaunchedEffect(path, text) {
        if (codeText != text) codeText = text
    }

    val horizontalScroll = rememberScrollState()
    val verticalScroll = rememberScrollState()
    val lineNumbers = remember(codeText) {
        val lineCount = max(1, codeText.lineSequence().count())
        (1..lineCount).joinToString("\n")
    }
    val longestLine = remember(codeText) { codeText.lineSequence().maxOfOrNull { it.length } ?: 48 }
    val contentWidth = (max(60, longestLine) * 8).coerceIn(640, 2800).dp

    Surface(
        modifier = modifier.padding(10.dp),
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        border = BorderStroke(0.8.dp, Brush.verticalGradient(listOf(AppSecondary.copy(alpha = 0.20f), AppDarkOutline.copy(alpha = 0.25f)))),
    ) {
        Box(modifier = Modifier.background(Color(0xFF0A0C10).copy(alpha = 0.85f))) {
        Row(modifier = Modifier.fillMaxSize().horizontalScroll(horizontalScroll).padding(12.dp)) {
            Text(
                text = lineNumbers,
                modifier = Modifier.verticalScroll(verticalScroll).padding(end = 12.dp),
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF7F8C95),
                style = MaterialTheme.typography.bodySmall,
            )
            BasicTextField(
                value = codeText,
                onValueChange = {
                    codeText = it
                    if (editable) onChange(it)
                },
                modifier = Modifier.fillMaxHeight().widthIn(min = contentWidth).verticalScroll(verticalScroll),
                enabled = editable,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, color = Color(0xFFF5F8FA)),
            )
        }
        }
    }
}

@Composable
private fun BinaryPreviewCard(preview: ResourcePreviewState, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(preview.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Text("类型：${preview.kind.name}", color = TextSecondary)
        preview.mimeType?.takeIf { it.isNotBlank() }?.let { Text("MIME：$it", color = TextSecondary) }
        preview.size.takeIf { it > 0 }?.let { Text("大小：${formatSize(it)}", color = TextSecondary) }
        preview.info.forEach { (key, value) -> Text("$key：$value", color = TextPrimary) }
        preview.message?.takeIf { it.isNotBlank() }?.let { Text(it, color = TextSecondary) }
        if (preview.kind == ResourcePreviewKind.APK_INFO) {
            Text("这是 APK 容器或 APK 产物信息页。解包成功后，工作台会自动切换为 APK 工程视图。", color = TextSecondary)
        }
    }
}

@Composable
private fun ImagePreviewCard(preview: ResourcePreviewState, modifier: Modifier = Modifier) {
    val bitmap = remember(preview.imagePath) {
        preview.imagePath?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }
    }
    if (bitmap == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("图片预览不可用", color = TextSecondary)
        }
        return
    }
    Column(modifier = modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(bitmap = bitmap.asImageBitmap(), contentDescription = preview.title, modifier = Modifier.fillMaxWidth().weight(1f))
        Text(preview.title, color = TextPrimary)
        preview.size.takeIf { it > 0 }?.let { Text("大小：${formatSize(it)}", color = TextSecondary) }
    }
}

@Composable
private fun ResourceBottomPanel(
    apkTaskState: ApkTaskState?,
    terminal: TerminalSession?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        apkTaskState?.let { task ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = Color.Transparent,
                border = BorderStroke(0.8.dp, Brush.verticalGradient(listOf(AppSecondary.copy(alpha = 0.20f), AppDarkOutline.copy(alpha = 0.30f)))),
            ) {
                Box(modifier = Modifier.background(Brush.verticalGradient(listOf(Color(0xFF16181F).copy(alpha = 0.70f), Color(0xFF0E0F14).copy(alpha = 0.60f))))) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.AppShortcut, null, tint = AccentOrange)
                        Text(task.title, color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                        StatusPill(taskStatusLabel(task))
                    }
                    if (task.command.isNotBlank()) Text(task.command, color = TextPrimary, fontFamily = FontFamily.Monospace)
                    if (task.message.isNotBlank()) Text(task.message, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    task.outputDir?.takeIf { it.isNotBlank() }?.let { Text("输出目录：$it", color = TextSecondary, style = MaterialTheme.typography.bodySmall) }
                }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(16.dp),
            color = Color.Transparent,
            border = BorderStroke(0.8.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.02f)))),
        ) {
            Box(modifier = Modifier.background(Brush.verticalGradient(listOf(Color(0xFF13141C).copy(alpha = 0.50f), Color(0xFF0E0F14).copy(alpha = 0.40f))))) {
            Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Terminal, null, tint = TextPrimary)
                    Text("Termux 输出", color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                    terminal?.let { StatusPill(if (it.running) "运行中" else "空闲") }
                }
                if (terminal == null || terminal.lines.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("这里会汇总 shell / Termux / APK 工具的 stdout 和 stderr。", color = TextSecondary)
                    }
                } else {
                    val scroll = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scroll)
                            .background(Color(0xFF101416), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        terminal.lines.takeLast(80).forEach { line ->
                            Text(
                                text = line.text,
                                color = terminalLineColor(line.kind),
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun StatusPill(text: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.White.copy(alpha = 0.05f),
        border = BorderStroke(0.8.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.04f)))),
    ) {
        Text(text = text, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp), color = TextPrimary, style = MaterialTheme.typography.labelMedium)
    }
}

private fun defaultWorkbenchPane(workspace: ResourceWorkspaceState?, preview: ResourcePreviewState?): WorkbenchPane {
    if (workspace == null) return WorkbenchPane.BROWSER
    return when {
        workspace.rootType == ResourceType.TEXT && preview != null -> WorkbenchPane.PREVIEW
        workspace.rootType == ResourceType.FILE &&
            preview?.kind in setOf(ResourcePreviewKind.TEXT, ResourcePreviewKind.WEB) -> WorkbenchPane.PREVIEW
        else -> WorkbenchPane.BROWSER
    }
}

private fun browserTitle(workspace: ResourceWorkspaceState): String = when (workspace.currentMode) {
    ResourceMode.APK_CONTAINER -> "APK 容器"
    ResourceMode.APK_PROJECT -> "APK 工程"
    ResourceMode.BROWSE -> "文件列表"
}

private fun browserPath(workspace: ResourceWorkspaceState): String = when (workspace.currentMode) {
    ResourceMode.APK_CONTAINER -> workspace.currentPath.ifBlank { workspace.apkFilePath ?: workspace.displayName }
    ResourceMode.APK_PROJECT -> workspace.apkProjectDir ?: workspace.localMirrorPath
    ResourceMode.BROWSE -> workspace.currentPath.ifBlank { workspace.localMirrorPath }
}

private fun buildNodeSummary(node: ResourceNode): String = buildString {
    append(resourceTypeLabel(node))
    if (node.size > 0) {
        append(" · ")
        append(formatSize(node.size))
    }
    if (node.editable) append(" · 可编辑")
}

private fun modeLabel(mode: ResourceMode): String = when (mode) {
    ResourceMode.BROWSE -> "浏览"
    ResourceMode.APK_CONTAINER -> "APK 容器"
    ResourceMode.APK_PROJECT -> "APK 工程"
}

private fun resourceTypeLabel(node: ResourceNode): String = when (node.type) {
    ResourceType.DIRECTORY -> "文件夹"
    ResourceType.FILE -> "文件"
    ResourceType.APK_FILE -> "APK"
    ResourceType.ZIP_ENTRY -> "压缩内容"
    ResourceType.INSTALLED_APP -> "已安装应用"
    ResourceType.APK_PROJECT -> "APK 工程"
    ResourceType.IMAGE -> "图片"
    ResourceType.TEXT -> "文本"
    ResourceType.BINARY -> "二进制"
}

private fun taskStatusLabel(task: ApkTaskState): String {
    if (task.running) return "运行中"
    return when (task.status.lowercase()) {
        "success", "ok", "completed" -> "完成"
        "failed", "error" -> "失败"
        else -> task.status.ifBlank { "等待中" }
    }
}

private fun terminalLineColor(kind: TerminalLineKind): Color = when (kind) {
    TerminalLineKind.COMMAND -> Color(0xFF8AD7C7)
    TerminalLineKind.STDOUT -> Color(0xFFEAF5F2)
    TerminalLineKind.STDERR -> Color(0xFFFF9A8E)
    TerminalLineKind.SYSTEM -> Color(0xFF98A6AE)
}

private fun formatSize(size: Long): String {
    if (size <= 0L) return "0 B"
    val units = listOf("B", "KB", "MB", "GB")
    var value = size.toDouble()
    var unitIndex = 0
    while (value >= 1024 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex += 1
    }
    return if (value >= 100 || unitIndex == 0) "${value.toInt()} ${units[unitIndex]}" else String.format("%.1f %s", value, units[unitIndex])
}
