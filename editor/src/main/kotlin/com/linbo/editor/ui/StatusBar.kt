package com.linbo.editor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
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
import com.linbo.editor.model.EditorFile
import com.linbo.editor.model.Language
import com.linbo.editor.ui.theme.EditorColors
import com.linbo.editor.viewmodel.EditorUiState

/**
 * 状态栏 — 对标 VS Code 底部 Status Bar
 *
 * ┌──────────────────────────────────────────────────────┐
 * │ 🔀 main  ⓧ0 ⚠1 │ Ln 42, Col 18  │ Spaces: 4 │ UTF-8 │ LF │ Kotlin │
 * └──────────────────────────────────────────────────────┘
 */
@Composable
fun StatusBar(
    state: EditorUiState,
    colors: EditorColors,
    onToggleBottomPanel: () -> Unit,
    onChangeLanguage: () -> Unit,
    onChangeEncoding: () -> Unit,
    onChangeLineEnding: () -> Unit,
    onGoToLine: () -> Unit,
) {
    val file = state.activeFile

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp)
            .background(colors.statusBarBackground)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // ─── 左侧信息 ────────────────────────────────

        // Git 分支
        if (state.gitStatus.branch.isNotEmpty()) {
            StatusBarItem(
                icon = { Icon(Icons.Outlined.AccountTree, null, Modifier.size(12.dp), tint = colors.statusBarForeground) },
                text = state.gitStatus.branch,
                colors = colors,
            )
            StatusBarDivider(colors)
        }

        // 错误/警告计数
        StatusBarItem(
            icon = { Icon(Icons.Filled.Error, null, Modifier.size(12.dp), tint = if (state.errorCount > 0) Color(0xFFF85149) else colors.statusBarForeground.copy(alpha = 0.6f)) },
            text = state.errorCount.toString(),
            colors = colors,
            onClick = onToggleBottomPanel,
        )
        Spacer(Modifier.width(4.dp))
        StatusBarItem(
            icon = { Icon(Icons.Filled.Warning, null, Modifier.size(12.dp), tint = if (state.warningCount > 0) Color(0xFFE2C08D) else colors.statusBarForeground.copy(alpha = 0.6f)) },
            text = state.warningCount.toString(),
            colors = colors,
            onClick = onToggleBottomPanel,
        )

        Spacer(Modifier.weight(1f))

        // ─── 右侧信息 ────────────────────────────────

        if (file != null) {
            // 行号/列号
            StatusBarItem(
                text = "Ln ${file.cursorLine}, Col ${file.cursorColumn}",
                colors = colors,
                onClick = onGoToLine,
            )
            StatusBarDivider(colors)

            // 缩进
            StatusBarItem(
                text = if (state.config.insertSpaces) "Spaces: ${state.config.tabSize}" else "Tab Size: ${state.config.tabSize}",
                colors = colors,
            )
            StatusBarDivider(colors)

            // 编码
            StatusBarItem(
                text = file.encoding,
                colors = colors,
                onClick = onChangeEncoding,
            )
            StatusBarDivider(colors)

            // 行尾
            StatusBarItem(
                text = file.lineEnding.display,
                colors = colors,
                onClick = onChangeLineEnding,
            )
            StatusBarDivider(colors)

            // 语言
            StatusBarItem(
                text = file.language.displayName,
                colors = colors,
                onClick = onChangeLanguage,
            )
        }
    }
}

@Composable
private fun StatusBarItem(
    text: String,
    colors: EditorColors,
    icon: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .height(22.dp)
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
            )
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            icon()
            Spacer(Modifier.width(3.dp))
        }
        Text(
            text = text,
            style = TextStyle(
                fontSize = 12.sp,
                color = colors.statusBarForeground,
                fontFamily = FontFamily.Default,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun StatusBarDivider(colors: EditorColors) {
    Spacer(Modifier.width(2.dp))
}
