package com.linbo.editor.ui

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linbo.editor.model.CommandEntry
import com.linbo.editor.ui.theme.EditorColors

/**
 * 命令面板 — 对标 VS Code 的 Command Palette (Ctrl+Shift+P)
 *
 * ┌─────────────────────────────────────────┐
 * │ > Search commands...                    │
 * ├─────────────────────────────────────────┤
 * │ 📁 File: Save              Ctrl+S      │
 * │ 📁 File: Save All          Ctrl+Shift+S│
 * │ 👁️ View: Toggle Sidebar    Ctrl+B      │
 * │ 👁️ View: Toggle Terminal   Ctrl+`      │
 * │ 🎨 Preferences: Color Theme            │
 * │ ⭐ Editor: Font Size                    │
 * └─────────────────────────────────────────┘
 */
@Composable
fun CommandPalette(
    commands: List<CommandEntry>,
    filter: String,
    colors: EditorColors,
    onFilterChange: (String) -> Unit,
    onSelect: (CommandEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }

    // 过滤命令
    val filteredCommands = remember(commands, filter) {
        if (filter.isEmpty()) commands
        else commands.filter {
            it.label.contains(filter, ignoreCase = true) ||
            it.category.contains(filter, ignoreCase = true)
        }
    }

    // 全屏半透明遮罩
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f))
            .clickable(onClick = onDismiss),
    ) {
        // 命令面板卡片
        Column(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 400.dp)
                .align(Alignment.TopCenter)
                .padding(top = 24.dp)
                .shadow(8.dp, RoundedCornerShape(8.dp))
                .clip(RoundedCornerShape(8.dp))
                .background(colors.dropdownBackground)
                .border(1.dp, colors.dropdownBorder, RoundedCornerShape(8.dp))
                .clickable(enabled = false) { }, // 阻止点击穿透
        ) {
            // 搜索输入框
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .background(colors.inputBackground)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "> ",
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.accentColor,
                        fontFamily = FontFamily.Monospace,
                    ),
                )
                BasicTextField(
                    value = filter,
                    onValueChange = onFilterChange,
                    textStyle = TextStyle(
                        fontSize = 14.sp,
                        color = colors.inputForeground,
                        fontFamily = FontFamily.Default,
                    ),
                    cursorBrush = SolidColor(colors.editorCursorForeground),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester),
                    singleLine = true,
                    decorationBox = { innerTextField ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (filter.isEmpty()) {
                                Text(
                                    "Type a command name...",
                                    style = TextStyle(fontSize = 14.sp, color = colors.inputPlaceholder),
                                )
                            }
                            innerTextField()
                        }
                    },
                )
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "Close",
                    tint = colors.inputForeground.copy(alpha = 0.5f),
                    modifier = Modifier
                        .size(18.dp)
                        .clickable(onClick = onDismiss),
                )
            }

            // 分隔线
            HorizontalDivider(color = colors.borderColor, thickness = 1.dp)

            // 命令列表
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(filteredCommands) { command ->
                    CommandItem(command, colors) { onSelect(command) }
                }
            }
        }
    }

    // 自动聚焦输入框
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
}

@Composable
private fun CommandItem(
    command: CommandEntry,
    colors: EditorColors,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 类别图标
        Text(
            text = getCategoryIcon(command.category),
            fontSize = 14.sp,
        )
        Spacer(Modifier.width(8.dp))

        // 命令名称
        Text(
            text = command.label,
            style = TextStyle(
                fontSize = 13.sp,
                color = colors.dropdownForeground,
            ),
            modifier = Modifier.weight(1f),
        )

        // 快捷键
        if (command.keybinding.isNotEmpty()) {
            Text(
                text = command.keybinding,
                style = TextStyle(
                    fontSize = 11.sp,
                    color = colors.dropdownForeground.copy(alpha = 0.5f),
                    fontFamily = FontFamily.Monospace,
                ),
            )
        }
    }
}

private fun getCategoryIcon(category: String): String {
    return when (category.lowercase()) {
        "file" -> "📁"
        "view" -> "👁️"
        "editor" -> "✏️"
        "preferences" -> "⚙️"
        "terminal" -> "🖥️"
        "debug" -> "🐛"
        "git" -> "🔀"
        else -> "⚡"
    }
}
