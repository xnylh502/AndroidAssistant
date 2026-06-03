@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.linbo.androidassistant.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linbo.androidassistant.model.TerminalLineKind
import com.linbo.androidassistant.model.TerminalSession
import com.linbo.androidassistant.ui.theme.AppDarkOutline
import com.linbo.androidassistant.ui.theme.AppPrimary
import com.linbo.androidassistant.ui.theme.AppSecondary
import com.linbo.androidassistant.ui.theme.AuroraBackground

/**
 * 嵌入式终端面板 — 类似 VS Code 底部终端
 * 用于在对话界面实时显示 AI 正在执行的终端命令和输出
 * 深色主题，等宽字体，流动式显示
 */
@Composable
fun EmbeddedTerminalPanel(
    terminal: TerminalSession?,
    isActive: Boolean,
    activeToolLabel: String?,
    activeToolInput: String?,
    maxHeight: Dp = 280.dp,
    onClose: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (terminal == null && !isActive) return

    var expanded by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val lines = terminal?.lines.orEmpty()

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) {
            listState.animateScrollToItem(lines.lastIndex)
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
        color = Color.Transparent,
        border = androidx.compose.foundation.BorderStroke(
            0.8.dp,
            Brush.verticalGradient(listOf(AppSecondary.copy(alpha = 0.20f), AppDarkOutline.copy(alpha = 0.30f))),
        ),
    ) {
        Box(modifier = Modifier.background(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF4F5F7))))) {
        Column {
            /* ─── 标题栏 ─── */
            TerminalPanelHeader(
                title = terminal?.title ?: "终端",
                isRunning = terminal?.running == true || isActive,
                activeLabel = activeToolLabel,
                expanded = expanded,
                onToggleExpand = { expanded = !expanded },
                onClose = onClose,
                onExpand = onExpand,
            )

            /* ─── 活跃命令 ─── */
            if (isActive && activeToolInput != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFF0E8C8B).copy(alpha = 0.06f),
                    border = androidx.compose.foundation.BorderStroke(0.6.dp, Color(0xFF0E8C8B).copy(alpha = 0.20f)),
                ) {
                    Text(
                        text = "▶ $activeToolInput",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = Color(0xFF0E8C8B),
                        ),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            /* ─── 终端输出 ─── */
            val panelHeight = if (expanded) maxHeight * 1.5f else maxHeight
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (lines.isEmpty()) 60.dp else panelHeight),
            ) {
                if (lines.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "~$",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    color = Color(0xFF0E8C8B),
                                ),
                            )
                            if (isActive) {
                                val transition = rememberInfiniteTransition(label = "cursor-blink")
                                val alpha by transition.animateFloat(
                                    initialValue = 1f,
                                    targetValue = 0f,
                                    animationSpec = infiniteRepeatable(
                                        animation = tween(530),
                                        repeatMode = RepeatMode.Reverse,
                                    ),
                                    label = "cursor",
                                )
                                Text(
                                    text = "▌",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        color = Color(0xFF0E8C8B).copy(alpha = alpha),
                                    ),
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        items(lines, key = { it.id }) { line ->
                            TerminalLineRow(line = line)
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun TerminalPanelHeader(
    title: String,
    isRunning: Boolean,
    activeLabel: String?,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onClose: () -> Unit,
    onExpand: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.Terminal,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = Color(0xFF5A6270),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF333A45),
            ),
        )
        if (isRunning) {
            Spacer(modifier = Modifier.width(8.dp))
            val transition = rememberInfiniteTransition(label = "running-dot")
            val dotAlpha by transition.animateFloat(
                initialValue = 0.3f, targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
                label = "dot-alpha",
            )
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF66BB6A).copy(alpha = dotAlpha)),
            )
            if (activeLabel != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = activeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color(0xFF0E8C8B),
                        fontFamily = FontFamily.Monospace,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        IconButton(onClick = onToggleExpand, modifier = Modifier.size(24.dp)) {
            Icon(
                if (expanded) Icons.Outlined.UnfoldLess else Icons.Outlined.UnfoldMore,
                contentDescription = if (expanded) "收缩" else "展开",
                modifier = Modifier.size(14.dp),
                tint = Color(0xFF5A6270),
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        IconButton(onClick = onExpand, modifier = Modifier.size(24.dp)) {
            Icon(
                Icons.Outlined.Code,
                contentDescription = "全屏终端",
                modifier = Modifier.size(14.dp),
                tint = Color(0xFF5A6270),
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        IconButton(onClick = onClose, modifier = Modifier.size(24.dp)) {
            Icon(
                Icons.Outlined.Close,
                contentDescription = "关闭",
                modifier = Modifier.size(14.dp),
                tint = Color(0xFF5A6270),
            )
        }
    }
}

@Composable
private fun TerminalLineRow(line: com.linbo.androidassistant.model.TerminalOutputLine) {
    Text(
        text = line.text.ifEmpty { " " },
        style = MaterialTheme.typography.bodySmall.copy(
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = when (line.kind) {
                TerminalLineKind.COMMAND -> AppPrimary // 靛蓝
                TerminalLineKind.STDERR -> Color(0xFFFF5252) // 霓虹红错误
                TerminalLineKind.SYSTEM -> AppSecondary
                TerminalLineKind.STDOUT -> Color(0xFF1F2430)
            },
        ),
    )
}
