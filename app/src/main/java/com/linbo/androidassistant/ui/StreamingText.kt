package com.linbo.androidassistant.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import kotlinx.coroutines.delay

/**
 * 流动式文本输出组件
 * 按每秒 N 个字符的速度逐步显示文本内容
 * 一旦输出完毕便固定不变
 */
@Composable
fun StreamingText(
    fullText: String,
    animate: Boolean,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = TextPrimary,
    charsPerTick: Int = 4,
    tickDelayMs: Long = 18L,
    modifier: Modifier = Modifier,
    onAnimationComplete: () -> Unit = {},
) {
    if (!animate || fullText.isBlank()) {
        Text(
            text = fullText,
            style = style,
            color = color,
            modifier = modifier,
        )
        return
    }

    var visibleLength by remember(fullText) { mutableStateOf(0) }
    var completed by remember(fullText) { mutableStateOf(false) }

    LaunchedEffect(fullText) {
        visibleLength = 0
        completed = false
        val totalLength = fullText.length
        // 根据文本长度动态调整速度
        val adjustedChars = when {
            totalLength > 2000 -> charsPerTick * 4
            totalLength > 800 -> charsPerTick * 2
            totalLength > 200 -> charsPerTick
            else -> maxOf(1, charsPerTick / 2)
        }
        val adjustedDelay = when {
            totalLength > 2000 -> tickDelayMs / 2
            totalLength > 800 -> tickDelayMs
            else -> tickDelayMs * 2
        }

        while (visibleLength < totalLength) {
            delay(adjustedDelay)
            visibleLength = (visibleLength + adjustedChars).coerceAtMost(totalLength)
        }
        completed = true
        onAnimationComplete()
    }

    val displayText = if (completed) fullText else fullText.take(visibleLength)

    Text(
        text = displayText,
        style = style,
        color = color,
        modifier = modifier.animateContentSize(),
    )
}

/**
 * 流动式代码输出组件
 * 适用于终端输出和代码块 — 等宽字体 + 语法高亮基础色
 */
@Composable
fun StreamingCodeText(
    fullText: String,
    animate: Boolean,
    charsPerTick: Int = 8,
    tickDelayMs: Long = 12L,
    modifier: Modifier = Modifier,
    onAnimationComplete: () -> Unit = {},
) {
    if (!animate || fullText.isBlank()) {
        Text(
            text = colorizeTerminalOutput(fullText),
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            ),
            modifier = modifier,
        )
        return
    }

    var visibleLength by remember(fullText) { mutableStateOf(0) }
    var completed by remember(fullText) { mutableStateOf(false) }

    LaunchedEffect(fullText) {
        visibleLength = 0
        completed = false
        val totalLength = fullText.length
        val adjustedChars = if (totalLength > 1000) charsPerTick * 3 else charsPerTick
        while (visibleLength < totalLength) {
            delay(tickDelayMs)
            visibleLength = (visibleLength + adjustedChars).coerceAtMost(totalLength)
        }
        completed = true
        onAnimationComplete()
    }

    val displayText = if (completed) fullText else fullText.take(visibleLength)

    Text(
        text = colorizeTerminalOutput(displayText),
        style = MaterialTheme.typography.bodySmall.copy(
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
        ),
        modifier = modifier.animateContentSize(),
    )
}

private fun colorizeTerminalOutput(text: String): AnnotatedString = buildAnnotatedString {
    text.lineSequence().forEachIndexed { index, line ->
        if (index > 0) append('\n')
        val style = when {
            line.startsWith("$") || line.startsWith("~$") || line.startsWith(">>>") ->
                SpanStyle(color = Color(0xFF7CD5D4)) // 命令提示符 — 青色
            line.startsWith("+") ->
                SpanStyle(color = Color(0xFF66BB6A)) // diff 新增 — 绿色
            line.startsWith("-") ->
                SpanStyle(color = Color(0xFFFF8A80)) // diff 删除 — 红色
            line.startsWith("error", ignoreCase = true) || line.startsWith("E:") || line.contains("Error") ->
                SpanStyle(color = Color(0xFFFF5252)) // 错误 — 红色
            line.startsWith("warning", ignoreCase = true) || line.startsWith("W:") ->
                SpanStyle(color = Color(0xFFFFD740)) // 警告 — 黄色
            line.startsWith("//") || line.startsWith("#") ->
                SpanStyle(color = Color(0xFF6A9955)) // 注释 — 绿色
            else ->
                SpanStyle(color = Color(0xFFD4D4D4)) // 普通输出 — 浅灰
        }
        withStyle(style) { append(line) }
    }
}
