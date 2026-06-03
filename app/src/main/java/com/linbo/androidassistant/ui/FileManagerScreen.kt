@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package com.linbo.androidassistant.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.linbo.androidassistant.model.AssistantUiState
import com.linbo.androidassistant.model.WorkspaceEntry
import com.linbo.androidassistant.ui.theme.AppPrimary
import com.linbo.androidassistant.ui.theme.AuroraBackground

/**
 * MT管理器风格的文件管理器界面，支持：
 * - 浏览所有文件夹/文件
 * - 编辑文本/代码文件
 * - 管理APK安装包（提取、查看内部结构）
 */
@Composable
fun FileManagerScreen(
    uiState: AssistantUiState,
    onRefreshWorkspace: () -> Unit,
    onOpenDirectory: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onFilesBack: () -> Unit,
    onExtractApk: (String) -> Unit,
    onOpenEditor: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }

    AuroraBackground(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            /* ─── 顶部导航栏 ─── */
            FileManagerTopBar(
                currentPath = uiState.fileBrowserPath,
                onBack = onFilesBack,
                onRefresh = onRefreshWorkspace,
                onToggleSearch = { showSearch = !showSearch },
                onOpenEditor = onOpenEditor,
            )

        /* ─── 路径面包屑 ─── */
        PathBreadcrumb(
            path = uiState.fileBrowserPath,
            onNavigate = onOpenDirectory,
        )

        /* ─── 搜索栏 ─── */
        AnimatedVisibility(
            visible = showSearch,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(AppPrimary.copy(alpha = 0.25f), BorderLight.copy(alpha = 0.30f))
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ),
                shape = RoundedCornerShape(14.dp),
                color = Color.Transparent,
            ) {
                Box(
                    modifier = Modifier.background(
                        brush = Brush.verticalGradient(
                            colors = listOf(AppSurface.copy(alpha = 0.88f), Color(0xFF0E0F14).copy(alpha = 0.92f))
                        )
                    )
                ) {
                    androidx.compose.material3.OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("搜索文件...", color = TextTertiary) },
                        singleLine = true,
                        leadingIcon = {
                            Icon(Icons.Outlined.Search, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(18.dp))
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            unfocusedBorderColor = Color.Transparent,
                            focusedBorderColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            cursorColor = TextPrimary,
                        ),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                    )
                }
            }
        }

        /* ─── 快捷入口 ─── */
        QuickAccessRow(onOpenDirectory = onOpenDirectory)

        /* ─── 文件列表 ─── */
        val filteredEntries = remember(uiState.fileEntries, searchQuery) {
            if (searchQuery.isBlank()) uiState.fileEntries
            else uiState.fileEntries.filter { it.name.contains(searchQuery, ignoreCase = true) }
        }

        if (uiState.isLoadingFiles) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.dp,
                        color = AppPrimary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("加载中...", style = MaterialTheme.typography.bodySmall, color = TextTertiary)
                }
            }
        } else if (filteredEntries.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = TextTertiary.copy(alpha = 0.5f),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (uiState.fileBrowserPath.isBlank()) "选择工作区以浏览文件" else "此目录为空",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextTertiary,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                // 目录在前，文件在后
                val sorted = filteredEntries.sortedWith(
                    compareByDescending<WorkspaceEntry> { it.isDirectory }
                        .thenBy { it.name.lowercase() }
                )
                items(sorted, key = { it.path }) { entry ->
                    FileEntryRow(
                        entry = entry,
                        onClick = {
                            if (entry.isDirectory) onOpenDirectory(entry.path)
                            else {
                                val ext = entry.name.substringAfterLast('.', "").lowercase()
                                if (ext == "apk") {
                                    onExtractApk(entry.path)
                                } else {
                                    onOpenFile(entry.path)
                                }
                            }
                        },
                        onLongClick = {
                            val ext = entry.name.substringAfterLast('.', "").lowercase()
                            if (ext == "apk") {
                                onExtractApk(entry.path)
                            }
                        },
                    )
                }
            }
        }

        /* ─── 底部状态栏 ─── */
        FileManagerStatusBar(
            path = uiState.fileBrowserPath,
            fileCount = uiState.fileEntries.count { !it.isDirectory },
            dirCount = uiState.fileEntries.count { it.isDirectory },
        )
        }
    }
}

@Composable
private fun FileManagerTopBar(
    currentPath: String,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onToggleSearch: () -> Unit,
    onOpenEditor: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回上级", tint = TextPrimary)
        }
        Text(
            text = currentPath.substringAfterLast('/').ifBlank { "文件管理" },
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        IconButton(onClick = onToggleSearch, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Outlined.Search, contentDescription = "搜索", tint = TextSecondary, modifier = Modifier.size(20.dp))
        }
        IconButton(onClick = onRefresh, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Outlined.Refresh, contentDescription = "刷新", tint = TextSecondary, modifier = Modifier.size(20.dp))
        }
        IconButton(onClick = onOpenEditor, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Outlined.Code, contentDescription = "代码空间", tint = AppPrimary, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun PathBreadcrumb(
    path: String,
    onNavigate: (String) -> Unit,
) {
    if (path.isBlank()) return
    val segments = path.split("/").filter { it.isNotBlank() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Root
        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { onNavigate("/") },
            shape = RoundedCornerShape(8.dp),
            color = Color.Transparent,
        ) {
            Text(
                text = "/",
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelMedium,
                color = AppPrimary,
            )
        }
        segments.forEachIndexed { index, segment ->
            Text("›", color = TextTertiary, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 2.dp))
            val targetPath = "/" + segments.take(index + 1).joinToString("/")
            val isLast = index == segments.lastIndex
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onNavigate(targetPath) },
                shape = RoundedCornerShape(8.dp),
                color = if (isLast) AppPrimary.copy(alpha = 0.08f) else Color.Transparent,
            ) {
                Text(
                    text = segment,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isLast) AppPrimary else TextSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun QuickAccessRow(onOpenDirectory: (String) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            QuickAccessChip(
                icon = Icons.Outlined.Storage,
                label = "内部存储",
                onClick = { onOpenDirectory("/sdcard") },
            )
        }
        item {
            QuickAccessChip(
                icon = Icons.Outlined.Folder,
                label = "下载",
                onClick = { onOpenDirectory("/sdcard/Download") },
            )
        }
        item {
            QuickAccessChip(
                icon = Icons.Outlined.Android,
                label = "Android",
                onClick = { onOpenDirectory("/sdcard/Android") },
            )
        }
        item {
            QuickAccessChip(
                icon = Icons.Outlined.Description,
                label = "Documents",
                onClick = { onOpenDirectory("/sdcard/Documents") },
            )
        }
        item {
            QuickAccessChip(
                icon = Icons.Outlined.Image,
                label = "图片",
                onClick = { onOpenDirectory("/sdcard/Pictures") },
            )
        }
        item {
            QuickAccessChip(
                icon = Icons.Outlined.Archive,
                label = "Termux",
                onClick = { onOpenDirectory("/data/data/com.termux/files/home") },
            )
        }
    }
}

@Composable
private fun QuickAccessChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(AppPrimary.copy(alpha = 0.25f), BorderLight.copy(alpha = 0.30f))
                ),
                shape = RoundedCornerShape(12.dp)
            ),
        shape = RoundedCornerShape(12.dp),
        color = Color.Transparent,
    ) {
        Box(
            modifier = Modifier.background(
                brush = Brush.verticalGradient(
                    colors = listOf(AppSurface.copy(alpha = 0.85f), Color(0xFF0E0F14).copy(alpha = 0.90f))
                )
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = AppPrimary)
                Text(label, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
            }
        }
    }
}

@Composable
private fun FileEntryRow(
    entry: WorkspaceEntry,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val ext = entry.name.substringAfterLast('.', "").lowercase()
    val icon = when {
        entry.isDirectory -> Icons.Outlined.Folder
        ext == "apk" -> Icons.Outlined.Android
        ext in setOf("zip", "tar", "gz", "rar", "7z", "xz", "bz2") -> Icons.Outlined.Archive
        ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "svg") -> Icons.Outlined.Image
        ext in setOf("mp4", "mkv", "avi", "mov", "webm") -> Icons.Outlined.Movie
        ext in setOf("mp3", "wav", "ogg", "flac", "aac", "m4a") -> Icons.Outlined.MusicNote
        ext in setOf("kt", "java", "py", "js", "ts", "c", "cpp", "h", "rs", "go", "rb", "php", "swift") -> Icons.Outlined.Code
        ext in setOf("xml", "json", "yaml", "yml", "toml", "ini", "conf", "cfg", "properties") -> Icons.Outlined.Description
        ext in setOf("txt", "md", "log", "csv") -> Icons.Outlined.Description
        ext in setOf("html", "htm", "css", "scss", "less") -> Icons.Outlined.Code
        ext in setOf("sh", "bash", "zsh", "bat", "ps1") -> Icons.Outlined.Code
        ext in setOf("gradle", "kts") -> Icons.Outlined.Code
        ext in setOf("smali", "dex") -> Icons.Outlined.Code
        else -> Icons.Outlined.InsertDriveFile
    }
    val iconTint = when {
        entry.isDirectory -> Color(0xFF5B9BD5)
        ext == "apk" -> Color(0xFF66BB6A)
        ext in setOf("zip", "tar", "gz", "rar", "7z") -> Color(0xFFFF9800)
        ext in setOf("kt", "java") -> Color(0xFF7C4DFF)
        ext in setOf("py") -> Color(0xFF2196F3)
        ext in setOf("js", "ts") -> Color(0xFFFDD835)
        ext in setOf("xml", "json") -> Color(0xFFE91E63)
        ext in setOf("smali", "dex") -> Color(0xFFFF5722)
        else -> TextTertiary
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        shape = RoundedCornerShape(12.dp),
        color = Color.Transparent,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(iconTint.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = iconTint)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!entry.isDirectory && entry.size > 0) {
                    Text(
                        text = formatFileSize(entry.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary,
                    )
                }
            }
            if (ext == "apk") {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFF66BB6A).copy(alpha = 0.12f),
                ) {
                    Text(
                        text = "APK",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF66BB6A),
                    )
                }
            }
            if (ext in setOf("zip", "tar", "gz", "rar", "7z", "jar", "dex")) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFFFF9800).copy(alpha = 0.12f),
                ) {
                    Text(
                        text = "提取",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFF9800),
                    )
                }
            }
        }
    }
}

@Composable
private fun FileManagerStatusBar(
    path: String,
    fileCount: Int,
    dirCount: Int,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 0.5.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(AppPrimary.copy(alpha = 0.15f), BorderLight.copy(alpha = 0.20f))
                ),
                shape = RoundedCornerShape(0.dp)
            ),
        color = Color.Transparent,
    ) {
        Box(
            modifier = Modifier.background(
                brush = Brush.verticalGradient(
                    colors = listOf(AppSurface.copy(alpha = 0.80f), Color(0xFF0E0F14).copy(alpha = 0.88f))
                )
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${dirCount} 个文件夹，${fileCount} 个文件",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary,
                )
                Text(
                    text = path.ifBlank { "未连接工作区" },
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 12.dp),
                )
            }
        }
    }
}

private fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "${bytes}B"
        bytes < 1024 * 1024 -> "${bytes / 1024}KB"
        bytes < 1024 * 1024 * 1024 -> String.format("%.1fMB", bytes / (1024.0 * 1024.0))
        else -> String.format("%.2fGB", bytes / (1024.0 * 1024.0 * 1024.0))
    }
}
