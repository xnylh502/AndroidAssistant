package com.linbo.editor.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linbo.editor.model.EditorTab
import com.linbo.editor.model.Language
import com.linbo.editor.ui.theme.EditorColors

/**
 * 编辑器标签栏 — 对标 VS Code 的 Tab Bar
 *
 * ┌─────────┬─────────┬─────────┬──────────────────┐
 * │ file.kt ×│ app.py ×│ main.js*│                  │
 * └─────────┴─────────┴─────────┴──────────────────┘
 *
 * 特性：
 * - 横向滚动
 * - 活动标签高亮
 * - 修改指示器（圆点/星号）
 * - 预览模式（斜体）
 * - 固定标签（钉图标）
 * - 关闭按钮
 * - 文件语言颜色小条
 */
@Composable
fun EditorTabBar(
    tabs: List<EditorTab>,
    activeTabId: String?,
    colors: EditorColors,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onPinTab: (String) -> Unit,
) {
    if (tabs.isEmpty()) return

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(35.dp)
            .background(colors.tabBarBackground)
            .horizontalScroll(rememberScrollState()),
    ) {
        tabs.forEach { tab ->
            TabItem(
                tab = tab,
                isActive = tab.id == activeTabId,
                colors = colors,
                onSelect = { onSelectTab(tab.id) },
                onClose = { onCloseTab(tab.id) },
                onPin = { onPinTab(tab.id) },
            )
        }
    }

    // 标签栏底部边框
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(colors.tabBorder)
    )
}

@Composable
private fun TabItem(
    tab: EditorTab,
    isActive: Boolean,
    colors: EditorColors,
    onSelect: () -> Unit,
    onClose: () -> Unit,
    onPin: () -> Unit,
) {
    Box {
        Row(
            modifier = Modifier
                .height(35.dp)
                .background(
                    if (isActive) colors.editorBackground
                    else colors.tabBarBackground
                )
                .clickable(onClick = onSelect)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 文件图标（语言颜色点）
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(
                        getLanguageColor(tab.file.language),
                        shape = CircleShape,
                    )
            )

            Spacer(Modifier.width(8.dp))

            // 文件名
            Text(
                text = tab.file.name,
                style = TextStyle(
                    fontSize = 13.sp,
                    color = if (isActive) colors.tabActiveForeground else colors.tabInactiveForeground,
                    fontStyle = if (tab.isPreview) FontStyle.Italic else FontStyle.Normal,
                ),
                maxLines = 1,
            )

            Spacer(Modifier.width(8.dp))

            // 修改指示器 / 关闭按钮
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                if (tab.file.isModified) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(colors.modifiedIndicator, CircleShape)
                    )
                } else {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Close Tab",
                        tint = if (isActive)
                            colors.tabActiveForeground.copy(alpha = 0.5f)
                        else
                            colors.tabInactiveForeground.copy(alpha = 0.3f),
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }

        // 活动标签顶部高亮线
        if (isActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(colors.accentColor)
            )
        }

        // 固定标签图标
        if (tab.isPinned) {
            Icon(
                Icons.Outlined.PushPin,
                contentDescription = "Pinned",
                tint = colors.tabActiveForeground.copy(alpha = 0.5f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(10.dp)
                    .offset(x = (-2).dp, y = 2.dp),
            )
        }

        // 右边框
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(1.dp)
                .fillMaxHeight()
                .background(colors.tabBorder)
        )
    }
}

private fun getLanguageColor(language: Language): Color {
    return when (language) {
        Language.KOTLIN -> Color(0xFF7F52FF)
        Language.JAVA -> Color(0xFFB07219)
        Language.PYTHON -> Color(0xFF3572A5)
        Language.JAVASCRIPT -> Color(0xFFF1E05A)
        Language.TYPESCRIPT -> Color(0xFF3178C6)
        Language.HTML -> Color(0xFFE34C26)
        Language.CSS -> Color(0xFF563D7C)
        Language.JSON -> Color(0xFF292929)
        Language.MARKDOWN -> Color(0xFF083FA1)
        Language.RUST -> Color(0xFFDEA584)
        Language.GO -> Color(0xFF00ADD8)
        Language.SWIFT -> Color(0xFFF05138)
        Language.CPP -> Color(0xFFF34B7D)
        Language.C -> Color(0xFF555555)
        Language.CSHARP -> Color(0xFF178600)
        Language.PHP -> Color(0xFF4F5D95)
        Language.RUBY -> Color(0xFF701516)
        Language.DART -> Color(0xFF00B4AB)
        Language.SHELL -> Color(0xFF89E051)
        Language.SQL -> Color(0xFFE38C00)
        Language.XML -> Color(0xFF0060AC)
        Language.YAML -> Color(0xFFCB171E)
        else -> Color(0xFF858585)
    }
}
