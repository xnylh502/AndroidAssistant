@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.linbo.androidassistant.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewSidebar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.linbo.androidassistant.data.HelpDocumentExporter
import com.linbo.androidassistant.data.TermuxInstaller
import com.linbo.androidassistant.model.AccessMode
import com.linbo.androidassistant.model.AssistantUiState
import com.linbo.androidassistant.model.HelpDocumentCatalog
import com.linbo.androidassistant.model.ModelCatalog
import com.linbo.androidassistant.ui.theme.AuroraBackground
import com.linbo.androidassistant.ui.theme.AppPrimary
import com.linbo.androidassistant.ui.theme.AppPrimaryVariant
import com.linbo.androidassistant.ui.theme.AppSecondary
import com.linbo.androidassistant.ui.theme.AppAccentPink
import com.linbo.androidassistant.model.SettingsDraft
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

private enum class SettingsPane(val title: String, val icon: ImageVector) {
    GENERAL("常规", Icons.Outlined.Settings),
    APPEARANCE("外观", Icons.Outlined.Palette),
    MODELS("模型", Icons.Outlined.ChatBubbleOutline),
    PERSONALITY("个性化", Icons.Outlined.Tune),
    ENVIRONMENT("环境", Icons.Outlined.Code),
    DOCS("文档", Icons.Outlined.Description),
    WORKSPACE("工作区", Icons.Outlined.FolderOpen),
    ARCHIVE("已归档对话", Icons.Outlined.Archive),
    ADVANCED("高级", Icons.Outlined.ViewSidebar),
}

private const val MODERN_TERMUX_BOOTSTRAP = """
mkdir -p ~/.termux
grep -q '^allow-external-apps=true' ~/.termux/termux.properties 2>/dev/null || echo 'allow-external-apps=true' >> ~/.termux/termux.properties
termux-reload-settings || true
termux-setup-storage
pkg update -y
pkg upgrade -y
pkg install -y git python nodejs-lts ripgrep clang cmake ninja openjdk-21 gradle kotlin apktool jadx unzip zip
"""

private data class AppearancePreset(
    val mode: String,
    val label: String,
    val accentColor: String,
    val backgroundColor: String,
    val foregroundColor: String,
    val contrastLevel: Int,
    val translucentSidebar: Boolean,
)

private val AppearancePresets = listOf(
    AppearancePreset("light", "浅色", "#4AA8A8", "#F7F8FB", "#111827", 45, false),
    AppearancePreset("dark", "深色", "#7C8CFF", "#101114", "#F4F6FA", 58, false),
    AppearancePreset("white", "白色", "#2563EB", "#FFFFFF", "#0F172A", 60, false),
    AppearancePreset("cyan", "青色", "#009688", "#EAFBFA", "#062D2F", 52, false),
)

@Composable
internal fun ModernSettingsScreen(
    uiState: AssistantUiState,
    onSettingsDraftChanged: ((SettingsDraft) -> SettingsDraft) -> Unit,
    onSaveSettings: () -> Unit,
    onUseGeminiPreset: () -> Unit,
    onUseYunwuPreset: () -> Unit,
    onUseDeepSeekPreset: () -> Unit,
    onUseMiniMaxPreset: () -> Unit,
    onTestModelChannel: () -> Unit,
    onPickWorkspace: () -> Unit,
    onPickFileWorkspace: () -> Unit,
    onPickInstalledAppWorkspace: () -> Unit,
    onUseDeviceStorage: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onRequestTermuxRunCommand: () -> Unit,
    onSelectAccessMode: (AccessMode) -> Unit,
    onArchiveCurrentChat: () -> Unit,
    onRestoreArchivedChat: (String) -> Unit,
    onDeleteArchivedChat: (String) -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val draft = uiState.settingsDraft
    val termuxInstalled = remember { runCatching { context.packageManager.getPackageInfo("com.termux", 0) }.isSuccess }
    val termuxShell = "/data/data/com.termux/files/usr/bin/bash"
    var pane by rememberSaveable { mutableStateOf(SettingsPane.GENERAL.name) }
    val selectedPane = runCatching { SettingsPane.valueOf(pane) }.getOrDefault(SettingsPane.GENERAL)

    AuroraBackground(modifier = Modifier.fillMaxSize()) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
    ) {
        val useSidebar = maxWidth >= 860.dp
        if (useSidebar) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    modifier = Modifier
                        .width(220.dp)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Transparent,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        Brush.verticalGradient(
                            colors = listOf(AppPrimary.copy(alpha = 0.25f), BorderLight.copy(alpha = 0.35f)),
                        ),
                    ),
                ) {
                    Box(
                        modifier = Modifier.background(
                            Brush.verticalGradient(
                                colors = listOf(AppSurface.copy(alpha = 0.96f), AppBackdrop.copy(alpha = 0.90f)),
                            ),
                        ),
                    ) {
                    Column(
                        modifier = Modifier
                            .padding(12.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            "设置",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 16.dp),
                        )
                        SettingsPane.entries.forEach {
                            SettingsSidebarItem(
                                title = it.title,
                                icon = it.icon,
                                selected = it == selectedPane,
                                onClick = { pane = it.name },
                            )
                        }
                    }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SettingsContentPane(
                        modifier = Modifier.weight(1f),
                        selectedPane = selectedPane,
                        uiState = uiState,
                        draft = draft,
                        context = context,
                        termuxInstalled = termuxInstalled,
                        termuxShell = termuxShell,
                        clipboard = clipboard,
                        onSettingsDraftChanged = onSettingsDraftChanged,
                        onUseGeminiPreset = onUseGeminiPreset,
                        onUseYunwuPreset = onUseYunwuPreset,
                        onUseDeepSeekPreset = onUseDeepSeekPreset,
                        onUseMiniMaxPreset = onUseMiniMaxPreset,
                        onTestModelChannel = onTestModelChannel,
                        onPickWorkspace = onPickWorkspace,
                        onPickFileWorkspace = onPickFileWorkspace,
                        onPickInstalledAppWorkspace = onPickInstalledAppWorkspace,
                        onUseDeviceStorage = onUseDeviceStorage,
                        onRequestAllFilesAccess = onRequestAllFilesAccess,
                        onRequestTermuxRunCommand = onRequestTermuxRunCommand,
                        onSelectAccessMode = onSelectAccessMode,
                        onArchiveCurrentChat = onArchiveCurrentChat,
                        onRestoreArchivedChat = onRestoreArchivedChat,
                        onDeleteArchivedChat = onDeleteArchivedChat,
                    )
                    SaveSettingsButton(onSaveSettings)
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Transparent,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        Brush.verticalGradient(
                            colors = listOf(AppPrimary.copy(alpha = 0.25f), BorderLight.copy(alpha = 0.35f)),
                        ),
                    ),
                ) {
                    Box(
                        modifier = Modifier.background(
                            Brush.verticalGradient(
                                colors = listOf(AppSurface.copy(alpha = 0.96f), AppBackdrop.copy(alpha = 0.90f)),
                            ),
                        ),
                    ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            "设置",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SettingsPane.entries.forEach {
                                SettingsNavChip(
                                    title = it.title,
                                    icon = it.icon,
                                    selected = it == selectedPane,
                                    onClick = { pane = it.name },
                                )
                            }
                        }
                    }
                    }
                }
                SettingsContentPane(
                    modifier = Modifier.weight(1f),
                    selectedPane = selectedPane,
                    uiState = uiState,
                    draft = draft,
                    context = context,
                    termuxInstalled = termuxInstalled,
                    termuxShell = termuxShell,
                    clipboard = clipboard,
                    onSettingsDraftChanged = onSettingsDraftChanged,
                    onUseGeminiPreset = onUseGeminiPreset,
                    onUseYunwuPreset = onUseYunwuPreset,
                    onUseDeepSeekPreset = onUseDeepSeekPreset,
                    onUseMiniMaxPreset = onUseMiniMaxPreset,
                    onTestModelChannel = onTestModelChannel,
                    onPickWorkspace = onPickWorkspace,
                    onPickFileWorkspace = onPickFileWorkspace,
                    onPickInstalledAppWorkspace = onPickInstalledAppWorkspace,
                    onUseDeviceStorage = onUseDeviceStorage,
                    onRequestAllFilesAccess = onRequestAllFilesAccess,
                    onRequestTermuxRunCommand = onRequestTermuxRunCommand,
                    onSelectAccessMode = onSelectAccessMode,
                    onArchiveCurrentChat = onArchiveCurrentChat,
                    onRestoreArchivedChat = onRestoreArchivedChat,
                    onDeleteArchivedChat = onDeleteArchivedChat,
                )
                SaveSettingsButton(onSaveSettings)
            }
        }
    }
    }
}

@Composable
private fun SettingsContentPane(
    modifier: Modifier,
    selectedPane: SettingsPane,
    uiState: AssistantUiState,
    draft: SettingsDraft,
    context: Context,
    termuxInstalled: Boolean,
    termuxShell: String,
    clipboard: androidx.compose.ui.platform.ClipboardManager,
    onSettingsDraftChanged: ((SettingsDraft) -> SettingsDraft) -> Unit,
    onUseGeminiPreset: () -> Unit,
    onUseYunwuPreset: () -> Unit,
    onUseDeepSeekPreset: () -> Unit,
    onUseMiniMaxPreset: () -> Unit,
    onTestModelChannel: () -> Unit,
    onPickWorkspace: () -> Unit,
    onPickFileWorkspace: () -> Unit,
    onPickInstalledAppWorkspace: () -> Unit,
    onUseDeviceStorage: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onRequestTermuxRunCommand: () -> Unit,
    onSelectAccessMode: (AccessMode) -> Unit,
    onArchiveCurrentChat: () -> Unit,
    onRestoreArchivedChat: (String) -> Unit,
    onDeleteArchivedChat: (String) -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            Brush.verticalGradient(
                colors = listOf(AppPrimary.copy(alpha = 0.25f), BorderLight.copy(alpha = 0.30f)),
            ),
        ),
    ) {
        Box(
            modifier = Modifier.background(
                Brush.verticalGradient(
                colors = listOf(AppSurface.copy(alpha = 0.96f), AppBackdrop.copy(alpha = 0.92f)),
                ),
            ),
        ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (selectedPane) {
                SettingsPane.GENERAL -> GeneralSettingsPanel(uiState, draft, onSettingsDraftChanged, onUseGeminiPreset, onUseYunwuPreset, onUseDeepSeekPreset, onUseMiniMaxPreset, onTestModelChannel, onSelectAccessMode)
                SettingsPane.APPEARANCE -> AppearanceSettingsPanel(draft, onSettingsDraftChanged)
                SettingsPane.MODELS -> ModelSettingsPanel(uiState, draft, onSettingsDraftChanged)
                SettingsPane.PERSONALITY -> PersonalitySettingsPanel(draft, onSettingsDraftChanged)
                SettingsPane.ENVIRONMENT -> EnvironmentSettingsPanel(context, draft, termuxInstalled, termuxShell, onSettingsDraftChanged, onRequestAllFilesAccess, onRequestTermuxRunCommand, clipboard)
                SettingsPane.DOCS -> DocumentsSettingsPanel()
                SettingsPane.WORKSPACE -> WorkspaceSettingsPanel(uiState, onPickWorkspace, onPickFileWorkspace, onPickInstalledAppWorkspace, onUseDeviceStorage)
                SettingsPane.ARCHIVE -> ArchiveSettingsPanel(uiState, onArchiveCurrentChat, onRestoreArchivedChat, onDeleteArchivedChat)
                SettingsPane.ADVANCED -> AdvancedSettingsPanel(draft, onSettingsDraftChanged)
            }
            }
        }
    }
}

@Composable
private fun SaveSettingsButton(
    onSaveSettings: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onSaveSettings),
        shape = RoundedCornerShape(12.dp),
        color = AppPrimary,
        border = androidx.compose.foundation.BorderStroke(0.8.dp, Brush.horizontalGradient(listOf(AppPrimaryVariant.copy(alpha = 0.60f), AppAccentPink.copy(alpha = 0.40f)))),
    ) {
        Box(modifier = Modifier.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            Text("保存设置", style = MaterialTheme.typography.titleSmall, color = Color.White)
        }
    }
}

@Composable
private fun GeneralSettingsPanel(
    uiState: AssistantUiState,
    draft: SettingsDraft,
    onSettingsDraftChanged: ((SettingsDraft) -> SettingsDraft) -> Unit,
    onUseGeminiPreset: () -> Unit,
    onUseYunwuPreset: () -> Unit,
    onUseDeepSeekPreset: () -> Unit,
    onUseMiniMaxPreset: () -> Unit,
    onTestModelChannel: () -> Unit,
    onSelectAccessMode: (AccessMode) -> Unit,
) {
    SettingsHeader("常规", "配置模型通道、默认密钥和智能体权限模式。")
    SettingsButtonRow(
        listOf(
            "使用云雾预设" to onUseYunwuPreset,
            "使用 Gemini 预设" to onUseGeminiPreset,
            "使用 DeepSeek 预设" to onUseDeepSeekPreset,
            "使用 MiniMax 预设" to onUseMiniMaxPreset,
        ),
    )
    SettingsField("接口地址", draft.baseUrl) { value -> onSettingsDraftChanged { it.copy(baseUrl = value) } }
    SettingsField("API 密钥", draft.apiKey, isPassword = true) { value -> onSettingsDraftChanged { it.copy(apiKey = value) } }
    SettingsField("默认模型", draft.defaultModel) { value -> onSettingsDraftChanged { it.copy(defaultModel = value) } }
    SettingsField("温度", draft.temperatureText, keyboardType = KeyboardType.Decimal) { value -> onSettingsDraftChanged { it.copy(temperatureText = value) } }
    SettingsButtonRow(
        listOf(
            "测试当前通道" to onTestModelChannel,
            "添加/更新自定义预设" to {
                onSettingsDraftChanged {
                    val model = it.defaultModel.trim()
                    val known = it.knownModelsText
                        .split(",", "\n")
                        .map { item -> item.trim() }
                        .filter { item -> item.isNotBlank() }
                        .toMutableList()
                    if (model.isNotBlank() && model !in known) {
                        known += model
                    }
                    it.copy(knownModelsText = known.distinct().joinToString(", "))
                }
            },
        ),
    )
    uiState.modelChannelTestStatus?.let { status ->
        SettingsInfoRow(
            if (uiState.modelChannelTestOk == true) "✓ 模型通道正常" else if (uiState.modelChannelTestOk == false) "模型通道异常" else "正在测试模型通道",
            status,
            accent = when (uiState.modelChannelTestOk) {
                true -> Color(0xFF128A3A)
                false -> Color(0xFFDC3545)
                null -> AccentOrange
            },
        )
    }
    SettingsHeader("权限模式", "选择智能体是只规划、只读检查，还是允许执行改动。", compact = true)
    AccessMode.entries.forEach { mode ->
        SettingsSelectionRow(
            title = accessModeTitle(mode),
            description = accessModeDescription(mode),
            selected = uiState.settings.accessMode == mode,
            onClick = { onSelectAccessMode(mode) },
        )
    }
}

@Composable
private fun AppearanceSettingsPanel(
    draft: SettingsDraft,
    onSettingsDraftChanged: ((SettingsDraft) -> SettingsDraft) -> Unit,
) {
    SettingsHeader("外观", "选择浅色、深色、白色或青色；默认建议使用白底黑字，保证手机上可读。")
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AppearancePresets.forEach { preset ->
            SettingsButton(preset.label, draft.themeMode.equals(preset.mode, ignoreCase = true)) {
                onSettingsDraftChanged {
                    it.copy(
                        themeMode = preset.mode,
                        accentColor = preset.accentColor,
                        backgroundColor = preset.backgroundColor,
                        foregroundColor = preset.foregroundColor,
                        contrastLevel = preset.contrastLevel,
                        translucentSidebar = preset.translucentSidebar,
                    )
                }
            }
        }
    }
    SettingsPreview(draft.accentColor, draft.backgroundColor, draft.foregroundColor)
    SettingsField("强调色", draft.accentColor) { value -> onSettingsDraftChanged { it.copy(accentColor = value) } }
    SettingsField("背景色", draft.backgroundColor) { value -> onSettingsDraftChanged { it.copy(backgroundColor = value) } }
    SettingsField("前景色", draft.foregroundColor) { value -> onSettingsDraftChanged { it.copy(foregroundColor = value) } }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("对比度", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Slider(
                modifier = Modifier.weight(1f),
                value = draft.contrastLevel.toFloat(),
                onValueChange = { value ->
                    onSettingsDraftChanged { it.copy(contrastLevel = value.toInt()) }
                },
                valueRange = 0f..100f,
            )
            Text(draft.contrastLevel.toString(), style = MaterialTheme.typography.labelLarge, color = TextSecondary)
        }
    }
    SettingsToggleRow(
        title = "半透明侧栏",
        description = "使用更柔和的半透明侧栏，而不是厚重实色块。",
        checked = draft.translucentSidebar,
        onCheckedChange = { checked ->
            onSettingsDraftChanged { it.copy(translucentSidebar = checked) }
        },
    )
}

@Composable
private fun ModelSettingsPanel(
    uiState: AssistantUiState,
    draft: SettingsDraft,
    onSettingsDraftChanged: ((SettingsDraft) -> SettingsDraft) -> Unit,
) {
    var showModelDetails by rememberSaveable { mutableStateOf(false) }
    val compactModels = (uiState.settings.knownModels + uiState.settings.defaultModel)
        .filter { it.isNotBlank() }
        .distinct()

    SettingsHeader("模型", "编辑模型列表，并查看每个模型的供应商、能力标签和稳定程度。")
    SettingsField("模型列表", draft.knownModelsText, minLines = 4) { value ->
        onSettingsDraftChanged { it.copy(knownModelsText = value) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsButton(
            if (showModelDetails) "隐藏模型详情" else "显示模型详情",
            selected = showModelDetails,
        ) {
            showModelDetails = !showModelDetails
        }
        SettingsButton("当前 ${compactModels.size} 个模型", selected = false) {}
    }
    if (showModelDetails) {
        compactModels.take(20).forEach { model ->
            val profile = ModelCatalog.profileFor(model)
            val subtitle = buildString {
                append(profile.provider.label)
                append(" • ")
                append(profile.tier.label)
                append(" • ")
                append(profile.status.label)
                append("\n")
                append(profile.capabilitySummary(limit = 5))
                if (profile.tags.isNotEmpty()) {
                    append("\n")
                    append(profile.tags.joinToString(" · "))
                }
                append("\n")
                append(model)
            }
            SettingsInfoRow(ModelCatalog.displayNameFor(model), subtitle)
        }
    } else {
        SettingsInfoRow(
            "模型详情已折叠",
            "下拉选择模型时只显示名称；需要排查供应商、能力标签或稳定程度时再展开这里。",
        )
    }
}

@Composable
private fun PersonalitySettingsPanel(
    draft: SettingsDraft,
    onSettingsDraftChanged: ((SettingsDraft) -> SettingsDraft) -> Unit,
) {
    SettingsHeader("个性化", "设置模型性格、自定义指令和长期使用偏好。")
    SettingsField("模型个性", draft.modelPersonality, minLines = 3) { value ->
        onSettingsDraftChanged { it.copy(modelPersonality = value) }
    }
    SettingsField("自定义指令", draft.customInstructions, minLines = 6) { value ->
        onSettingsDraftChanged { it.copy(customInstructions = value) }
    }
}

@Composable
private fun EnvironmentSettingsPanel(
    context: Context,
    draft: SettingsDraft,
    termuxInstalled: Boolean,
    termuxShell: String,
    onSettingsDraftChanged: ((SettingsDraft) -> SettingsDraft) -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onRequestTermuxRunCommand: () -> Unit,
    clipboard: androidx.compose.ui.platform.ClipboardManager,
) {
    SettingsHeader("环境", "管理 Termux、本地工具链和安卓侧编程权限。")
    SettingsInfoRow(
        if (termuxInstalled) "已检测到 Termux" else "未安装 Termux",
        if (termuxInstalled) "Termux 已可用；授权 RUN_COMMAND 后，AI 可以后台调用 Termux bash。" else "请先安装 Termux，再授权 RUN_COMMAND，并运行一次初始化脚本。",
        accent = if (termuxInstalled) Color(0xFF157D57) else AccentOrange,
    )
    SettingsButtonRow(
        buildList {
            add((if (termuxInstalled) "打开 Termux" else "安装 Termux") to { TermuxInstaller.openOrInstall(context) })
            if (termuxInstalled) add("授权 RUN_COMMAND" to onRequestTermuxRunCommand)
            add("复制初始化脚本" to { clipboard.setText(AnnotatedString(MODERN_TERMUX_BOOTSTRAP)) })
        },
    )
    SettingsField("Shell 路径", draft.shellPath) { value -> onSettingsDraftChanged { it.copy(shellPath = value) } }
    SettingsButtonRow(
        buildList {
            add("使用系统 sh" to { onSettingsDraftChanged { it.copy(shellPath = "/system/bin/sh") } })
            if (termuxInstalled) add("使用 Termux bash" to { onSettingsDraftChanged { it.copy(shellPath = termuxShell) } })
        },
    )
    SettingsHeader("默认打开目标", "决定 AI 和文件工作流优先进入哪里，减少每次重复选择。", compact = true)
    SettingsButtonRow(
        listOf(
            "Terminal" to { onSettingsDraftChanged { it.copy(defaultOpenTarget = "terminal") } },
            "资源工作台" to { onSettingsDraftChanged { it.copy(defaultOpenTarget = "workspace") } },
            "代码空间" to { onSettingsDraftChanged { it.copy(defaultOpenTarget = "editor") } },
            "系统默认应用" to { onSettingsDraftChanged { it.copy(defaultOpenTarget = "default_app") } },
        ),
    )
    SettingsInfoRow(
        "当前默认：${defaultOpenTargetLabel(draft.defaultOpenTarget)}",
        "AI 工具链会优先围绕这个目标组织工作流；终端类任务默认附着到平台内安卓终端。",
    )
    SettingsHeader("集成终端 Shell", "默认把编程、解包、部署命令接入哪个 Shell。", compact = true)
    SettingsButtonRow(
        listOf(
            "Android PTY" to {
                onSettingsDraftChanged {
                    it.copy(integratedShell = "android_pty", shellPath = "/system/bin/sh")
                }
            },
            "Termux Runner" to {
                onSettingsDraftChanged {
                    it.copy(integratedShell = "termux", shellPath = termuxShell)
                }
            },
        ),
    )
    SettingsInfoRow(
        "当前 Shell：${integratedShellLabel(draft.integratedShell)}",
        if (draft.integratedShell == "termux") "适合 Gradle、Node、Python、apktool、jadx、apksigner 等长任务。" else "适合基础 Android shell 命令和文件检查。",
    )
    SettingsButtonRow(
        listOf(
            "全部文件权限" to onRequestAllFilesAccess,
            "使用情况访问" to { openSystemSetup(context, "usage_access") },
            "悬浮窗" to { openSystemSetup(context, "overlay") },
        ),
    )
}

@Composable
private fun DocumentsSettingsPanel() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val documents = remember { HelpDocumentCatalog.documents }
    var selectedDocumentId by rememberSaveable { mutableStateOf(documents.first().id) }
    var exportStatus by rememberSaveable { mutableStateOf("") }
    val document = remember(selectedDocumentId) { HelpDocumentCatalog.documentFor(selectedDocumentId) }

    SettingsHeader("文档", "这里集中放长期教程和操作手册。当前先提供第一篇安卓终端总教程，并支持直接导出到下载目录。")
    if (exportStatus.isNotBlank()) {
        SettingsInfoRow("导出状态", exportStatus, accent = Color(0xFF157D57))
    }
    documents.forEach { item ->
        SettingsSelectionRow(
            title = item.title,
            description = buildString {
                append(item.summary)
                append("\n")
                append(if (item.available) "状态：可阅读、可导出" else "状态：框架已预留，正文待补")
            },
            selected = item.id == selectedDocumentId,
            onClick = { selectedDocumentId = item.id },
        )
    }
    SettingsButtonRow(
        buildList {
            add("复制当前文档" to { clipboard.setText(AnnotatedString(document.body)) })
            if (document.available) {
                add("导出到下载目录" to {
                    scope.launch {
                        exportStatus = HelpDocumentExporter.exportToDownloads(context, document)
                            .getOrElse { it.message ?: "导出失败" }
                    }
                })
            }
        },
    )
    SettingsInfoRow(document.title, document.summary)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        border = androidx.compose.foundation.BorderStroke(
            0.8.dp,
            Brush.verticalGradient(listOf(BorderLight.copy(alpha = 0.55f), BorderLight.copy(alpha = 0.25f))),
        ),
        shadowElevation = 1.dp,
    ) {
        Box(modifier = Modifier.background(Brush.verticalGradient(listOf(AppSurface.copy(alpha = 0.92f), SurfaceHover.copy(alpha = 0.86f))))) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(420.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(document.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(
                if (document.available) "正文预览" else "占位预览",
                style = MaterialTheme.typography.labelMedium,
                color = AppSecondary,
            )
            Text(
                document.body,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
            )
        }
        }
    }
}

@Composable
private fun WorkspaceSettingsPanel(
    uiState: AssistantUiState,
    onPickWorkspace: () -> Unit,
    onPickFileWorkspace: () -> Unit,
    onPickInstalledAppWorkspace: () -> Unit,
    onUseDeviceStorage: () -> Unit,
) {
    SettingsHeader("工作区", "选择文件夹、单文件、APK 或已安装应用作为 AI 的工作上下文。")
    SettingsInfoRow(
        uiState.settings.workspaceName ?: "尚未连接工作区",
        uiState.settings.workspaceUri ?: "请选择一个工作区来源。",
    )
    SettingsButtonRow(
        listOf(
            "选择文件夹" to onPickWorkspace,
            "选择文件 / APK" to onPickFileWorkspace,
            "已安装应用" to onPickInstalledAppWorkspace,
            "使用 /sdcard" to onUseDeviceStorage,
        ),
    )
}

@Composable
private fun ArchiveSettingsPanel(
    uiState: AssistantUiState,
    onArchiveCurrentChat: () -> Unit,
    onRestoreArchivedChat: (String) -> Unit,
    onDeleteArchivedChat: (String) -> Unit,
) {
    SettingsHeader("已归档对话", "把对话移出当前列表，之后可恢复或删除。")
    SettingsButtonRow(listOf("归档当前对话" to onArchiveCurrentChat))
    if (uiState.archivedSessions.isEmpty()) {
        SettingsInfoRow("暂无归档对话", "归档后的对话会显示在这里。")
    } else {
        uiState.archivedSessions.forEach { session ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = Color.Transparent,
                border = androidx.compose.foundation.BorderStroke(
                    0.8.dp,
                    Brush.verticalGradient(listOf(BorderLight.copy(alpha = 0.55f), BorderLight.copy(alpha = 0.25f))),
                ),
                shadowElevation = 1.dp,
            ) {
                Box(modifier = Modifier.background(Brush.verticalGradient(listOf(AppSurface.copy(alpha = 0.90f), SurfaceHover.copy(alpha = 0.82f))))) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(session.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Text("更新于 ${formatSettingsTime(session.updatedAt)}", style = MaterialTheme.typography.bodySmall, color = TextTertiary)
                    SettingsButtonRow(listOf("恢复" to { onRestoreArchivedChat(session.id) }, "删除" to { onDeleteArchivedChat(session.id) }))
                }
                }
            }
        }
    }
}

@Composable
private fun AdvancedSettingsPanel(
    draft: SettingsDraft,
    onSettingsDraftChanged: ((SettingsDraft) -> SettingsDraft) -> Unit,
) {
    SettingsHeader("高级", "直接编辑系统提示词和底层行为指令。")
    SettingsField("系统提示词", draft.systemPrompt, minLines = 10) { value ->
        onSettingsDraftChanged { it.copy(systemPrompt = value) }
    }
}

@Composable
private fun SettingsNavChip(title: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (selected) AccentOrange.copy(alpha = 0.12f) else SurfaceHover,
        border = androidx.compose.foundation.BorderStroke(
            0.8.dp,
            if (selected) Brush.horizontalGradient(listOf(AccentOrange.copy(alpha = 0.45f), AppPrimaryVariant.copy(alpha = 0.25f))) else Brush.verticalGradient(listOf(BorderLight.copy(alpha = 0.55f), BorderLight.copy(alpha = 0.20f))),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = if (selected) AccentOrange else TextSecondary)
            Text(title, style = MaterialTheme.typography.labelLarge, color = if (selected) TextPrimary else TextSecondary)
        }
    }
}

@Composable
private fun SettingsSidebarItem(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) AppPrimary.copy(alpha = 0.08f) else Color.Transparent,
        border = if (selected) androidx.compose.foundation.BorderStroke(
            0.8.dp,
            Brush.horizontalGradient(listOf(AppPrimary.copy(alpha = 0.30f), AppPrimaryVariant.copy(alpha = 0.20f)))
        ) else null,
        shadowElevation = if (selected) 2.dp else 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) AccentOrange else TextSecondary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) TextPrimary else TextSecondary,
            )
        }
    }
}

@Composable
private fun SettingsHeader(title: String, description: String, compact: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 6.dp)) {
        Text(title, style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleLarge, color = TextPrimary)
        Text(description, style = MaterialTheme.typography.bodySmall, color = TextTertiary)
    }
}

@Composable
private fun SettingsField(
    label: String,
    value: String,
    minLines: Int = 1,
    keyboardType: KeyboardType = KeyboardType.Text,
    isPassword: Boolean = false,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        minLines = minLines,
        singleLine = minLines == 1,
        shape = RoundedCornerShape(18.dp),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = if (isPassword) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedBorderColor = BorderLight.copy(alpha = 0.50f),
            focusedBorderColor = AccentOrange.copy(alpha = 0.65f),
            unfocusedContainerColor = SurfaceHover.copy(alpha = 0.82f),
            focusedContainerColor = AppSurface,
            cursorColor = AccentOrange,
        ),
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
    )
}

@Composable
private fun SettingsButtonRow(actions: List<Pair<String, () -> Unit>>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        actions.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (title, action) ->
                    SettingsButton(title, false, Modifier.weight(1f), action)
                }
                if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SettingsButton(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (selected) AccentOrange.copy(alpha = 0.12f) else SurfaceHover,
        border = androidx.compose.foundation.BorderStroke(
            0.8.dp,
            if (selected) Brush.horizontalGradient(listOf(AccentOrange.copy(alpha = 0.45f), AppPrimaryVariant.copy(alpha = 0.25f))) else Brush.verticalGradient(listOf(BorderLight.copy(alpha = 0.55f), BorderLight.copy(alpha = 0.20f))),
        ),
        shadowElevation = if (selected) 4.dp else 1.dp,
    ) {
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp), contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
        }
    }
}

@Composable
private fun SettingsSelectionRow(title: String, description: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) AccentOrange.copy(alpha = 0.10f) else SurfaceHover,
        border = androidx.compose.foundation.BorderStroke(
            0.8.dp,
            if (selected) Brush.horizontalGradient(listOf(AccentOrange.copy(alpha = 0.35f), AppPrimaryVariant.copy(alpha = 0.18f))) else Brush.verticalGradient(listOf(BorderLight.copy(alpha = 0.55f), BorderLight.copy(alpha = 0.20f))),
        ),
        shadowElevation = if (selected) 4.dp else 1.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier.size(10.dp).clip(CircleShape).background(if (selected) AccentOrange else BorderLight),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(description, style = MaterialTheme.typography.bodySmall, color = TextTertiary)
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = GlassSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight.copy(alpha = 0.66f)),
        shadowElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(description, style = MaterialTheme.typography.bodySmall, color = TextTertiary)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun SettingsInfoRow(title: String, subtitle: String, accent: Color = AccentOrange) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = GlassSurface,
        border = androidx.compose.foundation.BorderStroke(
            0.8.dp,
            Brush.verticalGradient(listOf(BorderLight.copy(alpha = 0.55f), BorderLight.copy(alpha = 0.20f))),
        ),
        shadowElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(modifier = Modifier.padding(top = 6.dp).size(8.dp).clip(CircleShape).background(accent))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextTertiary)
            }
        }
    }
}

@Composable
private fun SettingsPreview(accentHex: String, backgroundHex: String, foregroundHex: String) {
    val accent = parseColor(accentHex, AccentOrange)
    val background = parseColor(backgroundHex, AppSurface)
    val foreground = parseColor(foregroundHex, TextPrimary)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        border = androidx.compose.foundation.BorderStroke(
            0.8.dp,
            Brush.verticalGradient(listOf(BorderLight.copy(alpha = 0.55f), BorderLight.copy(alpha = 0.20f))),
        ),
        shadowElevation = 2.dp,
    ) {
        Box(modifier = Modifier.background(background.copy(alpha = 0.85f))) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("实时预览", style = MaterialTheme.typography.titleSmall, color = foreground)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PreviewSwatch("强调色", accent)
                PreviewSwatch("背景", background)
                PreviewSwatch("前景", foreground)
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = blendPreview(background, accent, 0.08f),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("const theme = {", color = foreground)
                    Text("""accent: "$accentHex",""", color = accent)
                    Text("""background: "$backgroundHex",""", color = foreground)
                    Text("""foreground: "$foregroundHex"""", color = foreground)
                    Text("}", color = foreground)
                }
            }
        }
        }
    }
}

@Composable
private fun PreviewSwatch(label: String, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier.width(86.dp).height(32.dp).clip(RoundedCornerShape(10.dp)).background(color).border(1.dp, BorderLight, RoundedCornerShape(10.dp)),
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

private fun parseColor(value: String, fallback: Color): Color =
    runCatching { Color(android.graphics.Color.parseColor(value.trim())) }.getOrDefault(fallback)

private fun blendPreview(from: Color, to: Color, fraction: Float): Color {
    val clamped = fraction.coerceIn(0f, 1f)
    return Color(
        red = from.red + (to.red - from.red) * clamped,
        green = from.green + (to.green - from.green) * clamped,
        blue = from.blue + (to.blue - from.blue) * clamped,
        alpha = from.alpha + (to.alpha - from.alpha) * clamped,
    )
}

private fun accessModeTitle(mode: AccessMode): String = when (mode) {
    AccessMode.PLANNING -> "规划模式"
    AccessMode.READ_ONLY -> "默认模式"
    AccessMode.FULL_ACCESS -> "完全访问权限"
}

private fun accessModeDescription(mode: AccessMode): String = when (mode) {
    AccessMode.PLANNING -> "只读全局思考，输出结构化方案、文档和任务清单。"
    AccessMode.READ_ONLY -> "允许读取和搜索工作区，但不写入文件。"
    AccessMode.FULL_ACCESS -> "允许编辑、调用本地工具和执行更强的智能体动作。"
}

private fun defaultOpenTargetLabel(value: String): String = when (value) {
    "workspace" -> "资源工作台"
    "editor" -> "代码空间"
    "default_app" -> "系统默认应用"
    else -> "Terminal"
}

private fun integratedShellLabel(value: String): String = when (value) {
    "android_pty" -> "Android PTY"
    else -> "Termux Runner"
}

private fun formatSettingsTime(timestamp: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))

private fun openSystemSetup(context: Context, target: String) {
    val packageUri = Uri.parse("package:${context.packageName}")
    val intent = when (target) {
        "usage_access" -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        "overlay" -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri)
        else -> Intent(Settings.ACTION_SETTINGS)
    }
    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
