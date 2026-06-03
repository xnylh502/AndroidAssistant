package com.linbo.androidassistant.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp

private data class TerminalGuideCommand(
    val command: String,
    val description: String,
)

@Composable
fun TerminalGuideDialog(
    onDismiss: () -> Unit,
) {
    val commands = listOf(
        TerminalGuideCommand("pwd", "查看当前终端工作目录"),
        TerminalGuideCommand("ls", "查看当前目录文件"),
        TerminalGuideCommand("cd /storage/emulated/0/...", "切换到手机存储里的项目目录"),
        TerminalGuideCommand("git status", "检查当前仓库状态"),
        TerminalGuideCommand("rg MainActivity", "全文搜索代码或配置"),
        TerminalGuideCommand("./gradlew assembleDebug", "构建 Android APK"),
        TerminalGuideCommand("node index.js", "运行本地 JS 脚本或小游戏服务"),
        TerminalGuideCommand("python main.py", "运行 Python 脚本或爬虫"),
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0B0E12),
            border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight.copy(alpha = 0.55f)),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = "终端教程",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                    )
                    Surface(
                        modifier = Modifier.clickable(onClick = onDismiss),
                        shape = RoundedCornerShape(999.dp),
                        color = GlassSurface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
                    ) {
                        Text(
                            text = "退出",
                            modifier = Modifier
                                .background(Color.Transparent)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary,
                        )
                    }
                }

                Text(
                    text = "这个终端会真正调用 Termux。AI 用 run_termux_command / run_background_task 时，也会把输出附着到这里。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )

                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(commands) { item ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF10151B),
                            border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight.copy(alpha = 0.45f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "$ ${item.command}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                    color = Color(0xFFF5F7FA),
                                )
                                Text(
                                    text = item.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "常用建议：先 cd 到项目目录，再用 ls / rg 看结构；构建时优先 ./gradlew assembleDebug；长任务直接交给 AI，它会自动把输出同步到当前终端会话。",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextTertiary,
                )

                Surface(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onDismiss),
                    shape = RoundedCornerShape(14.dp),
                    color = AccentOrange,
                ) {
                    Text(
                        text = "我知道了",
                        modifier = Modifier
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .background(Color.Transparent),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                    )
                }
            }
        }
    }
}
