@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package com.linbo.androidassistant.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedAssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.linbo.editor.LinodxEditor
import com.linbo.androidassistant.ui.theme.AuroraBackground
import com.linbo.androidassistant.ui.theme.AppPrimary
import com.linbo.androidassistant.ui.theme.AppPrimaryVariant
import com.linbo.androidassistant.ui.theme.AppAccentPink
import com.linbo.androidassistant.ui.theme.AppSecondary
import com.linbo.androidassistant.ui.theme.AppDarkOutline
import com.linbo.androidassistant.MainViewModel
import com.linbo.androidassistant.model.AccessMode
import com.linbo.androidassistant.model.AppScreen
import com.linbo.androidassistant.model.AssistantUiState
import com.linbo.androidassistant.model.ConversationSession
import com.linbo.androidassistant.model.InstalledAppEntry
import com.linbo.androidassistant.model.MessageRole
import com.linbo.androidassistant.model.ModelCatalog
import com.linbo.androidassistant.model.ModelTier
import com.linbo.androidassistant.model.SessionTaskState
import com.linbo.androidassistant.model.SessionTodoItem
import com.linbo.androidassistant.model.SettingsDraft
import com.linbo.androidassistant.model.TerminalLineKind
import com.linbo.androidassistant.model.TerminalBackend
import com.linbo.androidassistant.model.TerminalSession
import com.linbo.androidassistant.model.composedSystemPrompt
import com.linbo.androidassistant.model.label
import com.linbo.androidassistant.model.summary
import com.linbo.androidassistant.model.ToolHostStatus
import com.linbo.androidassistant.data.TermuxInstaller
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/* 闂佸啿鍘滈崑鎾绘煃閸忓浜鹃梺鍐插帨閸嬫捇鏌嶉崗澶婁壕闂佸啿鍘滈崑鎾绘煃閸忓浜鹃梺鍐插帨閸嬫捇鏌嶉崗澶婁壕闂佸啿鍘滈崑鎾绘煃閸忓浜鹃梺鍐插帨閸嬫捇鏌嶉崗澶婁壕闂佸啿鍘滈崑鎾绘煃閸忓浜鹃梺鍐插帨閸嬫捇鏌嶉崗澶婁壕 runtime colour tokens 闂佸啿鍘滈崑鎾绘煃閸忓浜鹃梺鍐插帨閸嬫捇鏌嶉崗澶婁壕闂佸啿鍘滈崑鎾绘煃閸忓浜鹃梺鍐插帨閸嬫捇鏌嶉崗澶婁壕闂佸啿鍘滈崑鎾绘煃閸忓浜鹃梺鍐插帨閸嬫捇鏌嶉崗澶婁壕闂佸啿鍘滈崑鎾绘煃閸忓浜鹃梺鍐插帨閸嬫捇鏌嶉崗澶婁壕 */
var AppSurface = Color.White
var AppBackdrop = Color(0xFFF7FCFC)
var GlassSurface = Color(0xF7FFFFFF)
var BorderLight = Color(0xFFE5E5E5)
var SurfaceHover = Color(0xFFF2F8F8)
var UserBubble = Color(0xFFF7F7F8)
var ToolBubble = Color(0xFFF5FCFC)
var AccentOrange = Color(0xFF4AA8A8)
var TextPrimary = Color(0xFF1A1A1A)
var TextSecondary = Color(0xFF6B6B6B)
var TextTertiary = Color(0xFF999999)
var SidebarSurfaceAlpha = 1f

private enum class ComposerPanel {
    ACTIONS,
    PLUGINS,
    MODELS,
    ACCESS,
}

private fun applyColorMode(
    mode: String,
    systemDark: Boolean,
    accentHex: String,
    backgroundHex: String,
    foregroundHex: String,
    contrastLevel: Int,
    translucentSidebar: Boolean,
) {
    val normalizedMode = mode.lowercase()
    val dark = when (normalizedMode) {
        "dark" -> true
        "system" -> systemDark
        else -> false
    }
    val defaultBackground = when (normalizedMode) {
        "dark" -> Color(0xFF101114)
        "white" -> Color.White
        "cyan" -> Color(0xFFEAFBFA)
        "system" -> if (dark) Color(0xFF101114) else Color(0xFFF7F8FB)
        else -> Color(0xFFF7F8FB)
    }
    val defaultForeground = when (normalizedMode) {
        "dark" -> Color(0xFFF4F6FA)
        "white" -> Color(0xFF0F172A)
        "cyan" -> Color(0xFF062D2F)
        "system" -> if (dark) Color(0xFFF4F6FA) else Color(0xFF111827)
        else -> Color(0xFF111827)
    }
    val defaultAccent = when (normalizedMode) {
        "dark" -> Color(0xFF7C8CFF)
        "white" -> Color(0xFF2563EB)
        "cyan" -> Color(0xFF009688)
        else -> Color(0xFF4AA8A8)
    }
    val background = parseColorOrDefault(backgroundHex, defaultBackground)
    val foreground = parseColorOrDefault(foregroundHex, defaultForeground)
    val accent = parseColorOrDefault(accentHex, defaultAccent)
    val contrast = contrastLevel.coerceIn(0, 100) / 100f

    AppSurface = background
    AppBackdrop = blendColor(background, accent, if (dark) 0.05f else 0.035f)
    GlassSurface = blendColor(background, accent, if (dark) 0.03f else 0.012f).copy(alpha = if (dark) 0.85f else 0.98f)
    BorderLight = blendColor(background, foreground, if (dark) 0.12f + contrast * 0.10f else 0.08f + contrast * 0.08f)
    SurfaceHover = blendColor(background, foreground, if (dark) 0.06f + contrast * 0.06f else 0.03f + contrast * 0.05f)
    UserBubble = blendColor(background, foreground, if (dark) 0.08f else 0.06f)
    ToolBubble = blendColor(background, accent, if (dark) 0.06f else 0.04f)
    AccentOrange = accent
    TextPrimary = foreground
    TextSecondary = blendColor(foreground, background, 0.34f)
    TextTertiary = blendColor(foreground, background, 0.54f)
    SidebarSurfaceAlpha = if (translucentSidebar) 0.86f else 1f
}

private fun parseColorOrDefault(value: String, fallback: Color): Color =
    runCatching {
        Color(android.graphics.Color.parseColor(value.trim()))
    }.getOrDefault(fallback)

private fun blendColor(from: Color, to: Color, fraction: Float): Color {
    val clamped = fraction.coerceIn(0f, 1f)
    return Color(
        red = from.red + (to.red - from.red) * clamped,
        green = from.green + (to.green - from.green) * clamped,
        blue = from.blue + (to.blue - from.blue) * clamped,
        alpha = from.alpha + (to.alpha - from.alpha) * clamped,
    )
}

private const val TERMUX_FULL_BOOTSTRAP_SCRIPT = """
export DEBIAN_FRONTEND=noninteractive
export APT_LISTCHANGES_FRONTEND=none
mkdir -p ~/.termux
grep -q '^allow-external-apps=true' ~/.termux/termux.properties 2>/dev/null || echo 'allow-external-apps=true' >> ~/.termux/termux.properties
termux-reload-settings 2>/dev/null || true
termux-setup-storage
apt -o Dpkg::Options::=--force-confold update -y
apt -o Dpkg::Options::=--force-confold upgrade -y
apt -o Dpkg::Options::=--force-confold install -y git openssh ripgrep nano vim tree file jq curl wget python python-pip nodejs-lts clang make cmake ninja openjdk-21 gradle kotlin golang rust ruby php unzip zip android-tools
apt -o Dpkg::Options::=--force-confold install -y aapt apksigner jadx || true
if ! command -v apktool >/dev/null 2>&1; then
  wget -O "${'$'}PREFIX/bin/apktool.jar" "https://github.com/iBotPeaches/Apktool/releases/download/v3.0.1/apktool_3.0.1.jar" || true
  printf '%s\n' '#!/data/data/com.termux/files/usr/bin/sh' 'exec /data/data/com.termux/files/usr/bin/java -jar /data/data/com.termux/files/usr/bin/apktool.jar "${'$'}@"' > "${'$'}PREFIX/bin/apktool"
  chmod 700 "${'$'}PREFIX/bin/apktool" "${'$'}PREFIX/bin/apktool.jar" || true
fi
python -m pip install --upgrade pip setuptools wheel
corepack enable || true
"""

/* 闂佸磭鍎ら崝蹇涘疾閺屻儱鐓涢柟鑸妽濞呮粓鏌嶉悜妯哄闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝?
   Entry
   闂佸磭鍎ら崝蹇涘疾閺屻儱鐓涢柟鑸妽濞呮粓鏌嶉悜妯哄闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝?*/

@Composable
fun AssistantApp(
    viewModel: MainViewModel,
    onPickWorkspace: () -> Unit,
    onPickFileWorkspace: () -> Unit,
    onPickAttachmentFile: () -> Unit,
    onPickAttachmentImage: () -> Unit,
    onUseDeviceStorage: () -> Unit,
    onRequestAllFilesAccess: () -> Unit = {},
    onRequestTermuxRunCommand: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    applyColorMode(
        mode = uiState.settingsDraft.themeMode.ifBlank { uiState.settings.themeMode },
        systemDark = systemDark,
        accentHex = uiState.settingsDraft.accentColor.ifBlank { uiState.settings.accentColor },
        backgroundHex = uiState.settingsDraft.backgroundColor.ifBlank { uiState.settings.backgroundColor },
        foregroundHex = uiState.settingsDraft.foregroundColor.ifBlank { uiState.settings.foregroundColor },
        contrastLevel = uiState.settingsDraft.contrastLevel,
        translucentSidebar = uiState.settingsDraft.translucentSidebar,
    )
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = androidx.compose.material3.rememberDrawerState(
        initialValue = androidx.compose.material3.DrawerValue.Closed,
    )
    val scope = rememberCoroutineScope()

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeSnackbar()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 900.dp

        if (isWide) {
            Scaffold(
                containerColor = AppSurface,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
            ) { innerPadding ->
                Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    SidebarContent(
                        uiState = uiState,
                        onScreenSelected = viewModel::onScreenSelected,
                        onSelectSession = viewModel::selectSession,
                        onCreateSession = viewModel::createNewSession,
                        onArchiveSession = viewModel::archiveSessionById,
                        onDeleteSession = viewModel::deleteSessionById,
                        modifier = Modifier.width(280.dp).fillMaxHeight(),
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(BorderLight),
                    )
                    MainContent(
                        uiState = uiState,
                        onComposerChanged = viewModel::onComposerTextChanged,
                        onSend = viewModel::sendComposerPrompt,
                        onPickWorkspace = onPickWorkspace,
                        onPickFileWorkspace = onPickFileWorkspace,
                        onPickInstalledAppWorkspace = viewModel::showInstalledAppPicker,
                        onPickAttachmentFile = onPickAttachmentFile,
                        onPickAttachmentImage = onPickAttachmentImage,
                        onRemoveAttachment = viewModel::removeComposerAttachment,
                        onEditUserMessage = viewModel::editUserMessage,
                        onRetryUserMessage = viewModel::retryUserMessage,
                        onUseDeviceStorage = onUseDeviceStorage,
                        onRequestAllFilesAccess = onRequestAllFilesAccess,
                        onRequestTermuxRunCommand = onRequestTermuxRunCommand,
                        onSelectModel = viewModel::setDefaultModel,
                        onSelectAccessMode = viewModel::setAccessMode,
                        onRefreshWorkspace = { viewModel.refreshWorkspace() },
                        onOpenDirectory = viewModel::openDirectory,
                        onOpenFile = viewModel::openFile,
                        onOpenApkWorkspace = viewModel::openApkWorkspace,
                        onFilesBack = viewModel::navigateFilesBack,
                        onSelectTerminalSession = viewModel::selectTerminalSession,
                        onCreateTerminalSession = viewModel::createTerminalSession,
                        onSetTerminalBackend = viewModel::setCurrentTerminalBackend,
                        onTerminalInputChanged = viewModel::updateTerminalInput,
                        onSubmitTerminalCommand = viewModel::submitTerminalCommand,
                        onClearTerminal = viewModel::clearCurrentTerminal,
                        onEditorChanged = viewModel::updateEditorContent,
                        onSaveFile = viewModel::saveCurrentFile,
                        onSettingsDraftChanged = viewModel::onSettingsDraftChanged,
                        onSaveSettings = viewModel::saveSettings,
                        onOpenNavigation = {},
                        onOpenEditor = { viewModel.onScreenSelected(AppScreen.EDITOR) },
                        onOpenSettings = { viewModel.onScreenSelected(AppScreen.SETTINGS) },
                        onOpenTerminal = { viewModel.onScreenSelected(AppScreen.TERMINAL) },
                        onUseGeminiPreset = viewModel::useGeminiPreset,
                        onUseYunwuPreset = viewModel::useYunwuPreset,
                        onUseDeepSeekPreset = viewModel::useDeepSeekPreset,
                        onUseMiniMaxPreset = viewModel::useMiniMaxPreset,
                        onTestModelChannel = viewModel::testModelChannel,
                        onArchiveCurrentChat = viewModel::archiveCurrentSession,
                        onRestoreArchivedChat = viewModel::restoreArchivedSession,
                        onDeleteArchivedChat = viewModel::deleteArchivedSession,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = uiState.currentScreen != AppScreen.EDITOR,
                drawerContent = {
                    ModalDrawerSheet(drawerContainerColor = AppSurface) {
                        SidebarContent(
                            uiState = uiState,
                            onScreenSelected = {
                                viewModel.onScreenSelected(it)
                                scope.launch { drawerState.close() }
                            },
                            onSelectSession = {
                                viewModel.selectSession(it)
                                scope.launch { drawerState.close() }
                            },
                            onCreateSession = {
                                viewModel.createNewSession()
                                scope.launch { drawerState.close() }
                            },
                            onArchiveSession = viewModel::archiveSessionById,
                            onDeleteSession = viewModel::deleteSessionById,
                            modifier = Modifier.fillMaxHeight(),
                        )
                    }
                },
            ) {
                Scaffold(
                    containerColor = AppSurface,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        if (uiState.currentScreen != AppScreen.CHAT) {
                            TopAppBar(
                                title = {
                                    Text(
                                        uiState.currentScreen.title,
                                        style = MaterialTheme.typography.titleLarge,
                                    )
                                },
                                navigationIcon = {
                                    if (uiState.currentScreen == AppScreen.EDITOR) {
                                        IconButton(
                                            onClick = { viewModel.onScreenSelected(AppScreen.CHAT) },
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Outlined.ArrowBack,
                                                contentDescription = "退出代码空间",
                                            )
                                        }
                                    } else {
                                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                            Icon(Icons.Outlined.Menu, contentDescription = "打开导航")
                                        }
                                    }
                                },
                                actions = {
                                    if (uiState.currentScreen == AppScreen.EDITOR) {
                                        IconButton(onClick = onPickWorkspace) {
                                            Icon(
                                                Icons.Outlined.FolderOpen,
                                                contentDescription = "切换文件夹",
                                            )
                                        }
                                        IconButton(onClick = { onPickFileWorkspace() }) {
                                            Icon(
                                                Icons.Outlined.Description,
                                                contentDescription = "打开单文件或 APK",
                                            )
                                        }
                                        IconButton(onClick = { viewModel.showInstalledAppPicker() }) {
                                            Icon(
                                                Icons.Outlined.Add,
                                                contentDescription = "选择已安装应用",
                                            )
                                        }
                                    }
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = AppSurface,
                                    scrolledContainerColor = AppSurface,
                                ),
                            )
                        }
                    },
                ) { innerPadding ->
                    MainContent(
                        uiState = uiState,
                        onComposerChanged = viewModel::onComposerTextChanged,
                        onSend = viewModel::sendComposerPrompt,
                        onPickWorkspace = onPickWorkspace,
                        onPickFileWorkspace = onPickFileWorkspace,
                        onPickInstalledAppWorkspace = viewModel::showInstalledAppPicker,
                        onPickAttachmentFile = onPickAttachmentFile,
                        onPickAttachmentImage = onPickAttachmentImage,
                        onRemoveAttachment = viewModel::removeComposerAttachment,
                        onEditUserMessage = viewModel::editUserMessage,
                        onRetryUserMessage = viewModel::retryUserMessage,
                        onUseDeviceStorage = onUseDeviceStorage,
                        onRequestAllFilesAccess = onRequestAllFilesAccess,
                        onRequestTermuxRunCommand = onRequestTermuxRunCommand,
                        onSelectModel = viewModel::setDefaultModel,
                        onSelectAccessMode = viewModel::setAccessMode,
                        onRefreshWorkspace = { viewModel.refreshWorkspace() },
                        onOpenDirectory = viewModel::openDirectory,
                        onOpenFile = viewModel::openFile,
                        onOpenApkWorkspace = viewModel::openApkWorkspace,
                        onFilesBack = viewModel::navigateFilesBack,
                        onSelectTerminalSession = viewModel::selectTerminalSession,
                        onCreateTerminalSession = viewModel::createTerminalSession,
                        onSetTerminalBackend = viewModel::setCurrentTerminalBackend,
                        onTerminalInputChanged = viewModel::updateTerminalInput,
                        onSubmitTerminalCommand = viewModel::submitTerminalCommand,
                        onClearTerminal = viewModel::clearCurrentTerminal,
                        onEditorChanged = viewModel::updateEditorContent,
                        onSaveFile = viewModel::saveCurrentFile,
                        onSettingsDraftChanged = viewModel::onSettingsDraftChanged,
                        onSaveSettings = viewModel::saveSettings,
                        onOpenNavigation = { scope.launch { drawerState.open() } },
                        onOpenEditor = { viewModel.onScreenSelected(AppScreen.EDITOR) },
                        onOpenSettings = { viewModel.onScreenSelected(AppScreen.SETTINGS) },
                        onOpenTerminal = { viewModel.onScreenSelected(AppScreen.TERMINAL) },
                        onUseGeminiPreset = viewModel::useGeminiPreset,
                        onUseYunwuPreset = viewModel::useYunwuPreset,
                        onUseDeepSeekPreset = viewModel::useDeepSeekPreset,
                        onUseMiniMaxPreset = viewModel::useMiniMaxPreset,
                        onTestModelChannel = viewModel::testModelChannel,
                        onArchiveCurrentChat = viewModel::archiveCurrentSession,
                        onRestoreArchivedChat = viewModel::restoreArchivedSession,
                        onDeleteArchivedChat = viewModel::deleteArchivedSession,
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            }
        }

        if (uiState.installedAppPickerVisible) {
            InstalledAppPicker(
                uiState = uiState,
                onDismiss = viewModel::dismissInstalledAppPicker,
                onQueryChanged = viewModel::updateInstalledAppQuery,
                onSelectApp = viewModel::useInstalledAppWorkspace,
            )
    }
}
}

/* 闂佸磭鍎ら崝蹇涘疾閺屻儱鐓涢柟鑸妽濞呮粓鏌嶉悜妯哄闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝?
   Sidebar
   闂佸磭鍎ら崝蹇涘疾閺屻儱鐓涢柟鑸妽濞呮粓鏌嶉悜妯哄闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝?*/

@Composable
private fun SidebarContent(
    uiState: AssistantUiState,
    onScreenSelected: (AppScreen) -> Unit,
    onSelectSession: (String) -> Unit,
    onCreateSession: () -> Unit,
    onArchiveSession: (String) -> Unit = {},
    onDeleteSession: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier, color = AppBackdrop.copy(alpha = SidebarSurfaceAlpha)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 14.dp),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                color = GlassSurface,
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight.copy(alpha = 0.72f)),
                shadowElevation = 10.dp,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(AccentOrange.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(AccentOrange),
                            )
                        }
                        Text(
                            text = "Linodx",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                        )
                    }
                    Text(
                        text = "移动端智能体编程工作区",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextTertiary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onCreateSession),
                shape = RoundedCornerShape(999.dp),
                color = GlassSurface,
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight.copy(alpha = 0.72f)),
                shadowElevation = 4.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = TextSecondary,
                    )
                    Text(
                        text = "新建对话",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            NavItem(
                title = "对话",
                selected = uiState.currentScreen == AppScreen.CHAT,
                icon = Icons.Outlined.ChatBubbleOutline,
                onClick = { onScreenSelected(AppScreen.CHAT) },
            )
            NavItem(
                title = "文件",
                selected = uiState.currentScreen == AppScreen.FILES,
                icon = Icons.Outlined.FolderOpen,
                onClick = { onScreenSelected(AppScreen.FILES) },
            )
            NavItem(
                title = "安卓终端",
                selected = uiState.currentScreen == AppScreen.TERMINAL,
                icon = Icons.Outlined.Code,
                onClick = { onScreenSelected(AppScreen.TERMINAL) },
            )
            NavItem(
                title = "代码空间",
                selected = uiState.currentScreen == AppScreen.EDITOR,
                icon = Icons.Outlined.Code,
                onClick = { onScreenSelected(AppScreen.EDITOR) },
            )
            NavItem(
                title = "设置",
                selected = uiState.currentScreen == AppScreen.SETTINGS,
                icon = Icons.Outlined.Settings,
                onClick = { onScreenSelected(AppScreen.SETTINGS) },
            )

            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "线程",
                style = MaterialTheme.typography.labelLarge,
                color = TextTertiary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(uiState.sessions, key = { it.id }) { session ->
                    SessionRow(
                        session = session,
                        selected = session.id == uiState.currentSessionId,
                        onClick = { onSelectSession(session.id) },
                        onArchive = { onArchiveSession(session.id) },
                        onDelete = { onDeleteSession(session.id) },
                    )
                }
            }
        }
    }
}
@Composable
private fun NavItem(
    title: String,
    selected: Boolean,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) GlassSurface else Color.Transparent,
        border = if (selected) androidx.compose.foundation.BorderStroke(1.dp, BorderLight.copy(alpha = 0.74f)) else null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (selected) AccentOrange else TextSecondary,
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
private fun SessionRow(
    session: ConversationSession,
    selected: Boolean,
    onClick: () -> Unit,
    onArchive: () -> Unit = {},
    onDelete: () -> Unit = {},
) {
    var showContextMenu by remember { mutableStateOf(false) }

    Box {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { showContextMenu = true },
                ),
            shape = RoundedCornerShape(18.dp),
            color = if (selected) GlassSurface else Color.Transparent,
            border = if (selected) androidx.compose.foundation.BorderStroke(1.dp, BorderLight.copy(alpha = 0.72f)) else null,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = session.title.ifBlank { "新建对话" },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                )
                Text(
                    text = session.messages.lastOrNull()?.content?.replace('\n', ' ')?.take(40) ?: "暂无消息",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextTertiary,
                )
            }
        }

        /* ─── 长按弹出菜单：删除 / 归档 ─── */
        DropdownMenu(
            expanded = showContextMenu,
            onDismissRequest = { showContextMenu = false },
        ) {
            DropdownMenuItem(
                text = { Text("归档对话", color = TextPrimary) },
                onClick = {
                    showContextMenu = false
                    onArchive()
                },
                leadingIcon = {
                    Icon(
                        Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = AccentOrange,
                    )
                },
            )
            DropdownMenuItem(
                text = { Text("删除对话", color = Color(0xFFDC3545)) },
                onClick = {
                    showContextMenu = false
                    onDelete()
                },
                leadingIcon = {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = Color(0xFFDC3545),
                    )
                },
            )
        }
    }
}

/* Router */

@Composable
private fun MainContent(
    uiState: AssistantUiState,
    onComposerChanged: (String) -> Unit,
    onSend: () -> Unit,
    onPickWorkspace: () -> Unit,
    onPickFileWorkspace: () -> Unit,
    onPickInstalledAppWorkspace: () -> Unit,
    onPickAttachmentFile: () -> Unit,
    onPickAttachmentImage: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onEditUserMessage: (String) -> Unit,
    onRetryUserMessage: (String) -> Unit,
    onUseDeviceStorage: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onRequestTermuxRunCommand: () -> Unit,
    onSelectModel: (String) -> Unit,
    onSelectAccessMode: (AccessMode) -> Unit,
    onRefreshWorkspace: () -> Unit,
    onOpenDirectory: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onOpenApkWorkspace: (String) -> Unit,
    onFilesBack: () -> Unit,
    onSelectTerminalSession: (String) -> Unit,
    onCreateTerminalSession: () -> Unit,
    onSetTerminalBackend: (TerminalBackend) -> Unit,
    onTerminalInputChanged: (String) -> Unit,
    onSubmitTerminalCommand: (String?) -> Unit,
    onClearTerminal: () -> Unit,
    onEditorChanged: (String) -> Unit,
    onSaveFile: () -> Unit,
    onSettingsDraftChanged: ((SettingsDraft) -> SettingsDraft) -> Unit,
    onSaveSettings: () -> Unit,
    onOpenNavigation: () -> Unit,
    onOpenEditor: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTerminal: () -> Unit,
    onUseGeminiPreset: () -> Unit,
    onUseYunwuPreset: () -> Unit,
    onUseDeepSeekPreset: () -> Unit,
    onUseMiniMaxPreset: () -> Unit,
    onTestModelChannel: () -> Unit,
    onArchiveCurrentChat: () -> Unit,
    onRestoreArchivedChat: (String) -> Unit,
    onDeleteArchivedChat: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    AuroraBackground(modifier = modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = uiState.currentScreen,
            transitionSpec = {
                slideInHorizontally(initialOffsetX = { fullWidth -> fullWidth / 3 }) + fadeIn() togetherWith
                    slideOutHorizontally(targetOffsetX = { fullWidth -> -fullWidth / 4 }) + fadeOut()
            },
            label = "main-screen-switch",
        ) { screen ->
            when (screen) {
                AppScreen.CHAT -> ChatScreen(
                    uiState = uiState,
                    onComposerChanged = onComposerChanged,
                    onSend = onSend,
                    onPickWorkspace = onPickWorkspace,
                    onPickFileWorkspace = onPickFileWorkspace,
                    onPickInstalledAppWorkspace = onPickInstalledAppWorkspace,
                    onPickAttachmentFile = onPickAttachmentFile,
                    onPickAttachmentImage = onPickAttachmentImage,
                    onRemoveAttachment = onRemoveAttachment,
                    onEditUserMessage = onEditUserMessage,
                    onRetryUserMessage = onRetryUserMessage,
                    onUseDeviceStorage = onUseDeviceStorage,
                    onSelectModel = onSelectModel,
                    onSelectAccessMode = onSelectAccessMode,
                    onOpenNavigation = onOpenNavigation,
                    onOpenEditor = onOpenEditor,
                    onOpenSettings = onOpenSettings,
                    onOpenTerminal = onOpenTerminal,
                    onUseGeminiPreset = onUseGeminiPreset,
                    onUseYunwuPreset = onUseYunwuPreset,
                    onUseDeepSeekPreset = onUseDeepSeekPreset,
                    onUseMiniMaxPreset = onUseMiniMaxPreset,
                    onTestModelChannel = onTestModelChannel,
                )

                AppScreen.FILES -> FileManagerScreen(
                    uiState = uiState,
                    onRefreshWorkspace = onRefreshWorkspace,
                    onOpenDirectory = onOpenDirectory,
                    onOpenFile = onOpenFile,
                    onFilesBack = onFilesBack,
                    onExtractApk = onOpenApkWorkspace,
                    onOpenEditor = onOpenEditor,
                )

                AppScreen.TERMINAL -> TerminalScreen(
                    uiState = uiState,
                    onComposerChanged = onComposerChanged,
                    onSend = onSend,
                    onSelectSession = onSelectTerminalSession,
                    onCreateSession = onCreateTerminalSession,
                    onSetBackend = onSetTerminalBackend,
                    onInputChanged = onTerminalInputChanged,
                    onSubmitCommand = onSubmitTerminalCommand,
                    onClear = onClearTerminal,
                    onOpenEditor = onOpenEditor,
                    onRequestTermuxRunCommand = onRequestTermuxRunCommand,
                )

                AppScreen.EDITOR -> ResourceWorkbenchScreen(
                    uiState = uiState,
                    onPickWorkspace = onPickWorkspace,
                    onPickFileWorkspace = onPickFileWorkspace,
                    onPickInstalledAppWorkspace = onPickInstalledAppWorkspace,
                    onUseDeviceStorage = onUseDeviceStorage,
                    onRequestAllFilesAccess = onRequestAllFilesAccess,
                    onRefreshWorkspace = onRefreshWorkspace,
                    onOpenDirectory = onOpenDirectory,
                    onOpenFile = onOpenFile,
                    onBack = onFilesBack,
                    onEditorChanged = onEditorChanged,
                    onSaveFile = onSaveFile,
                )

                AppScreen.SETTINGS -> ModernSettingsScreen(
                    uiState = uiState,
                    onSettingsDraftChanged = onSettingsDraftChanged,
                    onSaveSettings = onSaveSettings,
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
            }
        }
    }
}

/* 闂佸磭鍎ら崝蹇涘疾閺屻儱鐓涢柟鑸妽濞呮粓鏌嶉悜妯哄闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝?
   Chat
   闂佸磭鍎ら崝蹇涘疾閺屻儱鐓涢柟鑸妽濞呮粓鏌嶉悜妯哄闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝抽梺宕囧劋閸斿繘寮查弻銉ョ厸闁硅埇鍔嶅▍婊堟煃閻戞ê濮€闁哄懏鐓￠崺锟犲箛閵婏附鐝?*/

@Composable
private fun ChatScreen(
    uiState: AssistantUiState,
    onComposerChanged: (String) -> Unit,
    onSend: () -> Unit,
    onPickWorkspace: () -> Unit,
    onPickFileWorkspace: () -> Unit,
    onPickInstalledAppWorkspace: () -> Unit,
    onPickAttachmentFile: () -> Unit,
    onPickAttachmentImage: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onEditUserMessage: (String) -> Unit,
    onRetryUserMessage: (String) -> Unit,
    onUseDeviceStorage: () -> Unit,
    onSelectModel: (String) -> Unit,
    onSelectAccessMode: (AccessMode) -> Unit,
    onOpenNavigation: () -> Unit,
    onOpenEditor: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTerminal: () -> Unit,
    onUseGeminiPreset: () -> Unit,
    onUseYunwuPreset: () -> Unit,
    onUseDeepSeekPreset: () -> Unit,
    onUseMiniMaxPreset: () -> Unit,
    onTestModelChannel: () -> Unit,
) {
    val currentSession = uiState.sessions.firstOrNull { it.id == uiState.currentSessionId }
    val currentTerminal = uiState.terminalSessions.firstOrNull { it.id == uiState.currentTerminalSessionId }
    val messages = currentSession?.messages.orEmpty()
    val listState = rememberLazyListState()
    var modelPanelExpanded by remember { mutableStateOf(false) }
    var workbenchExpanded by remember { mutableStateOf(false) }
    var composerPanel by remember { mutableStateOf<ComposerPanel?>(null) }
    var inlineTerminalVisible by remember { mutableStateOf(false) }
    val models = remember(uiState.settings.knownModels, uiState.settings.defaultModel) {
        (uiState.settings.knownModels + uiState.settings.defaultModel)
            .filter { it.isNotBlank() }
            .distinct()
    }

    LaunchedEffect(messages.size, uiState.isSending) {
        val extra = if (uiState.isSending) 1 else 0
        if (messages.isNotEmpty() || uiState.isSending) {
            listState.animateScrollToItem((messages.size + extra - 1).coerceAtLeast(0))
        }
    }
    LaunchedEffect(
        uiState.isSending,
        uiState.activeToolLabel,
        currentTerminal?.running,
        currentTerminal?.lines?.size,
    ) {
        if (
            uiState.isSending ||
            uiState.activeToolLabel.isCommandTool() ||
            currentTerminal?.running == true ||
            currentTerminal?.lines?.isNotEmpty() == true
        ) {
            inlineTerminalVisible = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize(),
    ) {
        ChatTopBar(
            currentModel = ModelCatalog.displayNameFor(uiState.settings.defaultModel).ifBlank { "选择模型" },
            onMenuClick = onOpenNavigation,
            onModelClick = {
                composerPanel = null
                workbenchExpanded = false
                modelPanelExpanded = !modelPanelExpanded
            },
            onWorkbenchClick = {
                composerPanel = null
                modelPanelExpanded = false
                workbenchExpanded = !workbenchExpanded
            },
            workbenchActive = uiState.isSending || uiState.activeToolLabel != null,
            onEditorClick = onOpenEditor,
            onSettingsClick = onOpenSettings,
        )

        AnimatedVisibility(
            visible = workbenchExpanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            AgentWorkbenchPanel(
                uiState = uiState,
                session = currentSession,
                messages = messages,
            )
        }

        AnimatedVisibility(
            visible = modelPanelExpanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            ModelDropdownPanel(
                models = models,
                currentModel = uiState.settings.defaultModel,
                workspaceName = uiState.settings.workspaceName ?: "尚未连接工作区",
                onSelectModel = {
                    modelPanelExpanded = false
                    onSelectModel(it)
                },
                onOpenSettings = {
                    modelPanelExpanded = false
                    onOpenSettings()
                },
                onUseGeminiPreset = {
                    modelPanelExpanded = false
                    onUseGeminiPreset()
                },
                onUseYunwuPreset = {
                    modelPanelExpanded = false
                    onUseYunwuPreset()
                },
                onUseDeepSeekPreset = {
                    modelPanelExpanded = false
                    onUseDeepSeekPreset()
                },
                onUseMiniMaxPreset = {
                    modelPanelExpanded = false
                    onUseMiniMaxPreset()
                },
                onUseDeviceStorage = {
                    modelPanelExpanded = false
                    onUseDeviceStorage()
                },
            )
        }

        AnimatedVisibility(
            visible = inlineTerminalVisible && (
                currentTerminal != null ||
                    uiState.isSending ||
                    uiState.activeToolLabel.isCommandTool()
                ),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            EmbeddedTerminalPanel(
                terminal = currentTerminal,
                isActive = uiState.isSending || currentTerminal?.running == true,
                activeToolLabel = uiState.activeToolLabel,
                activeToolInput = uiState.activeToolInput,
                onClose = { inlineTerminalVisible = false },
                onExpand = onOpenTerminal,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }

        if (messages.isEmpty() && !uiState.isSending) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("在手机上编程", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text(
                        "选择工作区和模型，开始对话。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextTertiary,
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(messages, key = { it.id }) { message ->
                    MessageBubble(
                        message = message,
                        animateReply = message.id == messages.lastOrNull()?.id && !uiState.isSending,
                        onEditUserMessage = onEditUserMessage,
                        onRetryUserMessage = onRetryUserMessage,
                    )
                }
                if (uiState.isSending) {
                    item("sending") {
                        if (uiState.activeToolLabel.isCommandTool()) {
                            ActiveTerminalCard(
                                toolLabel = uiState.activeToolLabel,
                                toolInput = uiState.activeToolInput,
                            )
                        } else {
                            TypingIndicator(toolLabel = uiState.activeToolLabel)
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = composerPanel != null,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
        ) {
            ComposerPanelHost(
                panel = composerPanel,
                uiState = uiState,
                models = models,
                onPickWorkspace = {
                    composerPanel = null
                    onPickWorkspace()
                },
                onPickFileWorkspace = {
                    composerPanel = null
                    onPickFileWorkspace()
                },
                onPickInstalledAppWorkspace = {
                    composerPanel = null
                    onPickInstalledAppWorkspace()
                },
                onPickAttachmentFile = {
                    composerPanel = null
                    onPickAttachmentFile()
                },
                onPickAttachmentImage = {
                    composerPanel = null
                    onPickAttachmentImage()
                },
                onUseDeviceStorage = {
                    composerPanel = null
                    onUseDeviceStorage()
                },
                onSelectModel = {
                    composerPanel = null
                    onSelectModel(it)
                },
                onSelectAccessMode = {
                    composerPanel = null
                    onSelectAccessMode(it)
                },
                onOpenTerminal = {
                    composerPanel = null
                    onOpenTerminal()
                },
                onPluginPrompt = { prompt ->
                    composerPanel = null
                    onComposerChanged(prompt)
                },
            )
        }

        ChatComposer(
            uiState = uiState,
            onComposerChanged = onComposerChanged,
            onSend = {
                composerPanel = null
                onSend()
            },
            onRemoveAttachment = onRemoveAttachment,
            expandedPanel = composerPanel,
            onTogglePanel = { panel ->
                modelPanelExpanded = false
                workbenchExpanded = false
                composerPanel = if (composerPanel == panel) null else panel
            },
        )
    }
}

@Composable
private fun ChatTopBar(
    currentModel: String,
    onMenuClick: () -> Unit,
    onModelClick: () -> Unit,
    onWorkbenchClick: () -> Unit,
    workbenchActive: Boolean,
    onEditorClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onMenuClick, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Outlined.Menu, contentDescription = "打开导航", tint = TextPrimary)
        }

        Surface(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
                .height(44.dp)
                .clip(RoundedCornerShape(22.dp))
                .clickable(onClick = onModelClick),
            shape = RoundedCornerShape(22.dp),
            color = Color.White.copy(alpha = 0.05f),
            border = androidx.compose.foundation.BorderStroke(
                0.8.dp,
                Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.05f)),
                ),
            ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = currentModel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("▾", style = MaterialTheme.typography.bodySmall, color = TextTertiary)
            }
        }

        WorkbenchOrb(active = workbenchActive, onClick = onWorkbenchClick)

        Spacer(modifier = Modifier.width(6.dp))

        IconButton(onClick = onEditorClick, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Outlined.Code, contentDescription = "打开代码空间", tint = TextPrimary)
        }

        Spacer(modifier = Modifier.width(2.dp))

        IconButton(onClick = onSettingsClick, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Outlined.Settings, contentDescription = "打开设置", tint = TextPrimary)
        }
    }
}

@Composable
private fun WorkbenchOrb(
    active: Boolean,
    onClick: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "workbench-orb")
    val offset by transition.animateFloat(
        initialValue = if (active) 3f else 0f,
        targetValue = if (active) -5f else 0f,
        animationSpec = infiniteRepeatable(animation = tween(620), repeatMode = RepeatMode.Reverse),
        label = "workbench-orb-offset",
    )
    Surface(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = AppSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (active) AccentOrange else BorderLight),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .graphicsLayer { translationY = offset }
                    .clip(CircleShape)
                    .background(if (active) AccentOrange else TextTertiary),
            )
        }
    }
}

@Composable
private fun ModelDropdownPanel(
    models: List<String>,
    currentModel: String,
    workspaceName: String,
    onSelectModel: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onUseGeminiPreset: () -> Unit,
    onUseYunwuPreset: () -> Unit,
    onUseDeepSeekPreset: () -> Unit,
    onUseMiniMaxPreset: () -> Unit,
    onUseDeviceStorage: () -> Unit,
) {
    Card(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .heightIn(max = 440.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            Brush.verticalGradient(
                colors = listOf(AppPrimary.copy(alpha = 0.35f), BorderLight.copy(alpha = 0.45f)),
            ),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
    ) {
        Box(
            modifier = Modifier.background(
                Brush.verticalGradient(
                    colors = listOf(
                        AppSurface.copy(alpha = 0.92f),
                        AppBackdrop.copy(alpha = 0.95f),
                    ),
                ),
            ),
        ) {
        Column(
            modifier = Modifier
                .padding(vertical = 6.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            PickerRow(
                title = "打开模型设置",
                subtitle = "接口地址、API 密钥和供应商预设",
                selected = false,
                onClick = onOpenSettings,
            )
            PickerRow(
                title = "云雾 GPT 预设",
                subtitle = "yunwu.ai OpenAI 兼容通道",
                selected = currentModel.startsWith("gpt-") || currentModel.startsWith("claude-"),
                onClick = onUseYunwuPreset,
            )
            PickerRow(
                title = "Gemini 预设",
                subtitle = "Google OpenAI 兼容通道",
                selected = currentModel.startsWith("gemini"),
                onClick = onUseGeminiPreset,
            )
            PickerRow(
                title = "DeepSeek V4 预设",
                subtitle = "DeepSeek V4 Flash/Pro，1M 上下文",
                selected = currentModel.startsWith("deepseek-"),
                onClick = onUseDeepSeekPreset,
            )
            PickerRow(
                title = "MiniMax 预设",
                subtitle = "MiniMax OpenAI 兼容通道，仅文本",
                selected = currentModel.startsWith("MiniMax-") || currentModel.startsWith("codex-MiniMax-"),
                onClick = onUseMiniMaxPreset,
            )
            PickerRow(
                title = "工作区：$workspaceName",
                subtitle = "使用 /sdcard 公共存储",
                selected = workspaceName.contains("/sdcard"),
                onClick = onUseDeviceStorage,
            )
            if (models.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .height(1.dp)
                        .background(BorderLight),
                )
                models.forEach { model ->
                    PickerRow(
                        title = ModelCatalog.displayNameFor(model),
                        subtitle = ModelCatalog.pickerSummary(model),
                        selected = model == currentModel,
                        onClick = { onSelectModel(model) },
                        badge = ModelCatalog.tierFor(model),
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun AgentWorkbenchPanel(
    uiState: AssistantUiState,
    session: ConversationSession?,
    messages: List<com.linbo.androidassistant.model.ConversationMessage>,
) {
    val toolMessages = messages.filter { it.role == MessageRole.TOOL }.takeLast(6)
    val contextUsage = remember(session?.id, messages.size, uiState.settings.defaultModel) {
        estimateContextUsage(
            settings = uiState.settings,
            messages = session?.messages.orEmpty(),
        )
    }
    Card(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .fillMaxWidth()
            .heightIn(max = 280.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            Brush.verticalGradient(
                colors = listOf(AppPrimary.copy(alpha = 0.30f), BorderLight.copy(alpha = 0.35f)),
            ),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
    ) {
        Box(
            modifier = Modifier.background(
                Brush.verticalGradient(
                    colors = listOf(
                        AppSurface.copy(alpha = 0.88f),
                        AppBackdrop.copy(alpha = 0.92f),
                    ),
                ),
            ),
        ) {
        Column(
            modifier = Modifier
                .padding(14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("智能体工作台", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            ContextWindowMeter(contextUsage)
            Text(
                text = uiState.activeToolLabel?.let { "当前工具：$it" }
                    ?: if (uiState.isSending) "正在思考…" else "工具调用与终端输出会显示在这里。",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
            if (uiState.activeToolLabel.isCommandTool()) {
                ActiveTerminalCard(
                    toolLabel = uiState.activeToolLabel,
                    toolInput = uiState.activeToolInput,
                    compact = true,
                )
            }
            session?.taskState?.let { task ->
                TaskStateCard(task = task)
            }
            session?.todos?.takeIf { it.isNotEmpty() }?.let { todos ->
                TodoSnapshotCard(todos = todos)
            }
            if (toolMessages.isEmpty()) {
                Text("暂无智能体活动", style = MaterialTheme.typography.bodySmall, color = TextTertiary)
            } else {
                toolMessages.forEach { tool ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = Color.Transparent,
                        border = androidx.compose.foundation.BorderStroke(
                            0.8.dp,
                            Brush.verticalGradient(
                                colors = listOf(AppDarkOutline.copy(alpha = 0.50f), AppDarkOutline.copy(alpha = 0.25f)),
                            ),
                        ),
                    ) {
                        Box(
                            modifier = Modifier.background(
                                Brush.verticalGradient(
                                    colors = listOf(AppSurface.copy(alpha = 0.92f), SurfaceHover.copy(alpha = 0.84f)),
                                ),
                            ),
                        ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(tool.label ?: "工具", style = MaterialTheme.typography.labelLarge, color = AccentOrange)
                            Text(
                                text = tool.content.take(700),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                ),
                                color = TextSecondary,
                            )
                        }
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun TaskStateCard(task: SessionTaskState) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        border = androidx.compose.foundation.BorderStroke(
            0.8.dp,
            Brush.verticalGradient(
                colors = listOf(AppPrimary.copy(alpha = 0.25f), AppDarkOutline.copy(alpha = 0.30f)),
            ),
        ),
    ) {
        Box(
            modifier = Modifier.background(
                Brush.verticalGradient(
                    colors = listOf(AppSurface.copy(alpha = 0.92f), SurfaceHover.copy(alpha = 0.84f)),
                ),
            ),
        ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("当前任务", style = MaterialTheme.typography.labelLarge, color = AccentOrange)
            Text(task.goal, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(
                "状态：${taskStatusLabel(task)}",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            Text(
                "当前步骤：${task.currentStep}",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            task.nextStep?.takeIf { it.isNotBlank() }?.let { nextStep ->
                Text(
                    "下一步：$nextStep",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
            task.summary?.takeIf { it.isNotBlank() }?.let { summary ->
                Text(summary, style = MaterialTheme.typography.bodySmall, color = TextTertiary)
            }
        }
        }
    }
}

@Composable
private fun TodoSnapshotCard(todos: List<SessionTodoItem>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        border = androidx.compose.foundation.BorderStroke(
            0.8.dp,
            Brush.verticalGradient(
                colors = listOf(AppSecondary.copy(alpha = 0.20f), AppDarkOutline.copy(alpha = 0.30f)),
            ),
        ),
    ) {
        Box(
            modifier = Modifier.background(
                Brush.verticalGradient(
                    colors = listOf(AppSurface.copy(alpha = 0.92f), SurfaceHover.copy(alpha = 0.84f)),
                ),
            ),
        ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("任务清单", style = MaterialTheme.typography.labelLarge, color = AccentOrange)
            todos.take(8).forEach { todo ->
                Text(
                    text = "[${todoStatusLabel(todo)}] ${todo.content}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                todo.note?.takeIf { it.isNotBlank() }?.let { note ->
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextTertiary,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
            if (todos.size > 8) {
                Text(
                    text = "还有 ${todos.size - 8} 项未展开",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextTertiary,
                )
            }
        }
        }
    }
}

@Composable
private fun MessageBubble(
    message: com.linbo.androidassistant.model.ConversationMessage,
    animateReply: Boolean,
    onEditUserMessage: (String) -> Unit,
    onRetryUserMessage: (String) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val isUser = message.role == com.linbo.androidassistant.model.MessageRole.USER
    val isTool = message.role == com.linbo.androidassistant.model.MessageRole.TOOL
    val isAssistant = message.role == MessageRole.ASSISTANT
    val displayContent = remember(message.content) {
        localizeStoredMessageContent(message.content)
    }
    var visibleContent by remember(message.id, message.content) {
        mutableStateOf(if (isAssistant && animateReply) "" else displayContent)
    }

    LaunchedEffect(message.id, displayContent, isAssistant, animateReply) {
        if (!isAssistant || !animateReply) {
            visibleContent = displayContent
            return@LaunchedEffect
        }
        visibleContent = ""
        var index = 0
        while (index < displayContent.length) {
            val step = when {
                displayContent.length > 1600 -> 4
                displayContent.length > 600 -> 2
                else -> 1
            }
            index = (index + step).coerceAtMost(displayContent.length)
            visibleContent = displayContent.take(index)
            delay(
                when {
                    displayContent.length > 1600 -> 10
                    displayContent.length > 600 -> 16
                    else -> 22
                },
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        if (!isUser && !message.label.isNullOrBlank()) {
            Text(
                text = toolDisplayName(message.label),
                style = MaterialTheme.typography.labelMedium,
                color = TextTertiary,
                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
            )
        }

        val bubbleBrush = when {
            isUser -> Brush.linearGradient(
                colors = listOf(
                    AppPrimary.copy(alpha = 0.22f),
                    AppPrimaryVariant.copy(alpha = 0.12f),
                ),
            )
            isTool -> Brush.linearGradient(
                colors = listOf(
                    AppSecondary.copy(alpha = 0.10f),
                    ToolBubble.copy(alpha = 0.92f),
                ),
            )
            else -> Brush.linearGradient(
                colors = listOf(
                    GlassSurface,
                    AppSurface,
                ),
            )
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth(if (isUser) 0.88f else 1f)
                .then(
                    if (!isUser && !isTool) {
                        Modifier.border(
                            width = 0.8.dp,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    AppPrimary.copy(alpha = 0.25f),
                                    AppDarkOutline.copy(alpha = 0.5f),
                                ),
                            ),
                            shape = RoundedCornerShape(
                                topStart = if (isUser) 20.dp else 8.dp,
                                topEnd = if (isUser) 8.dp else 20.dp,
                                bottomStart = 20.dp,
                                bottomEnd = 20.dp,
                            ),
                        )
                    } else Modifier
                ),
            shape = RoundedCornerShape(
                topStart = if (isUser) 20.dp else 8.dp,
                topEnd = if (isUser) 8.dp else 20.dp,
                bottomStart = 20.dp,
                bottomEnd = 20.dp,
            ),
            color = when {
                isUser -> Color.Transparent
                isTool -> Color.Transparent
                else -> Color.Transparent
            },
        ) {
            Box(modifier = Modifier.background(bubbleBrush)) {
                val contentModifier = Modifier.padding(
                    horizontal = if (isUser || isTool) 16.dp else 2.dp,
                    vertical = if (isUser || isTool) 12.dp else 6.dp,
                )
                if (isTool) {
                val toolSummary = remember(message.id, visibleContent) {
                    summarizeToolMessage(message.label, visibleContent)
                }
                val terminalSummary = remember(message.id, visibleContent) {
                    terminalResultFromToolMessage(message.label, visibleContent)
                }
                val termuxInfo = remember(message.id, visibleContent) {
                    termuxInfoFromToolMessage(message.label, visibleContent)
                }
                when {
                    terminalSummary != null -> {
                        Column(modifier = contentModifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            TerminalResultCard(summary = terminalSummary, modifier = Modifier.fillMaxWidth())
                            if (message.label == "setup_termux_coding_environment" && terminalSummary.command.isNotBlank()) {
                                MessageActionPill("复制 Termux 命令") {
                                    clipboard.setText(AnnotatedString(terminalSummary.command))
                                }
                            }
                        }
                    }

                    termuxInfo != null -> {
                        TermuxInfoCard(
                            summary = termuxInfo,
                            modifier = contentModifier,
                            onCopyCommand = {
                                clipboard.setText(AnnotatedString(termuxInfo.command))
                            },
                        )
                    }

                    toolSummary != null -> {
                        ToolEditCard(
                            summary = toolSummary,
                            content = visibleContent,
                            modifier = contentModifier,
                        )
                    }

                    else -> {
                        Text(
                            text = diffAnnotatedText(visibleContent),
                            modifier = contentModifier,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            ),
                            color = TextPrimary,
                        )
                    }
                }
            } else {
                Text(
                    text = visibleContent,
                    modifier = contentModifier,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary,
                )
            }
            }
        }

        if (isUser && message.attachments.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                message.attachments.forEach { attachment ->
                    Text(
                        text = "附件：${attachment.name}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextTertiary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceHover)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }

        if (isUser) {
            MessageActionBar(
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .padding(top = 6.dp),
                onCopy = { clipboard.setText(AnnotatedString(message.content)) },
                onEdit = { onEditUserMessage(message.id) },
                onRetry = { onRetryUserMessage(message.id) },
            )
        } else if (isAssistant && message.content.isNotBlank()) {
            MessageActionBar(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, top = 4.dp),
                onCopy = { clipboard.setText(AnnotatedString(message.content)) },
            )
        }
    }
}

private data class ToolEditSummary(
    val action: String,
    val fileName: String,
    val additions: Int,
    val deletions: Int,
)

private fun summarizeToolMessage(label: String?, content: String): ToolEditSummary? {
    val normalized = label.orEmpty()
    if (normalized != "apply_patch" && normalized != "write_file" && normalized != "multiedit") return null
    val path = Regex("\\\"path\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"").find(content)?.groupValues?.getOrNull(1)
        ?: Regex("(?i)(?:Patch|Write|Read|Search)\\s+([^\\s]+)").find(content)?.groupValues?.getOrNull(1)
        ?: "文件"
    val fileName = path.substringAfterLast('/').substringAfterLast('\\').ifBlank { path }
    val additions = content.lineSequence().count { it.startsWith("+") && !it.startsWith("+++") }
    val deletions = content.lineSequence().count { it.startsWith("-") && !it.startsWith("---") }
    return ToolEditSummary(
        action = when (normalized) {
            "write_file" -> "已写入"
            "multiedit" -> "批量更新"
            else -> "已更新"
        },
        fileName = fileName,
        additions = additions,
        deletions = deletions,
    )
}

private fun taskStatusLabel(task: SessionTaskState): String =
    when (task.status.name) {
        "PLANNED" -> "已规划"
        "BLOCKED" -> "阻塞中"
        "COMPLETED" -> "已完成"
        else -> "进行中"
    }

private fun todoStatusLabel(todo: SessionTodoItem): String =
    when (todo.status.name) {
        "PENDING" -> "待办"
        "BLOCKED" -> "阻塞"
        "COMPLETED" -> "完成"
        else -> "进行中"
    }

private val TerminalJson = Json { ignoreUnknownKeys = true }

private data class TerminalSummary(
    val title: String,
    val command: String,
    val workdir: String,
    val stdout: String,
    val stderr: String,
    val exitCode: Int?,
    val ok: Boolean?,
    val running: Boolean,
)

private data class TermuxInfoSummary(
    val title: String,
    val status: String,
    val installed: Boolean?,
    val runCommandReachable: Boolean?,
    val activated: Boolean?,
    val message: String,
    val nextStep: String,
    val command: String,
    val missingTools: List<String>,
)

private fun String?.isCommandTool(): Boolean =
    this == "run_shell" ||
        this == "run_termux_command" ||
        this == "run_root_command" ||
        this == "setup_termux_coding_environment" ||
        this == "unpack_apk" ||
        this == "analyze_dex" ||
        this == "analyze_native_lib" ||
        this == "inspect_apk_signature" ||
        this == "frida_inject" ||
        this == "frida_run_script" ||
        this == "install_frida_server" ||
        this == "diff_apk"

private fun terminalTitle(label: String?): String =
    when (label) {
        "run_termux_command" -> "Termux"
        "setup_termux_coding_environment" -> "Termux 配置"
        "unpack_apk" -> "APK 解包"
        "run_root_command" -> "Root"
        "analyze_dex" -> "DEX 分析"
        "analyze_native_lib" -> "SO 分析"
        "inspect_apk_signature" -> "签名检查"
        "frida_inject" -> "Frida"
        "frida_run_script" -> "Frida 脚本"
        "install_frida_server" -> "Frida 安装"
        "diff_apk" -> "APK 对比"
        else -> "Shell"
    }

private fun toolDisplayName(label: String?): String =
    when (label) {
        "task" -> "任务状态"
        "todo_write" -> "任务清单"
        "list_files" -> "列出文件"
        "read_file" -> "读取文件"
        "search_text" -> "搜索文本"
        "multiedit" -> "批量编辑"
        "apply_patch" -> "编辑文件"
        "write_file" -> "写入文件"
        "run_shell" -> "运行 Shell"
        "run_termux_command" -> "运行 Termux"
        "setup_termux_coding_environment" -> "配置 Termux"
        "inspect_android_environment" -> "检测安卓环境"
        "inspect_termux_environment" -> "检测 Termux 环境"
        "inspect_no_root_capabilities" -> "检测无 Root 能力"
        "inspect_root_access" -> "检测 Root"
        "open_environment_setup" -> "打开环境设置"
        "open_no_root_setup" -> "打开权限设置"
        "get_termux_bootstrap_script" -> "生成 Termux 初始化脚本"
        "configure_root_access" -> "配置 Root"
        "run_root_command" -> "运行 Root 命令"
        "unpack_apk" -> "解包 APK"
        "extract_archive" -> "解压归档"
        "browse_apk_contents" -> "浏览 APK"
        "probe_coding_tools" -> "检测工具"
        "install_coding_tools" -> "安装工具"
        "file_manager_navigate" -> "文件浏览"
        "run_background_task" -> "后台任务"
        "analyze_dex" -> "DEX 分析"
        "analyze_native_lib" -> "SO 分析"
        "inspect_apk_signature" -> "签名检查"
        "frida_inject" -> "Frida 注入"
        "frida_run_script" -> "Frida 脚本"
        "xposed_hook_script" -> "Xposed Hook"
        "generate_hook_script" -> "生成 Hook 脚本"
        "bypass_ssl_pinning" -> "SSL 绕过"
        "capture_network" -> "网络抓包"
        "bypass_root_detection" -> "Root 绕过"
        "bypass_vpn_detection" -> "VPN 绕过"
        "hook_crypto" -> "加密 Hook"
        "diff_apk" -> "APK 对比"
        "install_frida_server" -> "安装 Frida"
        "setup_xposed_module" -> "配置 Xposed"
        else -> label.orEmpty()
    }

private fun localizeStoredMessageContent(content: String): String =
    content
        .replace(
            "Tool-call limit reached. Please narrow the task and try again.",
            "工具调用轮次已达到上限。请把任务范围缩小一点后重试。",
        )
        .replace("Request failed:", "请求失败：")
        .replace("Model request failed", "模型请求失败")
        .replace("Model network request failed", "模型网络请求失败")
        .replace("Model service returned no message", "模型服务没有返回消息")

private fun terminalResultFromToolMessage(label: String?, content: String): TerminalSummary? {
    if (!label.isCommandTool()) return null
    val jsonStart = content.indexOf('{').takeIf { it >= 0 } ?: return null
    val jsonText = content.substring(jsonStart)
    val payload = runCatching { TerminalJson.parseToJsonElement(jsonText).jsonObject }.getOrNull()
        ?: return TerminalSummary(
            title = terminalTitle(label),
            command = "",
            workdir = "",
            stdout = content,
            stderr = "",
            exitCode = null,
            ok = null,
            running = false,
        )
    return TerminalSummary(
        title = terminalTitle(label),
        command = payload["command"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        workdir = payload["workdir"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        stdout = payload["stdout"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        stderr = payload["stderr"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        exitCode = payload["exitCode"]?.jsonPrimitive?.intOrNull,
        ok = payload["ok"]?.jsonPrimitive?.booleanOrNull,
        running = false,
    )
}

private fun termuxInfoFromToolMessage(label: String?, content: String): TermuxInfoSummary? {
    if (label !in setOf("inspect_termux_environment", "open_environment_setup", "get_termux_bootstrap_script")) {
        return null
    }
    val jsonStart = content.indexOf('{').takeIf { it >= 0 } ?: return null
    val payload = runCatching { TerminalJson.parseToJsonElement(content.substring(jsonStart)).jsonObject }.getOrNull()
        ?: return null

    if (label == "open_environment_setup" && payload["targetId"]?.jsonPrimitive?.contentOrNull != "termux") {
        return null
    }

    val installed = payload["installed"]?.jsonPrimitive?.booleanOrNull
    val runCommandReachable = payload["runCommandReachable"]?.jsonPrimitive?.booleanOrNull
    val activated = payload["activated"]?.jsonPrimitive?.booleanOrNull
    val missingTools = payload["missingTools"]
        ?.let { element -> runCatching { element.jsonArray.mapNotNull { item -> item.jsonPrimitive.contentOrNull } }.getOrNull() }
        .orEmpty()
    val command = payload["script"]?.jsonPrimitive?.contentOrNull.orEmpty()
    val message = payload["message"]?.jsonPrimitive?.contentOrNull.orEmpty()
    val nextStep = payload["nextStep"]?.jsonPrimitive?.contentOrNull.orEmpty()

    return TermuxInfoSummary(
        title = when (label) {
            "get_termux_bootstrap_script" -> "Termux 初始化脚本"
            "open_environment_setup" -> "Termux 已打开"
            else -> "Termux 环境"
        },
        status = when {
            activated == true -> "已激活"
            runCommandReachable == true -> "可调用，工具未齐"
            installed == true -> "需要授权/配置"
            installed == false -> "未安装"
            label == "open_environment_setup" -> "已打开入口"
            else -> "需要配置"
        },
        installed = installed,
        runCommandReachable = runCommandReachable,
        activated = activated,
        message = message.ifBlank {
            if (label == "open_environment_setup") {
                "已打开 Termux。注意：打开 Termux 不等于 RUN_COMMAND 已经激活。"
            } else {
                ""
            }
        },
        nextStep = nextStep.ifBlank {
            if (label == "open_environment_setup") {
                "请在 Termux 中运行初始化命令，确认 allow-external-apps=true，然后回到 Linodx 重试。"
            } else {
                ""
            }
        },
        command = command,
        missingTools = missingTools,
    )
}

private fun terminalInputFromToolStart(label: String?, arguments: String?): TerminalSummary {
    val payload = arguments
        ?.let { runCatching { TerminalJson.parseToJsonElement(it).jsonObject }.getOrNull() }
    val profile = payload?.get("profile")?.jsonPrimitive?.contentOrNull
    val command = when (label) {
        "setup_termux_coding_environment" -> "准备 Termux 编程环境${profile?.let { "：$it" }.orEmpty()}"
        "unpack_apk" -> {
            val apkPath = payload?.get("apk_path")?.jsonPrimitive?.contentOrNull
                ?: payload?.get("apkPath")?.jsonPrimitive?.contentOrNull
                ?: "APK"
            val outputDir = payload?.get("output_dir")?.jsonPrimitive?.contentOrNull
                ?: payload?.get("outputDir")?.jsonPrimitive?.contentOrNull
            buildString {
                append("解包 APK：")
                append(apkPath)
                if (!outputDir.isNullOrBlank()) {
                    append("\nOutput: ")
                    append(outputDir)
                }
            }
        }
        else -> payload?.get("command")?.jsonPrimitive?.contentOrNull.orEmpty()
    }
    return TerminalSummary(
        title = terminalTitle(label),
        command = command,
        workdir = payload?.get("workdir")?.jsonPrimitive?.contentOrNull.orEmpty(),
        stdout = "命令已提交；Linodx 会同步刷新输出。如果这是 Termux 任务，也会切到可见会话。",
        stderr = "",
        exitCode = null,
        ok = null,
        running = true,
    )
}

@Composable
private fun ActiveTerminalCard(
    toolLabel: String?,
    toolInput: String?,
    compact: Boolean = false,
) {
    TerminalCard(
        summary = terminalInputFromToolStart(toolLabel, toolInput),
        modifier = Modifier.fillMaxWidth(),
        compact = compact,
    )
}

@Composable
private fun TermuxInfoCard(
    summary: TermuxInfoSummary,
    modifier: Modifier,
    onCopyCommand: () -> Unit,
) {
    val statusColor = when {
        summary.activated == true -> Color(0xFF15803D)
        summary.runCommandReachable == true -> AccentOrange
        summary.installed == false -> Color(0xFFB42318)
        else -> AccentOrange
    }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(statusColor),
            )
            Text(summary.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(summary.status, style = MaterialTheme.typography.labelLarge, color = statusColor)
        }
        if (summary.message.isNotBlank()) {
            Text(summary.message, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        if (summary.nextStep.isNotBlank()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = SurfaceHover,
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
            ) {
                Text(
                    text = "下一步：${summary.nextStep}",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                )
            }
        }
        if (summary.missingTools.isNotEmpty()) {
            Text(
                text = "缺失工具：${summary.missingTools.take(12).joinToString(", ")}",
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary,
            )
        }
        if (summary.command.isNotBlank()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = Color.Black.copy(alpha = 0.03f),
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("粘贴到 Termux", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    Text(
                        text = summary.command.lineSequence().take(18).joinToString("\n"),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        ),
                        color = TextPrimary,
                    )
                }
            }
            MessageActionPill("复制 Termux 命令", onCopyCommand)
        }
    }
}

@Composable
private fun TerminalResultCard(
    summary: TerminalSummary,
    modifier: Modifier,
) {
    TerminalCard(summary = summary, modifier = modifier)
}

@Composable
private fun TerminalCard(
    summary: TerminalSummary,
    modifier: Modifier,
    compact: Boolean = false,
) {
    val transition = rememberInfiniteTransition(label = "terminal-running")
    val runningOffset by transition.animateFloat(
        initialValue = if (summary.running) 4f else 0f,
        targetValue = if (summary.running) -9f else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 620),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "terminal-running-dot",
    )
    val runningScale by transition.animateFloat(
        initialValue = if (summary.running) 0.88f else 1f,
        targetValue = if (summary.running) 1.12f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 620),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "terminal-running-scale",
    )
    val headerColor = when {
        summary.running -> AccentOrange
        summary.ok == true -> Color(0xFF15803D)
        summary.ok == false -> Color(0xFFB42318)
        else -> TextSecondary
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = SurfaceHover,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = if (compact) 10.dp else 14.dp,
                vertical = if (compact) 9.dp else 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .graphicsLayer {
                            translationY = runningOffset
                            scaleX = runningScale
                            scaleY = runningScale
                        }
                        .clip(CircleShape)
                        .background(headerColor),
                )
                Text(
                    text = if (summary.running) "正在运行命令" else "命令执行结果",
                    style = MaterialTheme.typography.labelLarge,
                    color = headerColor,
                )
                Text(
                    text = summary.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary,
                )
                if (summary.exitCode != null) {
                    Text(
                        text = "exit ${summary.exitCode}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary,
                    )
                }
            }
            if (summary.running && (summary.title == "Termux" || summary.title == "APK 解包")) {
                Text(
                    text = "Linodx 接管的 Termux 会话，输出实时刷新到这里。",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextTertiary,
                )
            }
            if (summary.workdir.isNotBlank()) {
                Text(
                    text = summary.workdir,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary,
                )
            }
            TerminalLine("\$ ${summary.command.ifBlank { "等待命令参数..." }}", dim = false)
            val outputLines = buildList {
                if (summary.stdout.isNotBlank()) addAll(summary.stdout.lineSequence().take(if (compact) 8 else 80))
                if (summary.stderr.isNotBlank()) {
                    add("--- stderr ---")
                    addAll(summary.stderr.lineSequence().take(if (compact) 6 else 60))
                }
            }
            outputLines.take(if (compact) 10 else 120).forEach { line ->
                TerminalLine(line, dim = line.isBlank())
            }
        }
    }
}

@Composable
private fun TerminalLine(text: String, dim: Boolean) {
    Text(
        text = if (text.isBlank()) " " else "› $text",
        style = MaterialTheme.typography.bodySmall.copy(
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
        ),
        color = if (dim) TextTertiary else TextSecondary,
    )
}

@Composable
private fun ToolEditCard(
    summary: ToolEditSummary,
    content: String,
    modifier: Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "${summary.action} ${summary.fileName}",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
            )
            if (summary.additions > 0 || summary.deletions > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("+${summary.additions}", style = MaterialTheme.typography.labelLarge, color = Color(0xFF128A3A))
                    Text("-${summary.deletions}", style = MaterialTheme.typography.labelLarge, color = Color(0xFFB42318))
                }
            }
        }
        Text(
            text = diffAnnotatedText(content),
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            ),
            color = TextPrimary,
        )
    }
}
@Composable
private fun MessageActionBar(
    modifier: Modifier,
    onCopy: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MessageIconAction(
            icon = Icons.Outlined.ContentCopy,
            contentDescription = "复制消息",
            onClick = onCopy,
        )
        if (onEdit != null) {
            MessageIconAction(
                icon = Icons.Outlined.Edit,
                contentDescription = "编辑消息",
                onClick = onEdit,
            )
        }
        if (onRetry != null) {
            MessageIconAction(
                icon = Icons.Outlined.Refresh,
                contentDescription = "重试消息",
                onClick = onRetry,
            )
        }
    }
}

@Composable
private fun MessageIconAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(16.dp),
            tint = TextSecondary,
        )
    }
}

@Composable
private fun MessageActionPill(text: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = SurfaceHover,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
            )
        }
    }
}

/* 闂佸啿鍘滈崑鎾绘煃閸忓浜?Typing / tool indicator 闂佸啿鍘滈崑鎾绘煃閸忓浜?*/

@Composable
private fun TypingIndicator(toolLabel: String?) {
    val transition = rememberInfiniteTransition(label = "agent-thinking")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "thinking-orbit",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "thinking-pulse",
    )
    val jump by transition.animateFloat(
        initialValue = 0f,
        targetValue = -8f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 380, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "thinking-jump",
    )

    Column(
        modifier = Modifier
            .padding(start = 16.dp, top = 10.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            modifier = Modifier.size(72.dp),
            shape = CircleShape,
            color = GlassSurface,
            border = androidx.compose.foundation.BorderStroke(
                1.2.dp,
                Brush.sweepGradient(
                    listOf(AppSecondary, AppPrimary, AppAccentPink, AppSecondary),
                ),
            ),
            shadowElevation = 6.dp,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationZ = rotation
                        scaleX = pulse
                        scaleY = pulse
                    },
            ) {
                ThinkingDot(AppSecondary, Modifier.align(Alignment.TopCenter).graphicsLayer { translationY = jump })
                ThinkingDot(AppPrimary, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 10.dp))
                ThinkingDot(AppAccentPink, Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 10.dp))
            }
        }
        Text(
            text = toolLabel?.let { "调用 $it" } ?: "思考中",
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
        )
    }
}

private data class ContextUsage(
    val usedTokens: Int,
    val maxTokens: Int,
    val percent: Float,
    val label: String,
)

private fun estimateContextUsage(
    settings: com.linbo.androidassistant.model.AssistantSettings,
    messages: List<com.linbo.androidassistant.model.ConversationMessage>,
): ContextUsage {
    val chars = settings.composedSystemPrompt().length + messages.sumOf { message ->
        message.content.length +
            message.attachments.sumOf { attachment ->
                (attachment.textPreview?.length ?: 0) + attachment.name.length + (attachment.mimeType?.length ?: 0)
            }
    }
    val used = (chars / 3.2f).toInt().coerceAtLeast(messages.size * 8)
    val max = estimateModelContextWindow(settings.defaultModel)
    val percent = (used.toFloat() / max.toFloat()).coerceIn(0f, 1f)
    val label = "${used / 1000}k / ${max / 1000}k"
    return ContextUsage(used, max, percent, label)
}

private fun estimateModelContextWindow(model: String): Int {
    val id = model.lowercase()
    return when {
        "gemini-3.1" in id -> 1_000_000
        "deepseek-v4" in id -> 1_000_000
        "glm-4.5" in id -> 128_000
        "minimax" in id -> 200_000
        "claude" in id -> 200_000
        "gpt" in id -> 128_000
        else -> 128_000
    }
}

@Composable
private fun ContextWindowMeter(usage: ContextUsage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(54.dp)) {
            androidx.compose.material3.CircularProgressIndicator(
                progress = { usage.percent },
                modifier = Modifier.fillMaxSize(),
                strokeWidth = 5.dp,
                color = when {
                    usage.percent >= 0.85f -> Color(0xFFD97706)
                    usage.percent >= 0.65f -> AccentOrange
                    else -> AppSecondary
                },
                trackColor = BorderLight.copy(alpha = 0.45f),
            )
            Text(
                text = "${(usage.percent * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("上下文窗口 ${usage.label}", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            Text(
                if (usage.percent >= 0.75f) {
                    "接近上限时会优先发送最近 20 轮、任务状态和工作区摘要，保留本地完整记忆。"
                } else {
                    "本地保留完整对话；模型请求侧使用最近 20 轮和任务摘要控制稳定性。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary,
            )
        }
    }
}

@Composable
private fun ThinkingDot(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(13.dp)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.85f), color),
                ),
            ),
    )
}

@Composable
private fun ComposerPanelHost(
    panel: ComposerPanel?,
    uiState: AssistantUiState,
    models: List<String>,
    onPickWorkspace: () -> Unit,
    onPickFileWorkspace: () -> Unit,
    onPickInstalledAppWorkspace: () -> Unit,
    onPickAttachmentFile: () -> Unit,
    onPickAttachmentImage: () -> Unit,
    onUseDeviceStorage: () -> Unit,
    onSelectModel: (String) -> Unit,
    onSelectAccessMode: (AccessMode) -> Unit,
    onOpenTerminal: () -> Unit,
    onPluginPrompt: (String) -> Unit,
) {
    val context = LocalContext.current
    val supportsImages = remember(uiState.settings.defaultModel) {
        ModelCatalog.supportsImages(uiState.settings.defaultModel)
    }
    if (panel == null) return

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .heightIn(max = 200.dp),
        shape = RoundedCornerShape(18.dp),
        color = SurfaceHover,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
    ) {
        Column(
            modifier = Modifier
                .padding(vertical = 4.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            when (panel) {
                ComposerPanel.ACTIONS -> {
                    PickerRow(
                        title = "上传图片",
                        subtitle = if (supportsImages) {
                            "添加图片，让支持视觉的模型检查截图或界面。"
                        } else {
                            "当前模型不支持图片理解。"
                        },
                        selected = false,
                        onClick = onPickAttachmentImage,
                        enabled = supportsImages,
                    )
                    PickerRow(
                        title = "上传文件",
                        subtitle = "添加文本文件或 APK，让 Linodx 检查或解包。",
                        selected = false,
                        onClick = onPickAttachmentFile,
                    )
                    PickerRow(
                        title = "连接文件夹工作区",
                        subtitle = "授权一个目录，智能体就能在里面搜索、读取和编辑文件。",
                        selected = false,
                        onClick = onPickWorkspace,
                    )
                    PickerRow(
                        title = "选择文件或 APK",
                        subtitle = "把单个文件或 APK 作为当前工作区根。",
                        selected = false,
                        onClick = onPickFileWorkspace,
                    )
                    PickerRow(
                        title = "已安装应用",
                        subtitle = "选择已安装应用，并把它的 APK 接入工作区流程。",
                        selected = false,
                        onClick = onPickInstalledAppWorkspace,
                    )
                    PickerRow(
                        title = "Termux 环境",
                        subtitle = "打开或安装 Termux，并准备本地编程工具链。",
                        selected = false,
                        onClick = { TermuxInstaller.openOrInstall(context) },
                    )
                    PickerRow(
                        title = "使用 /sdcard",
                        subtitle = "快速把公共存储连接为工作区。",
                        selected = uiState.settings.workspaceUri == "file:///sdcard",
                        onClick = onUseDeviceStorage,
                    )
                    PickerRow(
                        title = "Agent Console",
                        subtitle = "进入终端环境，直接下达编程任务，AI 自动执行命令。",
                        selected = false,
                        onClick = onOpenTerminal,
                    )
                }

                ComposerPanel.MODELS -> {
                    models.forEach { model ->
                        PickerRow(
                            title = ModelCatalog.displayNameFor(model),
                            subtitle = ModelCatalog.pickerSummary(model),
                            selected = model == uiState.settings.defaultModel,
                            onClick = { onSelectModel(model) },
                            badge = ModelCatalog.tierFor(model),
                        )
                    }
                }

                ComposerPanel.PLUGINS -> {
                    PickerRow(
                        title = "手机鼠标 / 触屏控制",
                        subtitle = "打开无障碍授权入口；授权后 Agent 可调用 scan_device_ui / tap_device_screen / swipe_device_screen。",
                        selected = false,
                        onClick = { openNoRootSetupPage(context, "accessibility") },
                    )
                    PickerRow(
                        title = "扫描手机与工作区",
                        subtitle = "生成一次设备、权限、文件、终端、工具链状态扫描任务。",
                        selected = false,
                        onClick = {
                            onPluginPrompt("使用 inspect_android_environment、inspect_termux_environment、probe_coding_tools 和 scan_device_ui 扫描当前手机端 Agent 环境：检查权限、工作区、终端、Termux、已安装应用、APK/前端/Gradle 工具链，并列出可直接执行的下一步。")
                        },
                    )
                    PickerRow(
                        title = "前端预览 / 浏览器打开",
                        subtitle = "查找 html/svg/css/js 入口，优先用内置预览，必要时给出浏览器打开方案。",
                        selected = false,
                        onClick = {
                            onPluginPrompt("在当前工作区查找可预览的前端入口（html/svg/css/js）；如果用户需要浏览器地址，就调用 deploy_frontend_project 启动本地服务并返回 URL。")
                        },
                    )
                    PickerRow(
                        title = "部署网页 / 本地服务",
                        subtitle = "用 Termux 启动静态站点或 Node/Python 服务，并把地址同步到终端。",
                        selected = false,
                        onClick = {
                            onPluginPrompt("把当前前端项目部署到手机本地：优先调用 deploy_frontend_project，把 html/svg/css/js 所在目录启动为本地 Web 服务，并给出可打开的预览地址。")
                        },
                    )
                    PickerRow(
                        title = "部署 APK / 签名安装",
                        subtitle = "检查 Android/APK 工程，构建、签名并准备安装包。",
                        selected = false,
                        onClick = {
                            onPluginPrompt("检查当前 Android 或 APK 工程，优先调用 deploy_apk_project；如果是反编译工程则 rebuild/sign，如果是 Gradle 工程则 assembleDebug，最后输出可安装 APK 路径。")
                        },
                    )
                    PickerRow(
                        title = "集成终端",
                        subtitle = "切到平台内安卓终端，让 Agent 默认把命令附着到当前会话。",
                        selected = false,
                        onClick = onOpenTerminal,
                    )
                }

                ComposerPanel.ACCESS -> {
                    AccessMode.entries.forEach { mode ->
                        PickerRow(
                            title = accessModeDisplay(mode),
                            subtitle = accessModeDescription(mode),
                            selected = mode == uiState.settings.accessMode,
                            onClick = { onSelectAccessMode(mode) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatComposer(
    uiState: AssistantUiState,
    onComposerChanged: (String) -> Unit,
    onSend: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    expandedPanel: ComposerPanel?,
    onTogglePanel: (ComposerPanel) -> Unit,
) {
    val canSend = !uiState.isSending && (uiState.composerText.isNotBlank() || uiState.composerAttachments.isNotEmpty())

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(),
            shape = RoundedCornerShape(20.dp),
            color = Color.Transparent,
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                Brush.verticalGradient(
                    colors = listOf(AppPrimary.copy(alpha = 0.30f), AppDarkOutline.copy(alpha = 0.55f)),
                ),
            ),
        ) {
            Box(
                modifier = Modifier.background(
                    Brush.verticalGradient(
                        colors = listOf(AppSurface, SurfaceHover),
                    ),
                ),
            ) {
            Column(modifier = Modifier.padding(8.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    value = uiState.composerText,
                    onValueChange = onComposerChanged,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp, max = 120.dp),
                    placeholder = {
                        Text(
                            "Ask anything, @ to mention, / for workflows",
                            color = TextTertiary,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    },
                    minLines = 1,
                    maxLines = 5,
                    shape = RoundedCornerShape(12.dp),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = Color.Transparent,
                        focusedBorderColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedContainerColor = Color.Transparent,
                        cursorColor = TextPrimary,
                    ),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextPrimary),
                )

                if (uiState.composerAttachments.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        uiState.composerAttachments.forEach { attachment ->
                            AttachmentChip(
                                title = attachment.name,
                                subtitle = when {
                                    attachment.kind == com.linbo.androidassistant.model.AttachmentKind.IMAGE &&
                                        attachment.dataUrl != null -> "图片附件已准备"
                                    attachment.textPreview != null -> "文本预览已准备"
                                    else -> attachment.mimeType ?: "附件"
                                },
                                icon = if (attachment.kind == com.linbo.androidassistant.model.AttachmentKind.IMAGE) {
                                    Icons.Outlined.Image
                                } else {
                                    Icons.Outlined.AttachFile
                                },
                                onRemove = { onRemoveAttachment(attachment.id) },
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable { onTogglePanel(ComposerPanel.ACTIONS) },
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.06f),
                        border = androidx.compose.foundation.BorderStroke(0.8.dp, Color.White.copy(alpha = 0.12f)),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                Icons.Outlined.Add,
                                contentDescription = "打开操作",
                                modifier = Modifier.size(18.dp),
                                tint = TextSecondary,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    SlimChip(
                        text = "插件",
                        selected = expandedPanel == ComposerPanel.PLUGINS,
                        accent = true,
                        onClick = { onTogglePanel(ComposerPanel.PLUGINS) },
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    SlimChip(
                        text = ModelCatalog.displayNameFor(uiState.settings.defaultModel).ifBlank { "选择模型" },
                        selected = expandedPanel == ComposerPanel.MODELS,
                        onClick = { onTogglePanel(ComposerPanel.MODELS) },
                        modifier = Modifier.weight(1f),
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    SlimChip(
                        text = accessModeShortLabel(uiState.settings.accessMode),
                        selected = expandedPanel == ComposerPanel.ACCESS,
                        accent = uiState.settings.accessMode.canWrite,
                        onClick = { onTogglePanel(ComposerPanel.ACCESS) },
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .then(if (canSend) Modifier.clickable(onClick = onSend) else Modifier),
                        shape = CircleShape,
                        color = if (canSend) AppPrimary else Color.White.copy(alpha = 0.06f),
                        border = if (canSend) androidx.compose.foundation.BorderStroke(0.8.dp, AppPrimaryVariant.copy(alpha = 0.60f)) else androidx.compose.foundation.BorderStroke(0.8.dp, Color.White.copy(alpha = 0.08f)),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            if (uiState.isSending) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White,
                                )
                            } else {
                                Icon(
                                    Icons.AutoMirrored.Outlined.Send,
                                    contentDescription = "发送消息",
                                    modifier = Modifier.size(16.dp),
                                    tint = if (canSend) Color.White else TextTertiary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

}

private fun diffAnnotatedText(content: String): AnnotatedString = buildAnnotatedString {
    content.lineSequence().forEachIndexed { index, line ->
        if (index > 0) append('\n')
        val style = when {
            line.startsWith("+") -> SpanStyle(color = Color(0xFF128A3A), background = Color(0xFFE9F8EE))
            line.startsWith("-") -> SpanStyle(color = Color(0xFFB42318), background = Color(0xFFFFECEB))
            else -> SpanStyle(color = TextPrimary)
        }
        withStyle(style) {
            append(line)
        }
    }
}

private fun openNoRootSetupPage(context: android.content.Context, target: String) {
    val packageUri = Uri.parse("package:${context.packageName}")
    val intent = when (target) {
        "usage_access" -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        "accessibility" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        "notification_listener" -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        "overlay" -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri)
        "install_unknown_apps" -> if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri)
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
        "battery_optimization" -> Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        "shizuku" -> context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
            ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/RikkaApps/Shizuku/releases/latest"))
        else -> Intent(Settings.ACTION_SETTINGS)
    }
    runCatching { context.startActivity(intent) }
}

@Composable
private fun AttachmentChip(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onRemove: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = SurfaceHover,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(icon, contentDescription = null, tint = AccentOrange, modifier = Modifier.size(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                )
                Text(
                    text = subtitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary,
                )
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(28.dp)) {
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = "移除附件",
                    tint = TextTertiary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun SlimChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    accent: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val chipBorder = when {
        accent -> Brush.horizontalGradient(listOf(AppSecondary.copy(alpha = 0.40f), AppPrimary.copy(alpha = 0.40f)))
        selected -> Brush.verticalGradient(listOf(AppPrimary.copy(alpha = 0.30f), AppDarkOutline.copy(alpha = 0.20f)))
        else -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.04f)))
    }
    Surface(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = when {
            accent -> AppSecondary.copy(alpha = 0.08f)
            selected -> AppPrimary.copy(alpha = 0.08f)
            else -> Color.White.copy(alpha = 0.04f)
        },
        border = androidx.compose.foundation.BorderStroke(0.8.dp, chipBorder),
    ) {
        Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            Text(
                text = text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge,
                color = if (accent) AppSecondary else if (selected) TextPrimary else TextSecondary,
            )
        }
    }
}

@Composable
private fun PickerPanel(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .heightIn(max = 320.dp),
        shape = RoundedCornerShape(16.dp),
        color = SurfaceHover,
    ) {
        Column(
            modifier = Modifier
                .padding(vertical = 4.dp)
                .verticalScroll(rememberScrollState()),
            content = content,
        )
    }
}

@Composable
private fun PickerRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    badge: ModelTier? = null,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 3.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) AppPrimary.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.03f),
        border = androidx.compose.foundation.BorderStroke(
            0.8.dp,
            if (selected) AppPrimary.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.06f),
        ),
    ) {
        Row(
            modifier = Modifier
                .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) TextPrimary else TextTertiary.copy(alpha = 0.55f),
            )
            Text(
                text = subtitle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = if (enabled) TextTertiary else TextTertiary.copy(alpha = 0.45f),
            )
        }
        if (badge != null) {
            ModelTierBadge(tier = badge)
        }
        if (selected) {
            Icon(
                Icons.Outlined.Check,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = AccentOrange,
            )
        }
    }
}

}

@Composable
private fun ModelTierBadge(tier: ModelTier) {
    val (fg, bg) = when (tier) {
        ModelTier.FAST -> Color(0xFF1D4ED8) to Color(0xFFDBEAFE)
        ModelTier.WORK -> Color(0xFF7E22CE) to Color(0xFFF3E8FF)
        ModelTier.HEAVY -> Color(0xFFB91C1C) to Color(0xFFFEE2E2)
    }
    val label = when (tier) {
        ModelTier.FAST -> "快速/日常"
        ModelTier.WORK -> "推理/工作"
        ModelTier.HEAVY -> "重度/工程"
    }
    Text(
        text = label,
        maxLines = 1,
        softWrap = false,
        style = MaterialTheme.typography.labelSmall,
        color = fg,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}
@Composable
private fun InstalledAppPicker(
    uiState: AssistantUiState,
    onDismiss: () -> Unit,
    onQueryChanged: (String) -> Unit,
    onSelectApp: (InstalledAppEntry) -> Unit,
) {
    val listState = rememberLazyListState()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.18f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    ) {
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            shape = RoundedCornerShape(24.dp),
            color = AppSurface,
            border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .navigationBarsPadding()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "已安装应用",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                        Text(
                            text = "选择一个已安装应用，把它的 APK 接入工作区，用于解包和检查。",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary,
                        )
                        Text(
                            text = "共 ${uiState.installedApps.size} 个应用",
                            style = MaterialTheme.typography.labelMedium,
                            color = AccentOrange,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "关闭", tint = TextSecondary)
                    }
                }

                androidx.compose.material3.OutlinedTextField(
                    value = uiState.installedAppsQuery,
                    onValueChange = onQueryChanged,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("搜索已安装应用", color = TextTertiary) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = BorderLight,
                        focusedBorderColor = AccentOrange,
                        unfocusedContainerColor = SurfaceHover,
                        focusedContainerColor = SurfaceHover,
                        cursorColor = TextPrimary,
                    ),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextPrimary),
                )

                if (uiState.isLoadingInstalledApps) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = true)
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.material3.CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = AccentOrange,
                        )
                    }
                } else if (uiState.installedApps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = true),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "没有匹配当前搜索的已安装应用。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextTertiary,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = true),
                        state = listState,
                        contentPadding = PaddingValues(bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(uiState.installedApps, key = { it.packageName }) { entry ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onSelectApp(entry) },
                                shape = RoundedCornerShape(18.dp),
                                color = SurfaceHover,
                                border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(ToolBubble),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Outlined.AttachFile, contentDescription = null, tint = AccentOrange, modifier = Modifier.size(18.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = buildString {
                                                append(entry.packageName)
                                                if (entry.versionName.isNotBlank()) {
                                                    append(" - ")
                                                    append(entry.versionName)
                                                }
                                                if (entry.isSystemApp) {
                                                    append(" - 系统应用")
                                                }
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextTertiary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TerminalScreen(
    uiState: AssistantUiState,
    onComposerChanged: (String) -> Unit,
    onSend: () -> Unit,
    onSelectSession: (String) -> Unit,
    onCreateSession: () -> Unit,
    onSetBackend: (TerminalBackend) -> Unit,
    onInputChanged: (String) -> Unit,
    onSubmitCommand: (String?) -> Unit,
    onClear: () -> Unit,
    onOpenEditor: () -> Unit,
    onRequestTermuxRunCommand: () -> Unit,
) {
    val terminal = uiState.terminalSessions.firstOrNull { it.id == uiState.currentTerminalSessionId }
    val currentChat = uiState.sessions.firstOrNull { it.id == uiState.currentSessionId }
    val listState = rememberLazyListState()
    var showGuide by remember { mutableStateOf(false) }
    var showWorkbench by remember { mutableStateOf(false) }

    LaunchedEffect(terminal?.lines?.size, terminal?.running) {
        val lastIndex = terminal?.lines?.lastIndex ?: -1
        if (lastIndex >= 0) {
            listState.animateScrollToItem(lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .imePadding()
            .navigationBarsPadding(),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = SurfaceHover,
            border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = terminal?.title ?: "安卓终端",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                        Text(
                            text = terminal?.cwd ?: "等待连接 Termux 工作目录",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (terminal?.running == true) AccentOrange.copy(alpha = 0.14f) else GlassSurface,
                            border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
                        ) {
                            Text(
                                text = if (terminal?.running == true) "运行中" else "空闲",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (terminal?.running == true) AccentOrange else TextSecondary,
                            )
                        }
                        ActionChip("教程", onClick = { showGuide = true })
                    }
                }
                if (!terminal?.lastCommand.isNullOrBlank()) {
                    Text(
                        text = "最近命令: ${terminal?.lastCommand}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(TerminalBackend.entries, key = { it.name }) { backend ->
                        TerminalBackendChip(
                            backend = backend,
                            selected = terminal?.backend == backend,
                            onClick = { onSetBackend(backend) },
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(uiState.terminalSessions, key = { it.id }) { session ->
                TerminalSessionChip(
                    session = session,
                    selected = session.id == uiState.currentTerminalSessionId,
                    onClick = { onSelectSession(session.id) },
                )
            }
            item { ActionChip("新建会话", onClick = onCreateSession) }
            item { ActionChip("清空输出", onClick = onClear) }
            item { ActionChip("打开代码空间", onClick = onOpenEditor) }
            item { ActionChip("Termux 权限", onClick = onRequestTermuxRunCommand) }
            item { ActionChip(if (showWorkbench) "收起工作台" else "展开工作台", onClick = { showWorkbench = !showWorkbench }) }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = true)
                .heightIn(min = 300.dp),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF111214).copy(alpha = 0.96f),
            border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight.copy(alpha = 0.4f)),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF191C20))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Android ${terminal?.backend?.label ?: "Terminal"}",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                            color = Color(0xFFF5F7FA),
                        )
                        Text(
                            text = terminal?.cwd ?: "/sdcard",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = Color(0xFF8E98A5),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (terminal?.running == true) Color(0xFF173427) else Color(0xFF20242B),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2B323C)),
                    ) {
                        Text(
                            text = if (terminal?.running == true) "Running" else "Ready",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            color = if (terminal?.running == true) Color(0xFF7CE7A1) else Color(0xFFB6BEC9),
                        )
                    }
                }

                if (terminal == null || terminal.lines.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = true)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Linodx Terminal",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                            color = Color(0xFFF5F7FA),
                        )
                        Text(
                            text = "这里会显示真正的黑白命令行输出。先直接输入 pwd、ls、cd /sdcard、git status、rg MainActivity 或 ./gradlew assembleDebug。",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            color = Color(0xFF9DA3AE),
                        )
                        Text(
                            text = terminal?.backend?.summary ?: "当前会话已连接到安卓终端后端。",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = Color(0xFF7CD5D4),
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = true)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        items(terminal.lines, key = { it.id }) { line ->
                            Text(
                                text = line.text.ifEmpty { " " },
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    color = when (line.kind) {
                                        TerminalLineKind.COMMAND -> Color(0xFF7CD5D4)
                                        TerminalLineKind.STDERR -> Color(0xFFFF8A80)
                                        TerminalLineKind.SYSTEM -> Color(0xFFE6C575)
                                        TerminalLineKind.STDOUT -> Color(0xFFF4F4F5)
                                    },
                                ),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0D0E12))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = ">",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                        color = Color.White,
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = terminal?.input.orEmpty(),
                        onValueChange = onInputChanged,
                        modifier = Modifier.weight(1f),
                        placeholder = {
                            Text(
                                text = "/ commands · ? help",
                                color = Color(0xFF7E8793),
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { onSubmitCommand(null) }),
                        shape = RoundedCornerShape(12.dp),
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = Color(0xFF0D0E12),
                            focusedContainerColor = Color(0xFF0D0E12),
                            unfocusedBorderColor = Color(0xFF333742),
                            focusedBorderColor = Color(0xFF5E81FF),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = Color.White,
                            unfocusedPlaceholderColor = Color(0xFF7E8793),
                            focusedPlaceholderColor = Color(0xFF7E8793),
                        ),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = Color.White,
                            fontFamily = FontFamily.Monospace,
                        ),
                    )
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSubmitCommand(null) },
                        shape = RoundedCornerShape(14.dp),
                        color = AccentOrange,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.Send,
                                contentDescription = "发送终端命令",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "运行",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = showWorkbench) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(uiState.toolHosts, key = { it.kind.name }) { host ->
                        ToolHostCard(host = host)
                    }
                }
                ReverseLabPanel()
                TerminalAgentPromptCard(
                    uiState = uiState,
                    terminal = terminal,
                    onComposerChanged = onComposerChanged,
                    onSend = onSend,
                )
                if (currentChat != null) {
                    CliWorkbenchPanel(
                        uiState = uiState,
                        session = currentChat,
                        terminal = terminal,
                    )
                }
            }
        }
    }

    if (showGuide) {
        TerminalGuideDialog(onDismiss = { showGuide = false })
    }
}

@Composable
private fun TerminalSessionChip(
    session: TerminalSession,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (selected) ToolBubble else AppSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (session.running) AccentOrange else BorderLight),
            )
            Text(
                text = session.title,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) TextPrimary else TextSecondary,
            )
            Text(
                text = session.backend.label,
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary,
            )
        }
    }
}

@Composable
private fun ToolHostCard(host: ToolHostStatus) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (host.available) GlassSurface else SurfaceHover,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
    ) {
        Column(
            modifier = Modifier.width(176.dp).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = host.kind.title,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
            )
            Text(
                text = host.summary,
                style = MaterialTheme.typography.bodySmall,
                color = if (host.available) AccentOrange else TextSecondary,
            )
            Text(
                text = host.detail,
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private data class ReverseLabModule(
    val title: String,
    val source: String,
    val status: String,
    val detail: String,
)

private val reverseLabModules = listOf(
    ReverseLabModule("APK Analysis", "JsxposedX", "已接入", "unpack / inspect / search / patch / rebuild"),
    ReverseLabModule("DEX / Smali", "JsxposedX", "已增强", "baksmali -> apktool -> jadx 多级回退"),
    ReverseLabModule("SO / ELF", "JsxposedX", "已接入", "readelf / nm / objdump / JNI 符号"),
    ReverseLabModule("Frida Runtime", "JsxposedX", "已接入", "inject / run script / hook template"),
    ReverseLabModule("ZygiskFrida", "ZygiskFrida", "新接入", "bundle inspect / config.json generator"),
    ReverseLabModule("Xposed / LSPosed", "JsxposedX", "已接入", "module setup / Jx hook script"),
    ReverseLabModule("Memory Map", "JsxposedX", "桥接中", "maps / breakpoint / pointer scan 入口预留"),
    ReverseLabModule("Overlay Workbench", "JsxposedX", "视觉接入", "终端工作台统一展示运行状态"),
    ReverseLabModule("Project Flow", "JsxposedX", "已接入", "workspace / resource / diff / rebuild loop"),
    ReverseLabModule("AI Reverse Triage", "JsxposedX", "已接入", "task / todo / terminal tool summaries"),
)

@Composable
private fun ReverseLabPanel() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            Brush.horizontalGradient(
                listOf(
                    AppSecondary.copy(alpha = 0.35f),
                    AppPrimary.copy(alpha = 0.28f),
                    AppAccentPink.copy(alpha = 0.24f),
                ),
            ),
        ),
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF121620).copy(alpha = 0.96f), Color(0xFF0B0D12).copy(alpha = 0.98f)),
                    ),
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Reverse Lab",
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                        color = Color.White,
                    )
                    Text(
                        text = "JsxposedX + ZygiskFrida capability bridge",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = Color(0xFF94A3B8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "10 modules",
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(AppPrimary.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = AppSecondary,
                )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(reverseLabModules, key = { it.title }) { module ->
                    ReverseLabModuleCard(module)
                }
            }
        }
    }
}

@Composable
private fun ReverseLabModuleCard(module: ReverseLabModule) {
    val accent = when {
        module.status.contains("新") -> AppSecondary
        module.status.contains("增强") -> AppPrimaryVariant
        module.status.contains("桥接") -> AppAccentPink
        else -> AccentOrange
    }
    Surface(
        modifier = Modifier.width(190.dp),
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.045f),
        border = androidx.compose.foundation.BorderStroke(0.8.dp, Color.White.copy(alpha = 0.08f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = module.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                color = Color.White,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = module.status,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(accent.copy(alpha = 0.14f))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                )
                Text(
                    text = module.source,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary,
                )
            }
            Text(
                text = module.detail,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun TerminalAgentPromptCard(
    uiState: AssistantUiState,
    terminal: TerminalSession?,
    onComposerChanged: (String) -> Unit,
    onSend: () -> Unit,
) {
    val canSend = !uiState.isSending && uiState.composerText.isNotBlank()

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = GlassSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Agent Console",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                    )
                    Text(
                        text = "在这里直接给 AI 下达编程任务；需要跑 Termux 时，会自动附着到当前终端会话。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (uiState.isSending) AccentOrange.copy(alpha = 0.14f) else SurfaceHover,
                    border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
                ) {
                    Text(
                        text = if (uiState.isSending) "Agent working" else "Ready",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (uiState.isSending) AccentOrange else TextSecondary,
                    )
                }
            }

            androidx.compose.material3.OutlinedTextField(
                value = uiState.composerText,
                onValueChange = onComposerChanged,
                modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp, max = 180.dp),
                placeholder = {
                    Text(
                        text = "Ask anything, @ to mention, / for workflows",
                        color = TextTertiary,
                    )
                },
                minLines = 2,
                maxLines = 6,
                shape = RoundedCornerShape(12.dp),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = Color(0xFF20232B),
                    focusedContainerColor = Color(0xFF20232B),
                    unfocusedBorderColor = Color.Transparent,
                    focusedBorderColor = Color.Transparent,
                    cursorColor = TextPrimary,
                ),
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = TextPrimary,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                ),
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    CliMetricChip(
                        label = "模型",
                        value = ModelCatalog.displayNameFor(uiState.settings.defaultModel).ifBlank { "未选择" },
                    )
                }
                item {
                    CliMetricChip(
                        label = "权限",
                        value = accessModeShortLabel(uiState.settings.accessMode),
                        accent = uiState.settings.accessMode.canWrite,
                    )
                }
                terminal?.title?.let { title ->
                    item {
                        CliMetricChip(label = "终端", value = title, accent = terminal.running)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .then(if (canSend) Modifier.clickable(onClick = onSend) else Modifier),
                    shape = RoundedCornerShape(14.dp),
                    color = if (canSend) AccentOrange else BorderLight,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (uiState.isSending) {
                            androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                        } else {
                            Icon(
                                Icons.AutoMirrored.Outlined.Send,
                                contentDescription = "发送给 AI",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Text(
                            text = if (uiState.isSending) "处理中" else "交给 Agent",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CliWorkbenchPanel(
    uiState: AssistantUiState,
    session: ConversationSession,
    terminal: TerminalSession?,
) {
    val lastUserPrompt = session.messages.lastOrNull { it.role == MessageRole.USER }?.content.orEmpty()
    val lastAssistantReply = session.messages.lastOrNull { it.role == MessageRole.ASSISTANT }?.content.orEmpty()
    val toolMessages = session.messages.filter { it.role == MessageRole.TOOL }.takeLast(5)
    val activityMessages = session.messages.takeLast(6)
    var expanded by remember(session.id, session.messages.size, uiState.isSending) { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = ToolBubble,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = session.taskState?.goal ?: "CLI Agent Workbench",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (uiState.isSending) AccentOrange.copy(alpha = 0.14f) else GlassSurface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
                ) {
                    Text(
                        text = when {
                            !uiState.activeToolLabel.isNullOrBlank() -> toolDisplayName(uiState.activeToolLabel)
                            uiState.isSending -> "思考中"
                            else -> "待命"
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (uiState.isSending || !uiState.activeToolLabel.isNullOrBlank()) AccentOrange else TextSecondary,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                ActionChip(if (expanded) "收起" else "展开", onClick = { expanded = !expanded })
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    CliMetricChip(
                        label = "模型",
                        value = ModelCatalog.displayNameFor(uiState.settings.defaultModel).ifBlank { "未选择" },
                    )
                }
                item {
                    CliMetricChip(
                        label = "权限",
                        value = accessModeShortLabel(uiState.settings.accessMode),
                        accent = uiState.settings.accessMode.canWrite,
                    )
                }
                terminal?.let {
                    item {
                        CliMetricChip(label = "终端", value = it.title, accent = it.running)
                    }
                }
                session.taskState?.let { task ->
                    item { CliMetricChip(label = "状态", value = taskStatusLabel(task), accent = true) }
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (lastUserPrompt.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = GlassSurface,
                            border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight.copy(alpha = 0.7f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "最新指令",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextTertiary,
                                )
                                Text(
                                    text = lastUserPrompt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (lastAssistantReply.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = AppSurface,
                            border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight.copy(alpha = 0.7f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "最近回复",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextTertiary,
                                )
                                Text(
                                    text = lastAssistantReply,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    session.taskState?.let { task ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CliMetricChip(label = "当前步骤", value = task.currentStep)
                            task.nextStep?.takeIf { it.isNotBlank() }?.let { next ->
                                CliMetricChip(label = "下一步", value = next)
                            }
                        }
                    }

                    session.todos.takeIf { it.isNotEmpty() }?.let { todos ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Todo",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextTertiary,
                            )
                            todos.take(5).forEach { todo ->
                                Text(
                                    text = "${todoStatusLabel(todo)} · ${todo.content}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (toolMessages.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "最近工具活动",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextTertiary,
                            )
                            toolMessages.forEach { message ->
                                Text(
                                    text = buildString {
                                        append(toolDisplayName(message.label))
                                        append(" · ")
                                        append(
                                            summarizeToolMessage(message.label, message.content)?.let { summary ->
                                                "${summary.action}${summary.fileName}"
                                            } ?: message.content.lineSequence().firstOrNull().orEmpty().take(72)
                                        )
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (activityMessages.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "最近回合",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextTertiary,
                            )
                            activityMessages.forEach { message ->
                                Text(
                                    text = buildString {
                                        append(
                                            when (message.role) {
                                                MessageRole.USER -> "USER"
                                                MessageRole.ASSISTANT -> "AI"
                                                MessageRole.TOOL -> toolDisplayName(message.label)
                                            },
                                        )
                                        append(" · ")
                                        append(message.content.lineSequence().firstOrNull().orEmpty().take(96))
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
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
private fun CliMetricChip(
    label: String,
    value: String,
    accent: Boolean = false,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (accent) AccentOrange.copy(alpha = 0.12f) else GlassSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
    ) {
        Text(
            text = "$label: $value",
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            color = if (accent) AccentOrange else TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FilesScreen(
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
) {
    val workspaceName = uiState.settings.workspaceName

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .navigationBarsPadding(),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = SurfaceHover,
            border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = workspaceName ?: "尚未连接工作区",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                Text(
                    text = if (uiState.currentEditorPath != null) uiState.currentEditorPath else uiState.fileBrowserPath.ifBlank { "/" },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { ActionChip("选择文件夹", onClick = onPickWorkspace) }
            item { ActionChip("选择文件 / APK", onClick = onPickFileWorkspace) }
            item { ActionChip("已安装应用", onClick = onPickInstalledAppWorkspace) }
            item { ActionChip("使用 /sdcard", onClick = onUseDeviceStorage) }
            item { ActionChip("全部文件权限", onClick = onRequestAllFilesAccess) }
            item { ActionChip("刷新", onClick = onRefreshWorkspace) }
            if (uiState.currentEditorPath != null || uiState.fileBrowserPath.isNotBlank()) {
                item { ActionChip("返回", onClick = onBack) }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (workspaceName.isNullOrBlank()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "连接工作区",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "选择文件夹、文件、已安装应用或 /sdcard，开始编辑、解包和审查文件。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextTertiary,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionChip("选择文件夹", onClick = onPickWorkspace)
                        ActionChip("已安装应用", onClick = onPickInstalledAppWorkspace)
                        ActionChip("使用 /sdcard", onClick = onUseDeviceStorage)
                    }
                }
            }
            return
        }

        if (uiState.currentEditorPath != null) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(16.dp),
                color = AppSurface,
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = uiState.currentEditorPath,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !uiState.isSavingFile, onClick = onSaveFile),
                            shape = RoundedCornerShape(10.dp),
                            color = if (uiState.isSavingFile) BorderLight else AccentOrange,
                        ) {
                            Text(
                                text = if (uiState.isSavingFile) "正在保存..." else "保存",
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    androidx.compose.material3.OutlinedTextField(
                        value = uiState.currentEditorContent,
                        onValueChange = onEditorChanged,
                        modifier = Modifier.fillMaxSize(),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            color = TextPrimary,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = SurfaceHover,
                            focusedContainerColor = SurfaceHover,
                            unfocusedBorderColor = BorderLight,
                            focusedBorderColor = AccentOrange,
                            cursorColor = TextPrimary,
                        ),
                    )
                }
            }
        } else {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(16.dp),
                color = AppSurface,
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
            ) {
                if (uiState.isLoadingFiles) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = AccentOrange,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        items(uiState.fileEntries, key = { it.path }) { entry ->
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (entry.isDirectory) onOpenDirectory(entry.path) else onOpenFile(entry.path)
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = if (entry.isDirectory) Icons.Outlined.FolderOpen else Icons.Outlined.AttachFile,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                        tint = if (entry.isDirectory) AccentOrange else TextTertiary,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary,
                                        )
                                        Text(
                                            text = if (entry.isDirectory) entry.path else "${entry.path} - ${entry.size} B",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextTertiary,
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .height(1.dp)
                                        .background(BorderLight.copy(alpha = 0.55f)),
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
private fun EditorWorkspaceScreen(
    uiState: AssistantUiState,
    onPickWorkspace: () -> Unit,
    onPickFileWorkspace: () -> Unit,
    onPickInstalledAppWorkspace: () -> Unit,
    onUseDeviceStorage: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
) {
    val workspacePath = uiState.ideWorkspacePath
        ?: runCatching {
            val parsed = Uri.parse(uiState.settings.workspaceUri.orEmpty())
            if (parsed.scheme.equals("file", ignoreCase = true)) parsed.path else null
        }.getOrNull()
    val workspaceLabel = uiState.settings.workspaceName ?: workspacePath ?: "尚未连接代码空间"

    if (workspacePath.isNullOrBlank()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .navigationBarsPadding(),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = SurfaceHover,
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = workspaceLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    Text(
                        text = "先选择文件夹、单个文件、已安装应用，或先让 AI 完成 APK 解包。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextTertiary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { ActionChip("选择文件夹", onClick = onPickWorkspace) }
                item { ActionChip("选择文件 / APK", onClick = onPickFileWorkspace) }
                item { ActionChip("已安装应用", onClick = onPickInstalledAppWorkspace) }
                item { ActionChip("使用 /sdcard", onClick = onUseDeviceStorage) }
                item { ActionChip("全部文件权限", onClick = onRequestAllFilesAccess) }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "代码空间尚未就绪",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                    )
                    Text(
                        text = "从右上角代码按钮滑入后，这里会实时显示当前项目、解包输出、文件树、编辑器和底部终端。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextTertiary,
                    )
                }
            }
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            LinodxEditor(
                workspacePath = workspacePath,
                initialFile = uiState.ideInitialFile,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun ActionChip(text: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = AppSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun TerminalBackendChip(
    backend: TerminalBackend,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) AccentOrange.copy(alpha = 0.12f) else AppSurface,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) AccentOrange.copy(alpha = 0.45f) else BorderLight,
        ),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = backend.label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) TextPrimary else TextSecondary,
            )
        }
    }
}

private fun accessModeShortLabel(mode: AccessMode): String =
    when (mode) {
        AccessMode.PLANNING -> "规划模式"
        AccessMode.READ_ONLY -> "默认模式"
        AccessMode.FULL_ACCESS -> "完全访问权限"
    }

private fun accessModeDisplay(mode: AccessMode): String =
    when (mode) {
        AccessMode.PLANNING -> "规划模式"
        AccessMode.READ_ONLY -> "默认权限"
        AccessMode.FULL_ACCESS -> "完全访问权限"
    }

private fun accessModeDescription(mode: AccessMode): String =
    when (mode) {
        AccessMode.PLANNING -> "只读全局分析，输出结构化计划、文档和审查优先的任务清单。"
        AccessMode.READ_ONLY -> "检查和搜索工作区，不编辑文件。"
        AccessMode.FULL_ACCESS -> "允许 Linodx 编辑工作区文件并执行更强的本地动作。"
    }





