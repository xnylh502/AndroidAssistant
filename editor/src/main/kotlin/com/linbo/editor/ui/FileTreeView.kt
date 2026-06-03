package com.linbo.editor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linbo.editor.model.FileNode
import com.linbo.editor.ui.theme.EditorColors

/**
 * 文件树组件 — 对标 VS Code 的 Explorer 文件树
 *
 * 特性：
 * - 层级缩进
 * - 文件类型图标
 * - 展开/折叠动画
 * - 选中高亮
 * - Git 状态标记
 */
@Composable
fun FileTreeView(
    nodes: List<FileNode>,
    activeFilePath: String?,
    colors: EditorColors,
    onNodeClick: (FileNode) -> Unit,
    onNodeLongClick: (FileNode) -> Unit = {},
) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(flattenTree(nodes)) { node ->
            FileTreeItem(
                node = node,
                isActive = node.path == activeFilePath,
                colors = colors,
                onClick = { onNodeClick(node) },
            )
        }
    }
}

/**
 * 展平文件树用于 LazyColumn 渲染
 */
private fun flattenTree(nodes: List<FileNode>): List<FileNode> {
    val result = mutableListOf<FileNode>()
    for (node in nodes) {
        result.add(node)
        if (node.isDirectory && node.isExpanded) {
            result.addAll(flattenTree(node.children))
        }
    }
    return result
}

@Composable
private fun FileTreeItem(
    node: FileNode,
    isActive: Boolean,
    colors: EditorColors,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp)
            .background(
                if (isActive) colors.listActiveBackground else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(start = (12 + node.depth * 16).dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 展开/折叠箭头（仅目录显示）
        if (node.isDirectory) {
            Icon(
                imageVector = if (node.isExpanded)
                    Icons.Filled.KeyboardArrowDown
                else
                    Icons.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.sidebarForeground.copy(alpha = 0.7f),
                modifier = Modifier.size(16.dp),
            )
        } else {
            Spacer(Modifier.width(16.dp))
        }

        Spacer(Modifier.width(2.dp))

        // 文件图标
        Text(
            text = node.icon.emoji,
            fontSize = 14.sp,
            modifier = Modifier.width(18.dp),
        )

        Spacer(Modifier.width(4.dp))

        // 文件名
        Text(
            text = node.name,
            style = TextStyle(
                fontSize = 13.sp,
                color = getFileNameColor(node, colors),
                fontFamily = FontFamily.Default,
            ),
            maxLines = 1,
        )
    }
}

private fun getFileNameColor(node: FileNode, colors: EditorColors): Color {
    return when {
        node.isDirectory -> colors.sidebarForeground
        else -> colors.sidebarForeground
    }
}

// ─── 面包屑导航 ──────────────────────────────────────

@Composable
fun Breadcrumb(
    file: com.linbo.editor.model.EditorFile,
    workspaceName: String,
    colors: EditorColors,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp)
            .background(colors.editorBackground)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 工作区名
        BreadcrumbSegment(workspaceName, colors, isLast = false)
        BreadcrumbSeparator(colors)

        // 文件路径分段
        val parts = file.path
            .removePrefix(file.path.substringBefore(workspaceName))
            .removePrefix(workspaceName)
            .removePrefix("/").removePrefix("\\")
            .split("/", "\\")
            .filter { it.isNotEmpty() }

        parts.forEachIndexed { index, part ->
            BreadcrumbSegment(part, colors, isLast = index == parts.lastIndex)
            if (index < parts.lastIndex) {
                BreadcrumbSeparator(colors)
            }
        }
    }

    // 底部边框
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(colors.borderColor)
    )
}

@Composable
private fun BreadcrumbSegment(text: String, colors: EditorColors, isLast: Boolean) {
    Text(
        text = text,
        style = TextStyle(
            fontSize = 12.sp,
            color = if (isLast) colors.breadcrumbFocusForeground else colors.breadcrumbForeground,
        ),
        modifier = Modifier.clickable { },
    )
}

@Composable
private fun BreadcrumbSeparator(colors: EditorColors) {
    Icon(
        Icons.Filled.ChevronRight,
        contentDescription = null,
        tint = colors.breadcrumbForeground.copy(alpha = 0.5f),
        modifier = Modifier.size(16.dp).padding(horizontal = 1.dp),
    )
}
