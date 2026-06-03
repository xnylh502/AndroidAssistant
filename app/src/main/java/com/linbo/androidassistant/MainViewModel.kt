package com.linbo.androidassistant

import android.app.Application
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.linbo.androidassistant.data.ConversationRepository
import com.linbo.androidassistant.data.ConnectedResourceWorkspace
import com.linbo.androidassistant.data.InteractiveTerminalHost
import com.linbo.androidassistant.data.SettingsRepository
import com.linbo.androidassistant.data.TerminalRepository
import com.linbo.androidassistant.data.TerminalSessionService
import com.linbo.androidassistant.data.TermuxBridge
import com.linbo.androidassistant.data.WorkspaceService
import com.linbo.editor.EditorClientBridge
import com.linbo.editor.EditorClientEvent
import com.linbo.editor.EditorHostBridge
import com.linbo.editor.EditorHostEvent
import com.linbo.editor.HostTerminalLine
import com.linbo.androidassistant.model.AccessMode
import com.linbo.androidassistant.model.AgentRuntime
import com.linbo.androidassistant.model.AppScreen
import com.linbo.androidassistant.model.AssistantUiState
import com.linbo.androidassistant.model.AttachmentKind
import com.linbo.androidassistant.model.ApkTaskState
import com.linbo.androidassistant.model.ConversationMessage
import com.linbo.androidassistant.model.ConversationSession
import com.linbo.androidassistant.model.DeepSeekDefaults
import com.linbo.androidassistant.model.InstalledAppEntry
import com.linbo.androidassistant.model.MessageAttachment
import com.linbo.androidassistant.model.GeminiDefaults
import com.linbo.androidassistant.model.MiniMaxDefaults
import com.linbo.androidassistant.model.MessageRole
import com.linbo.androidassistant.model.ModelCatalog
import com.linbo.androidassistant.model.ModelProvider
import com.linbo.androidassistant.model.OpenAiCompatClient
import com.linbo.androidassistant.model.ResourceMode
import com.linbo.androidassistant.model.ResourceNode
import com.linbo.androidassistant.model.ResourcePanelState
import com.linbo.androidassistant.model.ResourcePreviewKind
import com.linbo.androidassistant.model.ResourcePreviewState
import com.linbo.androidassistant.model.ResourceType
import com.linbo.androidassistant.model.ResourceWorkspaceState
import com.linbo.androidassistant.model.SettingsDraft
import com.linbo.androidassistant.model.TerminalLineKind
import com.linbo.androidassistant.model.TerminalBackend
import com.linbo.androidassistant.model.TerminalOutputLine
import com.linbo.androidassistant.model.TerminalSession
import com.linbo.androidassistant.model.ToolHostCatalog
import com.linbo.androidassistant.model.ToolCall
import com.linbo.androidassistant.model.ToolFunctionCall
import com.linbo.androidassistant.model.WorkspaceEntry
import com.linbo.androidassistant.model.YunwuDefaults
import com.linbo.androidassistant.model.ZhipuDefaults
import com.linbo.androidassistant.model.DEFAULT_LOCAL_TERMINAL_CWD
import com.linbo.androidassistant.model.DEFAULT_TERMINAL_CWD
import com.linbo.androidassistant.model.defaultTerminalCwdForBackend
import com.linbo.androidassistant.model.textMessage
import com.linbo.androidassistant.tools.AgentTermuxCommandExecutor
import com.linbo.androidassistant.tools.AgentTermuxCommandRequest
import com.linbo.androidassistant.tools.AgentTermuxCommandResult
import com.linbo.androidassistant.tools.AssistantToolRegistry
import com.linbo.androidassistant.tools.ToolExecutionResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.io.File

class MainViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val settingsRepository = SettingsRepository(application)
    private val conversationRepository = ConversationRepository(application)
    private val terminalRepository = TerminalRepository(application)
    private val termuxBridge = TermuxBridge(application)
    private val workspaceService = WorkspaceService(application)
    private val _uiState = MutableStateFlow(AssistantUiState.initial())
    val uiState: StateFlow<AssistantUiState> = _uiState.asStateFlow()
    private val toolRegistry = AssistantToolRegistry(
        workspaceService = workspaceService,
        agentTermuxExecutor = AgentTermuxCommandExecutor(::executeAttachedTermuxCommand),
    )
    private val agentRuntime = AgentRuntime(
        client = OpenAiCompatClient(),
        toolRegistry = toolRegistry,
    )
    private val json = Json { ignoreUnknownKeys = true }

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                _uiState.update { state ->
                    val restoredWorkspacePath = state.ideWorkspacePath
                        ?.takeIf { it.isNotBlank() }
                        ?: extractFileSystemPath(settings.workspaceUri)
                    val currentTerminal = state.terminalSessions
                        .firstOrNull { it.id == state.currentTerminalSessionId }
                    state.copy(
                        settings = settings,
                        settingsDraft = SettingsDraft.from(settings),
                        ideWorkspacePath = restoredWorkspacePath,
                        toolHosts = ToolHostCatalog.build(
                            settings = settings,
                            currentSession = currentTerminal,
                            termuxInstalled = termuxBridge.isInstalled(),
                        ),
                    )
                }
                refreshWorkspace(silent = true)
            }
        }
        viewModelScope.launch {
            conversationRepository.snapshotFlow.collect { snapshot ->
                if (snapshot == null) {
                    return@collect
                }
                _uiState.update { state ->
                    val sessions = snapshot.sessions.ifEmpty { state.sessions }
                    val archivedSessions = snapshot.archivedSessions
                    val currentSessionId = snapshot.currentSessionId
                        .takeIf { id -> sessions.any { it.id == id } }
                        ?: sessions.first().id
                    state.copy(
                        sessions = sessions,
                        archivedSessions = archivedSessions,
                        currentSessionId = currentSessionId,
                    )
                }
            }
        }
        viewModelScope.launch {
            terminalRepository.snapshotFlow.collect { snapshot ->
                val currentTerminal = snapshot.sessions.firstOrNull { it.id == snapshot.currentSessionId }
                    ?: snapshot.sessions.firstOrNull()
                _uiState.update { state ->
                    state.copy(
                        terminalSessions = snapshot.sessions,
                        currentTerminalSessionId = snapshot.currentSessionId,
                        toolHosts = ToolHostCatalog.build(
                            settings = state.settings,
                            currentSession = currentTerminal,
                            termuxInstalled = termuxBridge.isInstalled(),
                        ),
                    )
                }
                currentTerminal?.let { terminal ->
                    syncEditorTerminalState(terminal)
                    syncWorkspaceFromTerminal(terminal)
                }
            }
        }
        viewModelScope.launch {
            EditorClientBridge.events.collect { event ->
                when (event) {
                    is EditorClientEvent.TerminalInputChanged -> updateTerminalInput(event.input)
                    is EditorClientEvent.TerminalCommandSubmitted -> submitTerminalCommand(event.command)
                    EditorClientEvent.TerminalCleared -> clearCurrentTerminal()
                    EditorClientEvent.TerminalNewSessionRequested -> createTerminalSession()
                }
            }
        }
    }

    fun onScreenSelected(screen: AppScreen) {
        _uiState.update { it.copy(currentScreen = screen) }
        if (screen == AppScreen.FILES || screen == AppScreen.EDITOR) {
            refreshWorkspace(silent = true)
        }
    }

    fun onComposerTextChanged(value: String) {
        _uiState.update { it.copy(composerText = value) }
    }

    fun removeComposerAttachment(id: String) {
        _uiState.update { state ->
            state.copy(composerAttachments = state.composerAttachments.filterNot { it.id == id })
        }
    }

    fun onAttachmentPicked(uri: Uri, preferImage: Boolean) {
        if (preferImage && !ModelCatalog.supportsImages(uiState.value.settings.defaultModel)) {
            pushSnackbar("当前模型不支持图片识别，请切换到 Gemini 或支持视觉的模型。")
            return
        }
        viewModelScope.launch {
            runCatching {
                buildAttachment(uri, preferImage)
            }.onSuccess { attachment ->
                _uiState.update { state ->
                    state.copy(composerAttachments = state.composerAttachments + attachment)
                }
                pushSnackbar(
                    if (attachment.kind == AttachmentKind.IMAGE && attachment.dataUrl != null) {
                        "已添加图片附件：${attachment.name}"
                    } else {
                        "已添加文件附件：${attachment.name}"
                    },
                )
            }.onFailure { throwable ->
                pushSnackbar(throwable.message ?: "添加附件失败")
            }
        }
    }

    fun onSettingsDraftChanged(transform: (SettingsDraft) -> SettingsDraft) {
        _uiState.update { it.copy(settingsDraft = transform(it.settingsDraft)) }
    }

    fun saveSettings() {
        val snapshot = uiState.value
        viewModelScope.launch {
            runCatching {
                settingsRepository.saveDraft(snapshot.settingsDraft, snapshot.settings)
            }.onSuccess {
                pushSnackbar("设置已保存")
            }.onFailure { throwable ->
                pushSnackbar(throwable.message ?: "保存设置失败")
            }
        }
    }

    fun testModelChannel() {
        val snapshot = uiState.value
        val testSettings = snapshot.settingsDraft.toSettings(snapshot.settings)
        if (testSettings.baseUrl.isBlank() || testSettings.defaultModel.isBlank() || testSettings.apiKey.isBlank()) {
            _uiState.update {
                it.copy(
                    modelChannelTestStatus = "请先补齐接口地址、API 密钥和模型名",
                    modelChannelTestOk = false,
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                modelChannelTestStatus = "正在测试 ${testSettings.defaultModel}...",
                modelChannelTestOk = null,
            )
        }
        viewModelScope.launch {
            runCatching {
                OpenAiCompatClient().createChatCompletion(
                    settings = testSettings.copy(temperature = 0.0),
                    messages = listOf(
                        textMessage("system", "You are a channel health checker. Reply with OK only."),
                        textMessage("user", "ping"),
                    ),
                    tools = emptyList(),
                )
            }.onSuccess {
                _uiState.update { current ->
                    current.copy(
                        modelChannelTestStatus = "通道可用：${testSettings.defaultModel}",
                        modelChannelTestOk = true,
                    )
                }
                pushSnackbar("模型通道测试通过")
            }.onFailure { throwable ->
                _uiState.update { current ->
                    current.copy(
                        modelChannelTestStatus = "通道失败：${throwable.message ?: "Unknown error"}",
                        modelChannelTestOk = false,
                    )
                }
                pushSnackbar("模型通道测试失败")
            }
        }
    }

    fun setDefaultModel(model: String) {
        val snapshot = uiState.value
        val nextSettings = when (ModelCatalog.providerFor(model)) {
            ModelProvider.YUNWU -> snapshot.settings.copy(
                baseUrl = YunwuDefaults.baseUrl,
                apiKey = com.linbo.androidassistant.BuildConfig.DEFAULT_YUNWU_API_KEY
                    .ifBlank { snapshot.settings.apiKey },
                defaultModel = model,
                knownModels = ModelCatalog.models,
            )

            ModelProvider.GEMINI -> snapshot.settings.copy(
                baseUrl = GeminiDefaults.baseUrl,
                apiKey = com.linbo.androidassistant.BuildConfig.DEFAULT_GEMINI_API_KEY
                    .ifBlank { snapshot.settings.apiKey },
                defaultModel = model,
                knownModels = ModelCatalog.models,
            )

            ModelProvider.DEEPSEEK -> snapshot.settings.copy(
                baseUrl = DeepSeekDefaults.baseUrl,
                apiKey = com.linbo.androidassistant.BuildConfig.DEFAULT_DEEPSEEK_API_KEY
                    .ifBlank { snapshot.settings.apiKey },
                defaultModel = model,
                knownModels = ModelCatalog.models,
            )

            ModelProvider.MINIMAX -> snapshot.settings.copy(
                baseUrl = MiniMaxDefaults.baseUrl,
                apiKey = com.linbo.androidassistant.BuildConfig.DEFAULT_MINIMAX_API_KEY
                    .ifBlank { snapshot.settings.apiKey },
                defaultModel = model,
                knownModels = ModelCatalog.models,
            )

            ModelProvider.ZHIPU -> snapshot.settings.copy(
                baseUrl = ZhipuDefaults.baseUrl,
                apiKey = com.linbo.androidassistant.BuildConfig.DEFAULT_ZHIPU_API_KEY
                    .ifBlank { snapshot.settings.apiKey },
                defaultModel = model,
                knownModels = ModelCatalog.models,
            )

            ModelProvider.CUSTOM -> snapshot.settings.copy(defaultModel = model)
        }

        viewModelScope.launch {
            settingsRepository.saveSettings(nextSettings)
            _uiState.update {
                it.copy(
                    settings = nextSettings,
                    settingsDraft = SettingsDraft.from(nextSettings),
                )
            }
        }
    }

    fun setAccessMode(mode: AccessMode) {
        viewModelScope.launch {
            settingsRepository.setAccessMode(mode)
        }
    }

    fun useGeminiPreset() {
        val snapshot = uiState.value
        val nextSettings = snapshot.settings.copy(
            baseUrl = YunwuDefaults.baseUrl,
            apiKey = com.linbo.androidassistant.BuildConfig.DEFAULT_YUNWU_API_KEY
                .ifBlank { snapshot.settings.apiKey },
            defaultModel = YunwuDefaults.defaultModel,
            knownModels = ModelCatalog.models,
        )

        viewModelScope.launch {
            settingsRepository.saveSettings(nextSettings)
            _uiState.update {
                it.copy(
                    settings = nextSettings,
                    settingsDraft = SettingsDraft.from(nextSettings),
                )
            }
            pushSnackbar("已切换到 Gemini 预设")
        }
    }

    fun useYunwuPreset() {
        val snapshot = uiState.value
        val nextSettings = snapshot.settings.copy(
            baseUrl = YunwuDefaults.baseUrl,
            apiKey = com.linbo.androidassistant.BuildConfig.DEFAULT_YUNWU_API_KEY
                .ifBlank { snapshot.settings.apiKey },
            defaultModel = YunwuDefaults.defaultModel,
            knownModels = ModelCatalog.models,
        )

        viewModelScope.launch {
            settingsRepository.saveSettings(nextSettings)
            _uiState.update {
                it.copy(
                    settings = nextSettings,
                    settingsDraft = SettingsDraft.from(nextSettings),
                )
            }
            pushSnackbar("已切换到云雾预设")
        }
    }

    fun useDeepSeekPreset() {
        val snapshot = uiState.value
        val nextSettings = snapshot.settings.copy(
            baseUrl = DeepSeekDefaults.baseUrl,
            apiKey = com.linbo.androidassistant.BuildConfig.DEFAULT_DEEPSEEK_API_KEY
                .ifBlank { snapshot.settings.apiKey },
            defaultModel = DeepSeekDefaults.defaultModel,
            knownModels = ModelCatalog.models,
        )

        viewModelScope.launch {
            settingsRepository.saveSettings(nextSettings)
            _uiState.update {
                it.copy(
                    settings = nextSettings,
                    settingsDraft = SettingsDraft.from(nextSettings),
                )
            }
            pushSnackbar("已切换到 DeepSeek 预设")
        }
    }

    fun useMiniMaxPreset() {
        val snapshot = uiState.value
        val nextSettings = snapshot.settings.copy(
            baseUrl = MiniMaxDefaults.baseUrl,
            apiKey = com.linbo.androidassistant.BuildConfig.DEFAULT_MINIMAX_API_KEY
                .ifBlank { snapshot.settings.apiKey },
            defaultModel = MiniMaxDefaults.defaultModel,
            knownModels = ModelCatalog.models,
        )

        viewModelScope.launch {
            settingsRepository.saveSettings(nextSettings)
            _uiState.update {
                it.copy(
                    settings = nextSettings,
                    settingsDraft = SettingsDraft.from(nextSettings),
                )
            }
            pushSnackbar("已切换到 MiniMax 预设")
        }
    }

    fun createNewSession() {
        _uiState.update { state ->
            val session = ConversationSession.fresh()
            state.copy(
                sessions = listOf(session) + state.sessions,
                currentSessionId = session.id,
                composerText = "",
                composerAttachments = emptyList(),
            )
        }
        persistConversations()
    }

    fun selectSession(sessionId: String) {
        _uiState.update { it.copy(currentSessionId = sessionId, currentScreen = AppScreen.CHAT) }
        persistConversations()
    }

    fun archiveCurrentSession() {
        val state = uiState.value
        val session = currentSession(state) ?: return
        val remaining = state.sessions.filterNot { it.id == session.id }
        val fallbackSession = remaining.firstOrNull() ?: ConversationSession.fresh()
        _uiState.update {
            it.copy(
                sessions = if (remaining.isEmpty()) listOf(fallbackSession) else remaining,
                archivedSessions = listOf(session.copy(updatedAt = System.currentTimeMillis())) + it.archivedSessions,
                currentSessionId = fallbackSession.id,
                composerText = "",
                composerAttachments = emptyList(),
                currentScreen = AppScreen.SETTINGS,
            )
        }
        persistConversations()
        pushSnackbar("Chat archived")
    }

    fun restoreArchivedSession(sessionId: String) {
        val state = uiState.value
        val session = state.archivedSessions.firstOrNull { it.id == sessionId } ?: return
        _uiState.update {
            it.copy(
                sessions = listOf(session.copy(updatedAt = System.currentTimeMillis())) + it.sessions,
                archivedSessions = it.archivedSessions.filterNot { archived -> archived.id == sessionId },
                currentSessionId = sessionId,
                currentScreen = AppScreen.CHAT,
            )
        }
        persistConversations()
        pushSnackbar("Chat restored")
    }

    fun deleteArchivedSession(sessionId: String) {
        _uiState.update {
            it.copy(
                archivedSessions = it.archivedSessions.filterNot { session -> session.id == sessionId },
            )
        }
        persistConversations()
        pushSnackbar("Archived chat deleted")
    }

    /** 通过 ID 归档指定会话（侧边栏长按触发） */
    fun archiveSessionById(sessionId: String) {
        val state = uiState.value
        val session = state.sessions.firstOrNull { it.id == sessionId } ?: return
        val remaining = state.sessions.filterNot { it.id == sessionId }
        val fallbackSession = remaining.firstOrNull() ?: ConversationSession.fresh()
        _uiState.update {
            it.copy(
                sessions = if (remaining.isEmpty()) listOf(fallbackSession) else remaining,
                archivedSessions = listOf(session.copy(updatedAt = System.currentTimeMillis())) + it.archivedSessions,
                currentSessionId = if (it.currentSessionId == sessionId) fallbackSession.id else it.currentSessionId,
                composerText = if (it.currentSessionId == sessionId) "" else it.composerText,
                composerAttachments = if (it.currentSessionId == sessionId) emptyList() else it.composerAttachments,
            )
        }
        persistConversations()
        pushSnackbar("对话已归档")
    }

    /** 通过 ID 彻底删除指定会话（侧边栏长按触发） */
    fun deleteSessionById(sessionId: String) {
        val state = uiState.value
        val remaining = state.sessions.filterNot { it.id == sessionId }
        val fallbackSession = remaining.firstOrNull() ?: ConversationSession.fresh()
        _uiState.update {
            it.copy(
                sessions = if (remaining.isEmpty()) listOf(fallbackSession) else remaining,
                currentSessionId = if (it.currentSessionId == sessionId) fallbackSession.id else it.currentSessionId,
                composerText = if (it.currentSessionId == sessionId) "" else it.composerText,
                composerAttachments = if (it.currentSessionId == sessionId) emptyList() else it.composerAttachments,
            )
        }
        persistConversations()
        pushSnackbar("对话已删除")
    }

    fun sendComposerPrompt() {
        val state = uiState.value
        val prompt = state.composerText.trim()
        val attachments = state.composerAttachments
        val apkAttachment = findApkAttachment(attachments)
        val shouldUseLocalTermux = shouldRunLocalTermuxSetup(prompt) && attachments.isEmpty()
        val shouldUseLocalApkUnpack = shouldRunLocalApkUnpack(prompt) &&
            (attachments.isEmpty() || apkAttachment != null)
        val shouldUseLocalTool = shouldUseLocalTermux || shouldUseLocalApkUnpack
        if (!shouldUseLocalTool &&
            attachments.any { it.kind == AttachmentKind.IMAGE } &&
            !ModelCatalog.supportsImages(state.settings.defaultModel)
        ) {
            pushSnackbar("当前模型不支持图片识别，请移除图片或切换到支持视觉的模型。")
            return
        }
        if ((prompt.isBlank() && attachments.isEmpty()) || state.isSending) {
            return
        }

        if (!shouldUseLocalTool && state.settings.baseUrl.isBlank()) {
            pushSnackbar("请先填写模型接口地址")
            return
        }
        if (!shouldUseLocalTool && state.settings.defaultModel.isBlank()) {
            pushSnackbar("请先填写默认模型")
            return
        }
        if (!shouldUseLocalTool && state.settings.apiKey.isBlank()) {
            pushSnackbar("请先填写 API 密钥")
            return
        }

        val userMessage = ConversationMessage(
            role = MessageRole.USER,
            content = prompt.ifBlank { "请分析我上传的附件。" },
            attachments = attachments,
        )

        _uiState.update { current ->
            current.copy(
                composerText = "",
                composerAttachments = emptyList(),
                isSending = true,
                activeToolLabel = null,
                activeToolInput = null,
                sessions = current.sessions.map { session ->
                    if (session.id != current.currentSessionId) {
                        session
                    } else {
                        session.copy(
                            title = if (session.messages.isEmpty()) {
                                prompt.ifBlank { attachments.firstOrNull()?.name ?: "附件分析" }.take(18)
                            } else {
                                session.title
                            },
                            messages = session.messages + userMessage,
                            updatedAt = System.currentTimeMillis(),
                        )
                    }
                },
            )
        }
        persistConversations()

        val snapshot = uiState.value
        val session = currentSession(snapshot) ?: return
        val settings = snapshot.settings

        if (shouldUseLocalTermux) {
            startLocalTermuxSetup(
                sessionId = snapshot.currentSessionId,
                profile = chooseTermuxProfile(prompt),
                accessMode = settings.accessMode,
                workspaceUri = settings.workspaceUri,
                shellPath = settings.shellPath,
            )
            return
        }
        if (shouldUseLocalApkUnpack) {
            startLocalApkUnpack(
                sessionId = snapshot.currentSessionId,
                prompt = prompt,
                apkPathOverride = apkAttachment?.uri,
                accessMode = settings.accessMode,
                workspaceUri = settings.workspaceUri,
                shellPath = settings.shellPath,
            )
            return
        }

        startAgentRun(settings, session)
    }

    fun editUserMessage(messageId: String) {
        val state = uiState.value
        val message = currentSession(state)?.messages
            ?.firstOrNull { it.id == messageId && it.role == MessageRole.USER }
            ?: return
        _uiState.update {
            it.copy(
                composerText = message.content,
                composerAttachments = message.attachments,
            )
        }
        pushSnackbar("已放回输入框，可编辑后重新发送")
    }

    fun retryUserMessage(messageId: String) {
        val state = uiState.value
        if (state.isSending) return
        if (state.settings.baseUrl.isBlank()) {
            pushSnackbar("请先填写模型接口地址")
            return
        }
        if (state.settings.defaultModel.isBlank()) {
            pushSnackbar("请先填写默认模型")
            return
        }
        if (state.settings.apiKey.isBlank()) {
            pushSnackbar("请先填写 API 密钥")
            return
        }

        val session = currentSession(state) ?: return
        val index = session.messages.indexOfFirst { it.id == messageId && it.role == MessageRole.USER }
        if (index < 0) return
        val userMessage = session.messages[index]
        if (userMessage.attachments.any { it.kind == AttachmentKind.IMAGE } &&
            !ModelCatalog.supportsImages(state.settings.defaultModel)
        ) {
            pushSnackbar("当前模型不支持图片识别，请切换到支持视觉的模型后再重试。")
            return
        }

        val trimmedMessages = session.messages.take(index + 1)
        _uiState.update { current ->
            current.copy(
                isSending = true,
                activeToolLabel = null,
                activeToolInput = null,
                sessions = current.sessions.map { item ->
                    if (item.id == session.id) {
                        item.copy(
                            messages = trimmedMessages,
                            updatedAt = System.currentTimeMillis(),
                        )
                    } else {
                        item
                    }
                },
            )
        }
        persistConversations()

        if (shouldRunLocalTermuxSetup(userMessage.content)) {
            startLocalTermuxSetup(
                sessionId = session.id,
                profile = chooseTermuxProfile(userMessage.content),
                accessMode = state.settings.accessMode,
                workspaceUri = state.settings.workspaceUri,
                shellPath = state.settings.shellPath,
            )
            return
        }
        if (shouldRunLocalApkUnpack(userMessage.content)) {
            startLocalApkUnpack(
                sessionId = session.id,
                prompt = userMessage.content,
                apkPathOverride = findApkAttachment(userMessage.attachments)?.uri,
                accessMode = state.settings.accessMode,
                workspaceUri = state.settings.workspaceUri,
                shellPath = state.settings.shellPath,
            )
            return
        }

        startAgentRun(
            state.settings,
            session.copy(
                messages = trimmedMessages,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    private fun shouldRunLocalTermuxSetup(prompt: String): Boolean {
        val text = prompt.lowercase()
        val mentionsTermux = text.contains("termux") || text.contains("terumx")
        if (!mentionsTermux) {
            return false
        }

        if (
            text.contains("\u68c0\u6d4b") ||
            text.contains("\u521d\u59cb\u5316") ||
            text.contains("\u5b89\u88c5") ||
            text.contains("\u914d\u7f6e") ||
            text.contains("\u73af\u5883") ||
            text.contains("\u5de5\u5177\u94fe") ||
            text.contains("check") ||
            text.contains("setup") ||
            text.contains("install") ||
            text.contains("configure")
        ) {
            return true
        }

        val setupSignals = listOf(
            "检测",
            "初始化",
            "安装",
            "配置",
            "环境",
            "工具链",
            "java",
            "npm",
            "npx",
            "node",
            "python",
            "git",
            "ripgrep",
            "rg",
            "clang",
            "gradle",
            "kotlin",
            "linux",
            "debian",
            "ubuntu",
            "proot",
        )
        return setupSignals.any { signal -> text.contains(signal) }
    }

    private fun chooseTermuxProfile(prompt: String): String {
        val text = prompt.lowercase()
        return when {
            listOf("linux", "debian", "ubuntu", "proot", "完整").any { text.contains(it) } -> "linux"
            listOf("apk", "反编译", "解包", "jadx", "apktool").any { text.contains(it) } -> "apk"
            listOf("java", "jdk", "gradle", "kotlin", "npm", "node", "npx").any { text.contains(it) } -> "java_npm"
            listOf("python", "pip").any { text.contains(it) } -> "python"
            else -> "core"
        }
    }

    private fun shouldRunLocalApkUnpack(prompt: String): Boolean {
        val text = prompt.lowercase()
        val asksUnpack = listOf(
            "\u89e3\u5305",
            "\u53cd\u7f16\u8bd1",
            "\u5206\u6790 apk",
            "unpack",
            "decompile",
            "apktool",
            "jadx",
        ).any { signal -> text.contains(signal) }
        val mentionsApk = text.contains(".apk") ||
            text.contains("apk") ||
            text.contains("\u8f6f\u4ef6") ||
            text.contains("\u5b89\u88c5\u5305")
        return asksUnpack && mentionsApk
    }

    private fun findApkAttachment(attachments: List<MessageAttachment>): MessageAttachment? =
        attachments.firstOrNull { attachment ->
            attachment.kind == AttachmentKind.FILE &&
                (attachment.name.endsWith(".apk", ignoreCase = true) ||
                    attachment.mimeType.equals("application/vnd.android.package-archive", ignoreCase = true))
        }

    private fun extractApkPathFromPrompt(prompt: String): String? =
        Regex("""(?i)(?:file://)?/?[^\s"'`，。；;：:]+\.apk""")
            .find(prompt)
            ?.value
            ?.trim()

    private fun startLocalApkUnpack(
        sessionId: String,
        prompt: String,
        apkPathOverride: String? = null,
        accessMode: AccessMode,
        workspaceUri: String?,
        shellPath: String,
    ) {
        if (!accessMode.canWrite) {
            _uiState.update { current ->
                current.copy(
                    isSending = false,
                    activeToolLabel = null,
                    activeToolInput = null,
                    sessions = current.sessions.map { session ->
                        if (session.id != sessionId) {
                            session
                        } else {
                            session.copy(
                                messages = session.messages + ConversationMessage(
                                    role = MessageRole.ASSISTANT,
                                    content = "当前是「${accessMode.label}」，APK 解包需要执行本地 Termux 工具。请先切到「完全访问权限」，然后重试这条消息。",
                                ),
                                updatedAt = System.currentTimeMillis(),
                            )
                        }
                    },
                )
            }
            persistConversations()
            return
        }

        viewModelScope.launch {
            val apkPath = apkPathOverride ?: extractApkPathFromPrompt(prompt) ?: runCatching {
                workspaceUri?.let { uri ->
                    workspaceService.listEntries(uri)
                        .filter { entry -> !entry.isDirectory && entry.name.endsWith(".apk", ignoreCase = true) }
                        .singleOrNull()
                        ?.path
                }
            }.getOrNull()

            if (apkPath.isNullOrBlank()) {
                _uiState.update { current ->
                    current.copy(
                        isSending = false,
                        activeToolLabel = null,
                        activeToolInput = null,
                        sessions = current.sessions.map { session ->
                            if (session.id != sessionId) {
                                session
                            } else {
                                session.copy(
                                    messages = session.messages + ConversationMessage(
                                        role = MessageRole.ASSISTANT,
                                        content = "我已经准备好走本地 APK 解包工具，但当前消息里没有明确的 .apk 路径，工作区根目录里也没有唯一 APK。请先把 APK 放到当前工作区根目录，或直接告诉我 APK 文件名/路径，例如：解包 三国杀武将制作_6.5.1.apk。",
                                    ),
                                    updatedAt = System.currentTimeMillis(),
                                )
                            }
                        },
                    )
                }
                persistConversations()
                return@launch
            }

            val arguments = buildJsonObject {
                put("apk_path", apkPath)
                put("mode", "full")
                put("force", true)
            }.toString()

            _uiState.update { current ->
                current.copy(
                    activeToolLabel = "unpack_apk",
                    activeToolInput = arguments,
                )
            }

            val toolCall = ToolCall(
                id = "local-apk-unpack-${System.currentTimeMillis()}",
                type = "function",
                function = ToolFunctionCall(
                    name = "unpack_apk",
                    arguments = arguments,
                ),
            )

            emitEditorToolStart(toolCall)
            runCatching {
                toolRegistry.execute(
                    toolCall = toolCall,
                    workspaceUri = workspaceUri,
                    accessMode = accessMode,
                    shellPath = shellPath,
                )
            }.onSuccess { result ->
                emitEditorToolResult(
                    settings = uiState.value.settings,
                    toolCall = toolCall,
                    result = result,
                )
                val unpackOutputDir = extractApkOutputDir(result.output, result.summary)
                val unpackWorkspaceUri = unpackOutputDir?.let { "file://$it" }
                val unpackWorkspaceName = unpackOutputDir
                    ?.let { File(it).name.ifBlank { "APK 解包工程" } }
                    ?: "APK 解包工程"
                if (!unpackWorkspaceUri.isNullOrBlank()) {
                    settingsRepository.setWorkspace(unpackWorkspaceUri, unpackWorkspaceName)
                }
                val assistantText = buildString {
                    append(result.summary.ifBlank { "APK 解包流程已结束。" })
                    append("\n\n")
                    append("这次我让 Linodx 直接走本地 unpack_apk，没有等待模型先返回工具调用。上面的命令卡片会显示输出目录、stdout/stderr 和缺失工具。")
                }
                _uiState.update { current ->
                    val nextSettings = if (!unpackWorkspaceUri.isNullOrBlank()) {
                        current.settings.copy(
                            workspaceUri = unpackWorkspaceUri,
                            workspaceName = unpackWorkspaceName,
                        )
                    } else {
                        current.settings
                    }
                    current.copy(
                        isSending = false,
                        activeToolLabel = null,
                        activeToolInput = null,
                        settings = nextSettings,
                        settingsDraft = SettingsDraft.from(nextSettings),
                        fileBrowserPath = "",
                        fileEntries = emptyList(),
                        ideWorkspacePath = unpackOutputDir ?: current.ideWorkspacePath,
                        ideInitialFile = null,
                        sessions = current.sessions.map { session ->
                            if (session.id != sessionId) {
                                session
                            } else {
                                session.copy(
                                    messages = session.messages + ConversationMessage(
                                        role = MessageRole.TOOL,
                                        label = result.name,
                                        content = result.output,
                                    ) + ConversationMessage(
                                        role = MessageRole.ASSISTANT,
                                        content = assistantText,
                                    ),
                                    updatedAt = System.currentTimeMillis(),
                                )
                            }
                        },
                    )
                }
                if (!unpackOutputDir.isNullOrBlank()) {
                    refreshWorkspace(path = "", silent = true)
                }
                persistConversations()
            }.onFailure { throwable ->
                Log.e(TAG, "Local APK unpack failed", throwable)
                appendCurrentTerminalLines(
                    lines = listOf(
                        HostTerminalLine(
                            text = "APK 解包失败: ${throwable.message ?: "Unknown error"}",
                            isError = true,
                        ),
                    ),
                    defaultKind = TerminalLineKind.STDERR,
                )
                _uiState.update { current ->
                    current.copy(
                        isSending = false,
                        activeToolLabel = null,
                        activeToolInput = null,
                        sessions = current.sessions.map { session ->
                            if (session.id != sessionId) {
                                session
                            } else {
                                session.copy(
                                    messages = session.messages + ConversationMessage(
                                        role = MessageRole.ASSISTANT,
                                        content = "APK 解包失败：${throwable.message ?: "Unknown error"}",
                                    ),
                                    updatedAt = System.currentTimeMillis(),
                                )
                            }
                        },
                    )
                }
                pushSnackbar("APK 解包失败：${throwable.message ?: "Unknown error"}")
                persistConversations()
            }
        }
    }

    private fun startLocalTermuxSetup(
        sessionId: String,
        profile: String,
        accessMode: AccessMode,
        workspaceUri: String?,
        shellPath: String,
    ) {
        if (!accessMode.canWrite) {
            _uiState.update { current ->
                current.copy(
                    isSending = false,
                    activeToolLabel = null,
                    activeToolInput = null,
                    sessions = current.sessions.map { session ->
                        if (session.id != sessionId) {
                            session
                        } else {
                            session.copy(
                                messages = session.messages + ConversationMessage(
                                    role = MessageRole.ASSISTANT,
                                    content = "当前是「${accessMode.label}」，Termux 初始化需要执行本地命令。请先切到「完全访问权限」，然后重试这条消息。",
                                ),
                                updatedAt = System.currentTimeMillis(),
                            )
                        }
                    },
                )
            }
            persistConversations()
            return
        }

        val arguments = buildJsonObject {
            put("profile", profile)
        }.toString()

        _uiState.update { current ->
            current.copy(
                activeToolLabel = "setup_termux_coding_environment",
                activeToolInput = arguments,
            )
        }

        viewModelScope.launch {
            val toolCall = ToolCall(
                id = "local-termux-setup-${System.currentTimeMillis()}",
                type = "function",
                function = ToolFunctionCall(
                    name = "setup_termux_coding_environment",
                    arguments = arguments,
                ),
            )

            emitEditorToolStart(toolCall)
            runCatching {
                toolRegistry.execute(
                    toolCall = toolCall,
                    workspaceUri = workspaceUri,
                    accessMode = accessMode,
                    shellPath = shellPath,
                )
            }.onSuccess { result ->
                emitEditorToolResult(
                    settings = uiState.value.settings,
                    toolCall = toolCall,
                    result = result,
                )
                val assistantText = buildString {
                    append(result.summary.ifBlank { "Termux 环境处理完成。" })
                    append("\n\n")
                    append("这次我让 Linodx 直接走本地 Termux 工具链执行，没有先等待模型返回工具调用。")
                    append("如果仍提示 RUN_COMMAND 或工具链不可用，请把工具卡片里的命令复制到 Termux 里运行一次，再回到 Linodx 重试。")
                }
                _uiState.update { current ->
                    current.copy(
                        isSending = false,
                        activeToolLabel = null,
                        activeToolInput = null,
                        sessions = current.sessions.map { session ->
                            if (session.id != sessionId) {
                                session
                            } else {
                                session.copy(
                                    messages = session.messages + ConversationMessage(
                                        role = MessageRole.TOOL,
                                        label = result.name,
                                        content = result.output,
                                    ) + ConversationMessage(
                                        role = MessageRole.ASSISTANT,
                                        content = assistantText,
                                    ),
                                    updatedAt = System.currentTimeMillis(),
                                )
                            }
                        },
                    )
                }
                persistConversations()
            }.onFailure { throwable ->
                Log.e(TAG, "Local Termux setup failed", throwable)
                appendCurrentTerminalLines(
                    lines = listOf(
                        HostTerminalLine(
                            text = "Termux 配置失败: ${throwable.message ?: "Unknown error"}",
                            isError = true,
                        ),
                    ),
                    defaultKind = TerminalLineKind.STDERR,
                )
                _uiState.update { current ->
                    current.copy(
                        isSending = false,
                        activeToolLabel = null,
                        activeToolInput = null,
                        sessions = current.sessions.map { session ->
                            if (session.id != sessionId) {
                                session
                            } else {
                                session.copy(
                                    messages = session.messages + ConversationMessage(
                                        role = MessageRole.ASSISTANT,
                                        content = "Termux 本地初始化失败：${throwable.message ?: "Unknown error"}",
                                    ),
                                    updatedAt = System.currentTimeMillis(),
                                )
                            }
                        },
                    )
                }
                pushSnackbar("Termux 初始化失败：${throwable.message ?: "Unknown error"}")
                persistConversations()
            }
        }
    }

    private fun startAgentRun(
        settings: com.linbo.androidassistant.model.AssistantSettings,
        session: ConversationSession,
    ) {
        viewModelScope.launch {
            runCatching {
                val runtimeSettings = settings.copy(
                    systemPrompt = settings.systemPrompt.trim() + buildResourceRuntimeWorkspaceContext(uiState.value),
                )
                Log.d(TAG, "Sending prompt to ${runtimeSettings.defaultModel} at ${runtimeSettings.baseUrl}")
                agentRuntime.run(
                    settings = runtimeSettings,
                    session = session,
                    conversation = session.messages,
                    onToolStart = { toolCall ->
                        _uiState.update { current ->
                            current.copy(
                                activeToolLabel = toolCall.function.name,
                                activeToolInput = toolCall.function.arguments,
                            )
                        }
                        emitEditorToolStart(toolCall)
                    },
                    onToolEvent = { toolCall, result, toolMessage ->
                        emitEditorToolResult(
                            settings = runtimeSettings,
                            toolCall = toolCall,
                            result = result,
                        )
                        _uiState.update { current ->
                            current.copy(
                                activeToolLabel = null,
                                activeToolInput = null,
                                sessions = current.sessions.map { entry ->
                                    if (entry.id != session.id) {
                                        entry
                                    } else {
                                        applyToolResultToSession(entry, result, toolMessage)
                                    }
                                },
                            )
                        }
                        persistConversations()
                    },
                )
            }.onSuccess { result ->
                _uiState.update { current ->
                    current.copy(
                        isSending = false,
                        activeToolLabel = null,
                        activeToolInput = null,
                        sessions = current.sessions.map { entry ->
                            if (entry.id != session.id) {
                                entry
                            } else {
                                entry.copy(
                                    messages = entry.messages + result.assistantMessage,
                                    updatedAt = System.currentTimeMillis(),
                                )
                            }
                        },
                    )
                }
                persistConversations()
            }.onFailure { throwable ->
                Log.e(TAG, "Agent request failed", throwable)
                _uiState.update { current ->
                    current.copy(
                        isSending = false,
                        activeToolLabel = null,
                        activeToolInput = null,
                        sessions = current.sessions.map { entry ->
                            if (entry.id != session.id) {
                                entry
                            } else {
                                entry.copy(
                                    messages = entry.messages + ConversationMessage(
                                        role = MessageRole.ASSISTANT,
                                        content = "Request failed: ${throwable.message ?: "Unknown error"}",
                                    ),
                                    updatedAt = System.currentTimeMillis(),
                                )
                            }
                        },
                    )
                }
                pushSnackbar("Request failed: ${throwable.message ?: "Unknown error"}")
                persistConversations()
            }
        }
    }

    /*
    private fun buildRuntimeWorkspaceContext(state: AssistantUiState): String {
        val workspaceUri = state.settings.workspaceUri.orEmpty()
        val workspaceName = state.settings.workspaceName.ifBlank { "当前工作区" }
        val ideWorkspacePath = state.ideWorkspacePath.orEmpty()
        val effectiveWorkspacePath = ideWorkspacePath.ifBlank {
            extractFileSystemPath(workspaceUri).orEmpty()
        }
        if (workspaceUri.isBlank() && effectiveWorkspacePath.isBlank()) {
            return ""
        }

        val apkProjectDir = detectApkProjectDir(effectiveWorkspacePath)
        val hasApkProject = apkProjectDir != null
        val currentProjectDir = apkProjectDir ?: effectiveWorkspacePath.takeIf { it.isNotBlank() }
        val currentProjectLabel = currentProjectDir ?: workspaceName

        return buildString {
            appendLine()
            appendLine()
            appendLine("当前运行时工作区：")
            appendLine("- 工作区名称：$workspaceName")
            if (workspaceUri.isNotBlank()) {
                appendLine("- 工作区 URI：$workspaceUri")
            }
            if (effectiveWorkspacePath.isNotBlank()) {
                appendLine("- 编辑器工作区路径：$effectiveWorkspacePath")
            }
            if (hasApkProject) {
                appendLine("- 当前 APK 工程目录：$apkProjectDir")
                appendLine("- 这个目录已经是解包后的 APK 工程。后续若要继续分析、搜索、读取、修改、重打包，请直接对这个 project_dir 调用 inspect_apk_project、search_apk_project、read_apk_project_file、patch_apk_project_file、rebuild_sign_apk。")
                appendLine("- 不要再要求用户手动切换到解包目录，也不要把当前工作区误判成之前的单文件或 app.js。")
                appendLine("- APK 工作流只检查并补齐最小必要工具：unzip、apktool、java、apksigner。不要因为缺少 cmake、ninja、gradle、kotlin 就阻断 APK 解包、修改、签名。")
            } else if (currentProjectDir != null) {
                appendLine("- 当前工程目录：$currentProjectDir")
            }
            appendLine("- 如果当前已有可用工程目录，优先直接在该目录内完成工作，不要让用户重复提供目录、工作区或文件树。")
            appendLine("- 如果用户要求修改后重新打包并签名 APK，默认目标就是当前 APK 工程目录：$currentProjectLabel")
        }
    }

    */

    private fun buildRuntimeWorkspaceContext(state: AssistantUiState): String {
        val workspaceUri = state.settings.workspaceUri.orEmpty()
        val workspaceName = state.settings.workspaceName
            ?.ifBlank { "当前工作区" }
            ?: "当前工作区"
        val ideWorkspacePath = state.ideWorkspacePath.orEmpty()
        val effectiveWorkspacePath = ideWorkspacePath.ifBlank {
            extractFileSystemPath(workspaceUri).orEmpty()
        }
        if (workspaceUri.isBlank() && effectiveWorkspacePath.isBlank()) {
            return ""
        }

        val apkProjectDir = detectApkProjectDir(effectiveWorkspacePath)
        val currentProjectDir = apkProjectDir ?: effectiveWorkspacePath.takeIf { it.isNotBlank() }
        val currentProjectLabel = currentProjectDir ?: workspaceName

        return buildString {
            appendLine()
            appendLine()
            appendLine("当前运行时工作区：")
            appendLine("- 工作区名称：$workspaceName")
            if (workspaceUri.isNotBlank()) {
                appendLine("- 工作区 URI：$workspaceUri")
            }
            if (effectiveWorkspacePath.isNotBlank()) {
                appendLine("- 编辑器工作区路径：$effectiveWorkspacePath")
            }
            if (!apkProjectDir.isNullOrBlank()) {
                appendLine("- 当前 APK 工程目录：$apkProjectDir")
                appendLine("- 这个目录已经是解包后的 APK 工程。后续继续直接对这个 project_dir 调用 inspect_apk_project、search_apk_project、read_apk_project_file、patch_apk_project_file、rebuild_sign_apk。")
                appendLine("- 不要再要求用户手动切到解包目录，也不要把当前工作区误判成之前的单文件或 app.js。")
                appendLine("- APK 工作流只检查并补齐最小必要工具：unzip、apktool、java、apksigner。不要因为缺少 cmake、ninja、gradle、kotlin 就阻断 APK 解包、修改、签名。")
            } else if (!currentProjectDir.isNullOrBlank()) {
                appendLine("- 当前工程目录：$currentProjectDir")
            }
            appendLine("- 如果当前已有可用工程目录，优先直接在该目录内完成工作，不要让用户重复提供目录、工作区或文件树。")
            appendLine("- 如果用户要求修改后重新打包并签名 APK，默认目标就是当前 APK 工程目录：$currentProjectLabel")
        }
    }

    private fun detectApkProjectDir(candidatePath: String?): String? {
        val basePath = candidatePath?.trim().orEmpty()
        if (basePath.isBlank()) {
            return null
        }

        val base = runCatching { File(basePath).absoluteFile }.getOrNull() ?: return null
        val directManifest = File(base, "apktool/AndroidManifest.xml")
        if (directManifest.exists()) {
            return base.absolutePath
        }

        val nestedManifest = File(base, "AndroidManifest.xml")
        if (nestedManifest.exists() && File(base, "res").exists()) {
            return base.absolutePath
        }

        return null
    }

    private fun buildResourceRuntimeWorkspaceContext(state: AssistantUiState): String {
        val resourceWorkspace = state.resourceWorkspace
        val workspaceUri = resourceWorkspace?.sourceUri.orEmpty().ifBlank {
            state.settings.workspaceUri.orEmpty()
        }
        val workspaceName = resourceWorkspace?.displayName
            ?.ifBlank { state.settings.workspaceName.orEmpty() }
            .orEmpty()
            .ifBlank { "当前工作区" }
        val effectiveWorkspacePath = resourceWorkspace?.effectiveBrowsePath.orEmpty().ifBlank {
            state.ideWorkspacePath.orEmpty().ifBlank {
                extractFileSystemPath(workspaceUri).orEmpty()
            }
        }
        if (workspaceUri.isBlank() && effectiveWorkspacePath.isBlank()) {
            return ""
        }

        val apkProjectDir = resourceWorkspace?.apkProjectDir
            ?: detectApkProjectDir(effectiveWorkspacePath)
        val currentProjectDir = apkProjectDir ?: effectiveWorkspacePath.takeIf { it.isNotBlank() }
        val currentProjectLabel = currentProjectDir ?: workspaceName

        return buildString {
            appendLine()
            appendLine()
            appendLine("当前运行时工作区：")
            appendLine("- 工作区名称：$workspaceName")
            if (workspaceUri.isNotBlank()) {
                appendLine("- 工作区 URI：$workspaceUri")
            }
            if (effectiveWorkspacePath.isNotBlank()) {
                appendLine("- 工作区路径：$effectiveWorkspacePath")
            }
            resourceWorkspace?.let {
                appendLine("- 工作区模式：${it.currentMode.name}")
            }
            if (!apkProjectDir.isNullOrBlank()) {
                appendLine("- 当前 APK 工程目录：$apkProjectDir")
                appendLine("- 后续请直接围绕这个 project_dir 继续 search/read/patch/rebuild_sign，不要再要求用户手动切换工作区。")
                appendLine("- APK 工作流只需要最小必需工具：unzip、apktool、java、apksigner。不要再因为缺少 cmake、ninja、gradle、kotlin 阻断 APK 主链。")
            } else if (!currentProjectDir.isNullOrBlank()) {
                appendLine("- 当前工程目录：$currentProjectDir")
            }
            appendLine("- 如果当前已经有可用工程目录，请直接在该目录内完成工作，不要要求用户重复提供目录、文件树或重新切工作区。")
            appendLine("- 如果用户要求修改后重新打包并签名 APK，默认目标就是当前 APK 工程目录：$currentProjectLabel")
        }
    }

    private suspend fun applyConnectedResourceWorkspace(
        connected: ConnectedResourceWorkspace,
        workspaceUri: String,
        workspaceName: String,
        snackbarMessage: String? = null,
        autoUnpackApk: Boolean = false,
    ) {
        settingsRepository.setWorkspace(workspaceUri, workspaceName)
        val preview = connected.preview
        val previewContent = preview?.textContent.orEmpty()
        val initialTextFile = preview?.takeIf { it.kind == ResourcePreviewKind.TEXT }?.path

        _uiState.update { state ->
            val nextSettings = state.settings.copy(
                workspaceUri = workspaceUri,
                workspaceName = workspaceName,
            )
            state.copy(
                settings = nextSettings,
                settingsDraft = SettingsDraft.from(nextSettings),
                fileBrowserPath = connected.workspace.effectiveBrowsePath,
                fileEntries = resourceNodesToEntries(connected.nodes),
                currentEditorPath = preview?.path,
                currentEditorContent = previewContent,
                currentEditorOriginalContent = preview?.originalTextContent ?: previewContent,
                ideWorkspacePath = connected.editorBinding.workspacePath,
                ideInitialFile = initialTextFile ?: connected.editorBinding.initialFile,
                resourceWorkspace = connected.workspace,
                resourceNodes = connected.nodes,
                resourcePreview = preview,
                resourcePanelState = ResourcePanelState(),
                resourceNodesLoading = false,
                apkTaskState = if (connected.workspace.currentMode == ResourceMode.APK_CONTAINER) {
                    ApkTaskState(
                        title = "APK 工程准备中",
                        status = "待解包",
                        command = "apktool / jadx / unzip",
                        message = "已接入 APK 资源工作台，准备自动解包并切换到工程模式。",
                        running = false,
                    )
                } else {
                    state.apkTaskState?.takeUnless { it.running }
                },
                installedAppPickerVisible = false,
            )
        }

        EditorHostBridge.emit(
            EditorHostEvent.SetWorkspace(
                workspacePath = connected.editorBinding.workspacePath,
                initialFile = initialTextFile ?: connected.editorBinding.initialFile,
            ),
        )
        if (!initialTextFile.isNullOrBlank()) {
            EditorHostBridge.emit(EditorHostEvent.OpenFile(filePath = initialTextFile))
        }
        bindCurrentTerminalWorkspace(
            connected.workspace.apkProjectDir
                ?: connected.workspace.localMirrorPath
                ?: connected.editorBinding.workspacePath,
        )
        snackbarMessage?.let(::pushSnackbar)

        if (autoUnpackApk && connected.workspace.currentMode == ResourceMode.APK_CONTAINER) {
            startAutomaticApkUnpack(
                workspace = connected.workspace,
                workspaceUri = workspaceUri,
                workspaceName = workspaceName,
            )
        }
    }

    private fun startAutomaticApkUnpack(
        workspace: ResourceWorkspaceState,
        workspaceUri: String,
        workspaceName: String,
    ) {
        val apkPath = workspace.apkFilePath ?: return
        _uiState.update {
            it.copy(
                apkTaskState = ApkTaskState(
                    title = "正在解包 APK",
                    status = "运行中",
                    command = "apktool / jadx / unzip",
                    message = "Linodx 正在后台自动解包并建立 APK 工程索引。",
                    running = true,
                ),
            )
        }
        viewModelScope.launch {
            runCatching {
                workspaceService.unpackApk(
                    workspaceUri = workspace.sourceUri ?: workspaceUri,
                    apkPath = apkPath,
                    outputDir = null,
                    mode = "full",
                    force = true,
                )
            }.onSuccess { unpackResult ->
                val outputDir = unpackResult.outputDir
                if (outputDir.isNullOrBlank()) {
                    _uiState.update {
                        it.copy(
                            apkTaskState = ApkTaskState(
                                title = "APK 自动解包失败",
                                status = "失败",
                                command = "apktool / jadx / unzip",
                                message = "Termux 已返回，但没有给出解包输出目录。",
                                stdout = unpackResult.stdout,
                                stderr = unpackResult.stderr,
                                running = false,
                            ),
                        )
                    }
                    return@onSuccess
                }

                val projectWorkspace = workspaceService.connectApkProjectWorkspace(
                    projectDir = outputDir,
                    displayName = workspaceName,
                    sourceUri = workspace.sourceUri ?: workspaceUri,
                    apkFilePath = apkPath,
                )
                applyConnectedResourceWorkspace(
                    connected = projectWorkspace,
                    workspaceUri = "file://$outputDir",
                    workspaceName = workspaceName,
                    autoUnpackApk = false,
                )
                _uiState.update {
                    it.copy(
                        apkTaskState = ApkTaskState(
                            title = "APK 已切换到工程模式",
                            status = "完成",
                            command = "apktool / jadx / unzip",
                            outputDir = outputDir,
                            message = "解包完成，资源工作台已自动切换到 APK 工程目录。",
                            stdout = unpackResult.stdout,
                            stderr = unpackResult.stderr,
                            running = false,
                        ),
                    )
                }
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(
                        apkTaskState = ApkTaskState(
                            title = "APK 自动解包失败",
                            status = "失败",
                            command = "apktool / jadx / unzip",
                            message = throwable.message ?: "Unknown error",
                            stderr = throwable.stackTraceToString(),
                            running = false,
                        ),
                    )
                }
                pushSnackbar("APK 自动解包失败：${throwable.message ?: "Unknown error"}")
            }
        }
    }

    fun onWorkspacePicked(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val connected = workspaceService.connectFolderWorkspace(uri)
                Triple(connected.workspace.displayName, uri.toString(), connected)
            }.onSuccess { (name, workspaceUri, connected) ->
                applyConnectedResourceWorkspace(
                    connected = connected,
                    workspaceUri = workspaceUri,
                    workspaceName = name,
                    snackbarMessage = "工作区已连接：$name",
                )
            }.onFailure { throwable ->
                pushSnackbar(throwable.message ?: "连接工作区失败")
            }
        }
    }

    fun onWorkspaceFilePicked(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val connected = workspaceService.connectFileWorkspace(uri)
                Triple(connected.workspace.displayName, uri.toString(), connected)
            }.onSuccess { (name, workspaceUri, connected) ->
                applyConnectedResourceWorkspace(
                    connected = connected,
                    workspaceUri = workspaceUri,
                    workspaceName = name,
                    snackbarMessage = "文件工作区已连接：$name",
                    autoUnpackApk = connected.workspace.currentMode == ResourceMode.APK_CONTAINER,
                )
            }.onFailure { throwable ->
                pushSnackbar(throwable.message ?: "连接文件工作区失败")
            }
        }
    }

    fun useDeviceStorageWorkspace() {
        viewModelScope.launch {
            runCatching {
                workspaceService.connectDirectoryPathWorkspace(
                    path = "/sdcard",
                    displayName = "手机存储 /sdcard",
                )
            }.onSuccess { connected ->
                applyConnectedResourceWorkspace(
                    connected = connected,
                    workspaceUri = "file:///sdcard",
                    workspaceName = connected.workspace.displayName,
                    snackbarMessage = "已使用手机存储 /sdcard",
                )
            }.onFailure { throwable ->
                pushSnackbar(throwable.message ?: "连接手机存储失败")
            }
        }
    }

    fun showInstalledAppPicker() {
        _uiState.update {
            it.copy(
                installedAppPickerVisible = true,
                isLoadingInstalledApps = true,
                installedAppsQuery = "",
            )
        }
        viewModelScope.launch {
            runCatching {
                workspaceService.listInstalledApps()
            }.onSuccess { apps ->
                _uiState.update { state ->
                    state.copy(
                        installedApps = apps,
                        isLoadingInstalledApps = false,
                    )
                }
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(
                        isLoadingInstalledApps = false,
                        installedApps = emptyList(),
                    )
                }
                pushSnackbar(throwable.message ?: "Failed to load installed apps")
            }
        }
    }

    fun dismissInstalledAppPicker() {
        _uiState.update {
            it.copy(
                installedAppPickerVisible = false,
                installedAppsQuery = "",
            )
        }
    }

    fun updateInstalledAppQuery(query: String) {
        _uiState.update {
            it.copy(
                installedAppsQuery = query,
                isLoadingInstalledApps = true,
            )
        }
        viewModelScope.launch {
            runCatching {
                workspaceService.listInstalledApps(query)
            }.onSuccess { apps ->
                _uiState.update { state ->
                    state.copy(
                        installedApps = apps,
                        isLoadingInstalledApps = false,
                    )
                }
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(isLoadingInstalledApps = false)
                }
                pushSnackbar(throwable.message ?: "Failed to filter installed apps")
            }
        }
    }

    fun useInstalledAppWorkspace(entry: InstalledAppEntry) {
        viewModelScope.launch {
            runCatching {
                workspaceService.connectInstalledAppWorkspace(entry)
            }.onSuccess { connected ->
                applyConnectedResourceWorkspace(
                    connected = connected,
                    workspaceUri = connected.workspace.sourceUri ?: "file://${entry.apkPath}",
                    workspaceName = connected.workspace.displayName,
                    snackbarMessage = "已连接应用 APK：${entry.label}",
                    autoUnpackApk = true,
                )
            }.onFailure { throwable ->
                pushSnackbar(throwable.message ?: "连接已安装应用失败")
            }
        }
    }

    private suspend fun reconnectResourceWorkspaceFromSettings(
        workspaceUri: String,
        workspaceName: String,
    ): Triple<ResourceWorkspaceState, List<ResourceNode>, ResourcePreviewState?> {
        val parsed = Uri.parse(workspaceUri)
        val connected = when {
            parsed.scheme.equals("file", ignoreCase = true) -> {
                val file = File(parsed.path ?: "")
                when {
                    file.isDirectory -> workspaceService.connectDirectoryPathWorkspace(
                        path = file.absolutePath,
                        displayName = workspaceName.ifBlank { file.name.ifBlank { "工作区" } },
                        sourceUri = workspaceUri,
                    )

                    else -> workspaceService.connectFileWorkspace(parsed)
                }
            }

            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N &&
                DocumentsContract.isTreeUri(parsed) -> workspaceService.connectFolderWorkspace(parsed)

            else -> workspaceService.connectFileWorkspace(parsed)
        }
        return Triple(connected.workspace, connected.nodes, connected.preview)
    }

    fun refreshWorkspace(path: String? = null, silent: Boolean = false) {
        val state = uiState.value
        val workspace = state.resourceWorkspace
        val workspaceUri = state.settings.workspaceUri
        if (workspace == null && workspaceUri.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    fileEntries = emptyList(),
                    fileBrowserPath = "",
                    currentEditorPath = null,
                    currentEditorContent = "",
                    currentEditorOriginalContent = "",
                    isLoadingFiles = false,
                    resourceWorkspace = null,
                    resourceNodes = emptyList(),
                    resourcePreview = null,
                    resourceNodesLoading = false,
                    apkTaskState = null,
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                isLoadingFiles = true,
                resourceNodesLoading = true,
            )
        }

        viewModelScope.launch {
            runCatching {
                if (workspace != null) {
                    val targetPath = path ?: workspace.effectiveBrowsePath
                    val nextWorkspace = workspace.copy(currentPath = targetPath)
                    Triple(
                        nextWorkspace,
                        workspaceService.refreshResourceNodes(nextWorkspace, targetPath),
                        state.resourcePreview?.takeIf { preview ->
                            preview.path.startsWith(targetPath) || preview.path == targetPath
                        },
                    )
                } else {
                    reconnectResourceWorkspaceFromSettings(
                        workspaceUri = workspaceUri.orEmpty(),
                        workspaceName = state.settings.workspaceName.orEmpty(),
                    )
                }
            }.onSuccess { (nextWorkspace, nodes, preview) ->
                _uiState.update {
                    it.copy(
                        fileBrowserPath = nextWorkspace.effectiveBrowsePath,
                        fileEntries = resourceNodesToEntries(nodes),
                        isLoadingFiles = false,
                        currentEditorPath = preview?.path,
                        currentEditorContent = preview?.textContent.orEmpty(),
                        currentEditorOriginalContent = preview?.originalTextContent
                            ?: preview?.textContent.orEmpty(),
                        resourceWorkspace = nextWorkspace,
                        resourceNodes = nodes,
                        resourcePreview = preview,
                        resourceNodesLoading = false,
                    )
                }
                EditorHostBridge.tryEmit(EditorHostEvent.RefreshWorkspace)
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(
                        isLoadingFiles = false,
                        resourceNodesLoading = false,
                    )
                }
                if (!silent) {
                    pushSnackbar(throwable.message ?: "刷新资源工作台失败")
                }
            }
        }
    }

    fun openDirectory(path: String) {
        val currentWorkspace = uiState.value.resourceWorkspace
        val shouldConnectStandaloneDirectory = path.startsWith("/") && (
            currentWorkspace == null ||
                currentWorkspace.currentMode == ResourceMode.APK_CONTAINER
            )
        if (shouldConnectStandaloneDirectory) {
            viewModelScope.launch {
                runCatching {
                    val connected = workspaceService.connectDirectoryPathWorkspace(
                        path = path,
                        displayName = File(path).name.ifBlank { path },
                    )
                    Triple(connected, "file://$path", connected.workspace.displayName)
                }.onSuccess { (connected, workspaceUri, workspaceName) ->
                    applyConnectedResourceWorkspace(
                        connected = connected,
                        workspaceUri = workspaceUri,
                        workspaceName = workspaceName,
                        snackbarMessage = "已切换到 ${connected.workspace.displayName}",
                    )
                }.onFailure { throwable ->
                    pushSnackbar(throwable.message ?: "打开目录失败")
                }
            }
            return
        }
        refreshWorkspace(path = path)
    }

    fun openApkWorkspace(path: String) {
        viewModelScope.launch {
            runCatching {
                val file = File(path)
                require(file.exists() && file.isFile) { "目标文件不存在: $path" }
                val uri = Uri.fromFile(file)
                val connected = workspaceService.connectFileWorkspace(uri)
                Triple(connected, uri.toString(), file.nameWithoutExtension.ifBlank { file.name })
            }.onSuccess { (connected, workspaceUri, workspaceName) ->
                applyConnectedResourceWorkspace(
                    connected = connected,
                    workspaceUri = workspaceUri,
                    workspaceName = workspaceName,
                    snackbarMessage = "已接入 ${File(path).name}",
                    autoUnpackApk = connected.workspace.currentMode == ResourceMode.APK_CONTAINER,
                )
                _uiState.update { it.copy(currentScreen = AppScreen.FILES) }
            }.onFailure { throwable ->
                pushSnackbar(throwable.message ?: "接入 APK 失败")
            }
        }
    }

    fun openFile(path: String) {
        val workspace = uiState.value.resourceWorkspace ?: return
        val node = uiState.value.resourceNodes.firstOrNull { it.path == path }
        if (node?.isDirectory == true || node?.type == ResourceType.DIRECTORY) {
            openDirectory(path)
            return
        }
        _uiState.update {
            it.copy(
                isLoadingFiles = true,
                resourceNodesLoading = true,
            )
        }

        viewModelScope.launch {
            runCatching {
                workspaceService.openResourceNode(workspace, path)
            }.onSuccess { preview ->
                _uiState.update {
                    it.copy(
                        currentEditorPath = preview.path,
                        currentEditorContent = preview.textContent.orEmpty(),
                        currentEditorOriginalContent = preview.originalTextContent
                            ?: preview.textContent.orEmpty(),
                        isLoadingFiles = false,
                        ideInitialFile = preview.path.takeIf { preview.kind == ResourcePreviewKind.TEXT },
                        resourcePreview = preview,
                        resourceNodesLoading = false,
                    )
                }
                if (preview.kind == ResourcePreviewKind.TEXT && File(preview.path).exists()) {
                    EditorHostBridge.emit(EditorHostEvent.OpenFile(filePath = preview.path))
                }
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(
                        isLoadingFiles = false,
                        resourceNodesLoading = false,
                    )
                }
                pushSnackbar(throwable.message ?: "打开资源失败")
            }
        }
    }

    fun updateEditorContent(content: String) {
        _uiState.update {
            val preview = it.resourcePreview
            it.copy(
                currentEditorContent = content,
                resourcePreview = if (preview?.editable == true) {
                    preview.copy(textContent = content)
                } else {
                    preview
                },
            )
        }
    }

    fun navigateFilesBack() {
        val state = uiState.value
        if (state.resourcePreview != null) {
            _uiState.update {
                it.copy(
                    currentEditorPath = null,
                    currentEditorContent = "",
                    currentEditorOriginalContent = "",
                    resourcePreview = null,
                )
            }
            return
        }

        val workspace = state.resourceWorkspace ?: return
        val currentPath = workspace.effectiveBrowsePath
        val rootPath = when (workspace.currentMode) {
            ResourceMode.APK_CONTAINER -> ""
            ResourceMode.APK_PROJECT -> workspace.apkProjectDir ?: workspace.localMirrorPath
            ResourceMode.BROWSE -> workspace.localMirrorPath
        }
        if (currentPath.isBlank() || currentPath == rootPath) {
            return
        }

        val parent = when (workspace.currentMode) {
            ResourceMode.APK_CONTAINER -> currentPath.substringBeforeLast('/', "")
            ResourceMode.APK_PROJECT,
            ResourceMode.BROWSE,
            -> File(currentPath).parentFile?.absolutePath ?: rootPath
        }
        refreshWorkspace(parent)
    }

    fun saveCurrentFile() {
        val state = uiState.value
        val workspace = state.resourceWorkspace
        val preview = state.resourcePreview
        if (workspace == null || preview == null || !preview.editable) {
            pushSnackbar("当前没有可保存的文本文件")
            return
        }

        _uiState.update { it.copy(isSavingFile = true) }
        viewModelScope.launch {
            runCatching {
                workspaceService.writeResourcePreview(
                    workspace = workspace,
                    preview = preview,
                    content = state.currentEditorContent,
                )
            }.onSuccess {
                _uiState.update {
                    val updatedPreview = it.resourcePreview?.copy(
                        textContent = it.currentEditorContent,
                        originalTextContent = it.currentEditorContent,
                    )
                    it.copy(
                        isSavingFile = false,
                        currentEditorOriginalContent = it.currentEditorContent,
                        resourcePreview = updatedPreview,
                    )
                }
                pushSnackbar("文件已保存")
                refreshWorkspace(workspace.effectiveBrowsePath, silent = true)
            }.onFailure { throwable ->
                _uiState.update { it.copy(isSavingFile = false) }
                pushSnackbar(throwable.message ?: "保存资源失败")
            }
        }
    }

    fun createTerminalSession() {
        val state = uiState.value
        val seedPath = state.ideWorkspacePath
            ?: extractFileSystemPath(state.settings.workspaceUri)
            ?: currentTerminalSession(state)?.cwd
            ?: DEFAULT_LOCAL_TERMINAL_CWD
        viewModelScope.launch {
            terminalRepository.createSession(
                backend = TerminalBackend.LOCAL_PTY,
                cwd = defaultTerminalCwdForBackend(TerminalBackend.LOCAL_PTY, seedPath),
                linkedWorkspacePath = state.ideWorkspacePath,
            )
        }
    }

    fun setCurrentTerminalBackend(backend: TerminalBackend) {
        val state = uiState.value
        val terminal = currentTerminalSession(state) ?: return
        if (terminal.backend == backend) {
            return
        }
        val linkedWorkspacePath = terminal.linkedWorkspacePath ?: state.ideWorkspacePath
        val nextCwd = defaultTerminalCwdForBackend(
            backend = backend,
            preferredPath = linkedWorkspacePath ?: terminal.cwd,
        )
        viewModelScope.launch {
            if (terminal.backend == TerminalBackend.LOCAL_PTY && backend != TerminalBackend.LOCAL_PTY) {
                InteractiveTerminalHost.releaseSession(terminal.id)
            }
            terminalRepository.setBackend(
                sessionId = terminal.id,
                backend = backend,
                preferredCwd = nextCwd,
                linkedWorkspacePath = linkedWorkspacePath,
            )
        }
    }

    fun selectTerminalSession(sessionId: String) {
        viewModelScope.launch {
            terminalRepository.selectSession(sessionId)
        }
    }

    fun updateTerminalInput(input: String) {
        val state = uiState.value
        val sessionId = state.currentTerminalSessionId
        _uiState.update { current ->
            current.copy(
                terminalSessions = current.terminalSessions.map { session ->
                    if (session.id == sessionId) {
                        session.copy(
                            input = input,
                            updatedAt = System.currentTimeMillis(),
                        )
                    } else {
                        session
                    }
                },
            )
        }
        val terminal = currentTerminalSession(uiState.value) ?: return
        EditorHostBridge.tryEmit(
            EditorHostEvent.SyncTerminalState(
                title = terminal.title,
                cwd = terminal.cwd,
                input = input,
                lines = terminal.lines.toHostLines(),
                running = terminal.running,
                reveal = false,
            ),
        )
        viewModelScope.launch {
            terminalRepository.updateInput(sessionId, input)
        }
    }

    fun submitTerminalCommand(commandOverride: String? = null) {
        val state = uiState.value
        val terminal = currentTerminalSession(state) ?: return
        val command = commandOverride?.trim().orEmpty().ifBlank { terminal.input.trim() }
        if (command.isBlank()) {
            return
        }
        if (command.lowercase() in setOf("clear", "cls", "reset")) {
            clearCurrentTerminal()
            return
        }

        TerminalSessionService.startCommand(
            context = getApplication(),
            sessionId = terminal.id,
            command = command,
            cwd = terminal.cwd,
            linkedWorkspacePath = terminal.linkedWorkspacePath ?: state.ideWorkspacePath,
            backend = terminal.backend,
        )
    }

    fun clearCurrentTerminal() {
        val sessionId = uiState.value.currentTerminalSessionId
        viewModelScope.launch {
            terminalRepository.clearTranscript(sessionId)
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private suspend fun executeAttachedTermuxCommand(
        request: AgentTermuxCommandRequest,
    ): AgentTermuxCommandResult? {
        val state = uiState.value
        val terminal = currentTerminalSession(state) ?: return null
        val linkedWorkspacePath = terminal.linkedWorkspacePath ?: state.ideWorkspacePath
        val effectiveCwd = request.workdir
            .takeIf { it.isNotBlank() }
            ?: terminal.cwd
                .takeIf { it.isNotBlank() }
            ?: linkedWorkspacePath
            ?: defaultTerminalCwdForBackend(terminal.backend)
        val attached = TerminalSessionService.executeAgentCommand(
            context = getApplication(),
            sessionId = terminal.id,
            command = request.command,
            cwd = effectiveCwd,
            linkedWorkspacePath = linkedWorkspacePath,
            timeoutSeconds = request.timeoutSeconds,
            background = request.background,
            backend = terminal.backend,
        )
        return AgentTermuxCommandResult(
            attachedSessionId = attached.sessionId,
            liveStreaming = attached.liveStreaming,
            started = attached.started,
            timedOut = attached.timedOut,
            exitCode = attached.exitCode,
            stdout = attached.stdout,
            stderr = attached.stderr,
            message = attached.message,
            cwd = attached.cwd,
        )
    }

    private fun currentTerminalSession(state: AssistantUiState): TerminalSession? =
        state.terminalSessions.firstOrNull { it.id == state.currentTerminalSessionId }

    private fun currentSession(state: AssistantUiState): ConversationSession? =
        state.sessions.firstOrNull { it.id == state.currentSessionId }

    private suspend fun syncEditorTerminalState(session: TerminalSession) {
        EditorHostBridge.emit(
            EditorHostEvent.SyncTerminalState(
                title = session.title,
                cwd = session.cwd,
                input = session.input,
                lines = session.lines.toHostLines(),
                running = session.running,
            ),
        )
    }

    private suspend fun syncWorkspaceFromTerminal(session: TerminalSession) {
        val linkedWorkspace = session.linkedWorkspacePath?.takeIf { it.isNotBlank() } ?: return
        val cwd = session.cwd.takeIf { it.isNotBlank() } ?: linkedWorkspace
        val target = File(cwd)
        if (!target.exists() || !target.isDirectory) {
            return
        }
        if (uiState.value.ideWorkspacePath == target.absolutePath) {
            return
        }
        _uiState.update {
            it.copy(
                ideWorkspacePath = target.absolutePath,
                ideInitialFile = it.ideInitialFile?.takeIf { filePath ->
                    runCatching {
                        File(filePath).absolutePath.startsWith(target.absolutePath)
                    }.getOrDefault(false)
                },
            )
        }
        EditorHostBridge.emit(
            EditorHostEvent.SetWorkspace(
                workspacePath = target.absolutePath,
                initialFile = null,
            ),
        )
    }

    private fun bindCurrentTerminalWorkspace(workspacePath: String?) {
        val sessionId = uiState.value.currentTerminalSessionId
        viewModelScope.launch {
            terminalRepository.bindWorkspace(sessionId, workspacePath)
        }
    }

    private suspend fun appendCurrentTerminalLines(
        lines: List<HostTerminalLine>,
        defaultKind: TerminalLineKind,
    ) {
        if (lines.isEmpty()) return
        terminalRepository.appendLines(
            sessionId = uiState.value.currentTerminalSessionId,
            lines = lines.map { line ->
                TerminalOutputLine(
                    text = line.text,
                    kind = when {
                        line.isCommand -> TerminalLineKind.COMMAND
                        line.isError -> TerminalLineKind.STDERR
                        else -> defaultKind
                    },
                )
            },
        )
    }

    private fun applyToolResultToSession(
        session: ConversationSession,
        result: ToolExecutionResult,
        toolMessage: ConversationMessage,
    ): ConversationSession =
        session.copy(
            messages = session.messages + toolMessage,
            todos = result.sessionUpdate?.todos ?: session.todos,
            taskState = result.sessionUpdate?.task ?: session.taskState,
            updatedAt = System.currentTimeMillis(),
        )

    private fun pushSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    private fun persistConversations() {
        val state = uiState.value
        viewModelScope.launch {
            runCatching {
                conversationRepository.save(
                    sessions = state.sessions,
                    archivedSessions = state.archivedSessions,
                    currentSessionId = state.currentSessionId,
                )
            }.onFailure { throwable ->
                Log.e(TAG, "Failed to save conversations", throwable)
            }
        }
    }

    private suspend fun emitEditorToolStart(toolCall: ToolCall) {
        val arguments = parseJsonObject(toolCall.function.arguments)
        when (toolCall.function.name) {
            "run_shell" -> {
                val command = arguments?.stringValue("command") ?: return
                val lines = listOf(
                    HostTerminalLine("$ $command", isCommand = true),
                    HostTerminalLine("Shell 正在执行...", isError = false),
                )
                EditorHostBridge.emit(
                    EditorHostEvent.AppendTerminal(
                        lines = lines,
                    ),
                )
                appendCurrentTerminalLines(lines, TerminalLineKind.SYSTEM)
            }

            "run_termux_command" -> {
                if (currentTerminalSession(uiState.value) != null) {
                    return
                }
                val command = arguments?.stringValue("command") ?: "Termux task"
                val lines = listOf(
                    HostTerminalLine("Termux > $command", isCommand = true),
                    HostTerminalLine("Termux running...", isError = false),
                )
                EditorHostBridge.emit(
                    EditorHostEvent.AppendTerminal(
                        lines = lines,
                    ),
                )
                appendCurrentTerminalLines(lines, TerminalLineKind.SYSTEM)
            }

            "setup_termux_coding_environment" -> {
                val command = arguments?.stringValue("command")
                    ?: arguments?.stringValue("profile")
                    ?: "Termux 任务"
                val lines = listOf(
                    HostTerminalLine("Termux > $command", isCommand = true),
                    HostTerminalLine("Termux 正在执行...", isError = false),
                )
                EditorHostBridge.emit(
                    EditorHostEvent.AppendTerminal(
                        lines = lines,
                    ),
                )
                appendCurrentTerminalLines(lines, TerminalLineKind.SYSTEM)
            }

            "unpack_apk" -> {
                val apkPath = arguments?.stringValue("apk_path") ?: "APK"
                val lines = listOf(
                    HostTerminalLine("APK > $apkPath", isCommand = true),
                    HostTerminalLine("正在准备解包...", isError = false),
                )
                EditorHostBridge.emit(
                    EditorHostEvent.AppendTerminal(
                        lines = lines,
                    ),
                )
                appendCurrentTerminalLines(lines, TerminalLineKind.SYSTEM)
            }

            "rebuild_sign_apk" -> {
                val projectDir = arguments?.stringValue("project_dir") ?: "APK project"
                val lines = listOf(
                    HostTerminalLine("APK 重打包 > $projectDir", isCommand = true),
                    HostTerminalLine("正在重打包并签名...", isError = false),
                )
                EditorHostBridge.emit(
                    EditorHostEvent.AppendTerminal(
                        lines = lines,
                    ),
                )
                appendCurrentTerminalLines(lines, TerminalLineKind.SYSTEM)
            }
        }
    }

    private suspend fun emitEditorToolResult(
        settings: com.linbo.androidassistant.model.AssistantSettings,
        toolCall: ToolCall,
        result: com.linbo.androidassistant.tools.ToolExecutionResult,
    ) {
        val arguments = parseJsonObject(toolCall.function.arguments)
        val payload = parseJsonObject(result.output)
        when (toolCall.function.name) {
            "run_shell",
            "run_termux_command",
            "setup_termux_coding_environment",
            "unpack_apk",
            "rebuild_sign_apk" -> emitCommandResult(toolCall.function.name, arguments, payload, result)

            "apply_patch" -> emitWorkspaceFileResult(
                settings = settings,
                relativePath = arguments?.stringValue("path") ?: return,
                lookupText = (arguments?.stringValue("new_text").orEmpty())
                    .ifBlank { arguments?.stringValue("old_text").orEmpty() },
                addedLineCount = lineCount(arguments?.stringValue("new_text").orEmpty()),
                deletedLineCount = lineCount(arguments?.stringValue("old_text").orEmpty()),
            )

            "write_file" -> emitWorkspaceFileResult(
                settings = settings,
                relativePath = arguments?.stringValue("path") ?: return,
                lookupText = arguments?.stringValue("content").orEmpty(),
                addedLineCount = lineCount(arguments?.stringValue("content").orEmpty()),
                deletedLineCount = 0,
            )

            "patch_apk_project_file" -> emitProjectFileResult(
                projectDir = arguments?.stringValue("project_dir") ?: return,
                relativePath = arguments?.stringValue("path").orEmpty(),
                lookupText = arguments?.stringValue("new_text").orEmpty()
                    .ifBlank { arguments?.stringValue("old_text").orEmpty() },
                addedLineCount = lineCount(arguments?.stringValue("new_text").orEmpty()),
                deletedLineCount = lineCount(arguments?.stringValue("old_text").orEmpty()),
            )
        }

        if (toolCall.function.name == "unpack_apk") {
            val outputDir = payload?.stringValue("outputDir")
                ?: extractApkOutputDir(result.output, result.summary)
            if (!outputDir.isNullOrBlank()) {
                val currentState = uiState.value
                val currentWorkspace = currentState.resourceWorkspace
                val workspaceName = currentWorkspace?.displayName
                    ?: currentState.settings.workspaceName
                    ?: File(outputDir).name
                val sourceUri = currentWorkspace?.sourceUri ?: currentState.settings.workspaceUri
                val apkFilePath = payload?.stringValue("apkPath")
                    ?: currentWorkspace?.apkFilePath
                runCatching {
                    workspaceService.connectApkProjectWorkspace(
                        projectDir = outputDir,
                        displayName = workspaceName,
                        sourceUri = sourceUri,
                        apkFilePath = apkFilePath,
                    )
                }.onSuccess { connected ->
                    applyConnectedResourceWorkspace(
                        connected = connected,
                        workspaceUri = "file://$outputDir",
                        workspaceName = workspaceName,
                        autoUnpackApk = false,
                    )
                    _uiState.update {
                        it.copy(
                            apkTaskState = ApkTaskState(
                                title = "APK 工程已准备就绪",
                                status = "完成",
                                command = payload?.stringValue("command") ?: "apktool / jadx / unzip",
                                outputDir = outputDir,
                                message = "解包完成，资源工作台已自动切换到 APK 工程目录。",
                                stdout = payload?.stringValue("stdout").orEmpty(),
                                stderr = payload?.stringValue("stderr").orEmpty(),
                                running = false,
                            ),
                        )
                    }
                }.onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            apkTaskState = ApkTaskState(
                                title = "APK 工程接管失败",
                                status = "失败",
                                command = payload?.stringValue("command") ?: "apktool / jadx / unzip",
                                outputDir = outputDir,
                                message = throwable.message ?: "无法切换到 APK 工程目录",
                                stdout = payload?.stringValue("stdout").orEmpty(),
                                stderr = payload?.stringValue("stderr").orEmpty(),
                                running = false,
                            ),
                        )
                    }
                }
            }
        }
    }

    private suspend fun emitCommandResult(
        toolName: String,
        arguments: JsonObject?,
        payload: JsonObject?,
        result: com.linbo.androidassistant.tools.ToolExecutionResult,
    ) {
        val command = payload?.stringValue("command")
            ?: arguments?.stringValue("command")
            ?: result.summary
        val stdout = payload?.stringValue("stdout").orEmpty()
        val stderr = payload?.stringValue("stderr").orEmpty()
        val exitCode = payload?.stringValue("exitCode")
        val outputDir = payload?.stringValue("outputDir")
        val outputApk = payload?.stringValue("outputApk")
        val attachedSessionId = payload?.stringValue("attachedSessionId").orEmpty()
        val attachedToTerminalSession = attachedSessionId.isNotBlank()

        val terminalLines = buildList {
            add(
                HostTerminalLine(
                    text = when (toolName) {
                        "run_termux_command", "setup_termux_coding_environment" -> "Termux > $command"
                        "unpack_apk" -> "APK 解包 > $command"
                        "rebuild_sign_apk" -> "APK 重打包 > $command"
                        else -> "$ $command"
                    },
                    isCommand = true,
                ),
            )
            stdout.lineSequence()
                .filter { it.isNotBlank() }
                .forEach { add(HostTerminalLine(it)) }
            stderr.lineSequence()
                .filter { it.isNotBlank() }
                .forEach { add(HostTerminalLine(it, isError = true)) }
            if (!exitCode.isNullOrBlank()) {
                add(HostTerminalLine("exit code: $exitCode", isError = exitCode != "0"))
            }
            if (!outputDir.isNullOrBlank()) {
                add(HostTerminalLine("输出目录: $outputDir"))
            }
            if (!outputApk.isNullOrBlank()) {
                add(HostTerminalLine("输出 APK: $outputApk"))
            }
        }

        if (terminalLines.isNotEmpty() && !attachedToTerminalSession) {
            EditorHostBridge.emit(EditorHostEvent.AppendTerminal(terminalLines))
            appendCurrentTerminalLines(
                lines = terminalLines.drop(1),
                defaultKind = TerminalLineKind.STDOUT,
            )
        }

        val outputLines = buildList {
            add("[${toolName}] ${result.summary}")
            if (!outputDir.isNullOrBlank()) add("输出目录: $outputDir")
            if (!outputApk.isNullOrBlank()) add("输出 APK: $outputApk")
        }
        EditorHostBridge.emit(EditorHostEvent.AppendOutput(outputLines))
    }

    private suspend fun emitWorkspaceFileResult(
        settings: com.linbo.androidassistant.model.AssistantSettings,
        relativePath: String,
        lookupText: String,
        addedLineCount: Int,
        deletedLineCount: Int,
    ) {
        val workspaceUri = settings.workspaceUri ?: return
        val content = runCatching {
            workspaceService.readTextFile(workspaceUri, relativePath)
        }.getOrNull() ?: return

        val editorWorkspace = uiState.value.ideWorkspacePath
            ?: extractFileSystemPath(workspaceUri)?.let(::toEditorWorkspacePath)
        val editorPath = resolveEditorFilePath(editorWorkspace, relativePath)
        mirrorContentToEditorFile(editorPath, content)
        val focusLine = findLineNumber(content, lookupText)
        _uiState.update {
            it.copy(
                ideInitialFile = editorPath,
            )
        }
        EditorHostBridge.emit(
            EditorHostEvent.OpenFile(
                filePath = editorPath,
                line = focusLine,
                addedLines = focusLine?.let { createLineRange(it, addedLineCount) }.orEmpty(),
                deletedLines = focusLine?.let { createLineRange(it, deletedLineCount) }.orEmpty(),
            ),
        )
    }

    private suspend fun emitProjectFileResult(
        projectDir: String,
        relativePath: String,
        lookupText: String,
        addedLineCount: Int,
        deletedLineCount: Int,
    ) {
        val absolutePath = resolveEditorFilePath(projectDir, relativePath)
        val content = runCatching {
            withContext(Dispatchers.IO) {
                File(absolutePath).takeIf { it.exists() && it.isFile }?.readText()
            }
        }.getOrNull() ?: return

        val focusLine = findLineNumber(content, lookupText)
        _uiState.update {
            it.copy(
                ideWorkspacePath = projectDir,
                ideInitialFile = absolutePath,
            )
        }
        EditorHostBridge.emit(EditorHostEvent.SetWorkspace(projectDir, absolutePath))
        EditorHostBridge.emit(
            EditorHostEvent.OpenFile(
                filePath = absolutePath,
                line = focusLine,
                addedLines = focusLine?.let { createLineRange(it, addedLineCount) }.orEmpty(),
                deletedLines = focusLine?.let { createLineRange(it, deletedLineCount) }.orEmpty(),
            ),
        )
    }

    private fun mirrorContentToEditorFile(path: String, content: String) {
        runCatching {
            val file = File(path)
            file.parentFile?.mkdirs()
            file.writeText(content)
        }
    }

    private fun resolveEditorFilePath(workspacePath: String?, path: String): String {
        val file = File(path)
        if (file.isAbsolute) {
            return file.absolutePath
        }
        val workspace = workspacePath?.takeIf { it.isNotBlank() } ?: return file.absolutePath
        return File(workspace, path).absolutePath
    }

    private fun parseJsonObject(raw: String?): JsonObject? {
        if (raw.isNullOrBlank()) {
            return null
        }
        return runCatching {
            json.parseToJsonElement(raw.trim()).jsonObject
        }.getOrElse {
            val extracted = extractFirstJsonObject(raw) ?: return null
            runCatching { json.parseToJsonElement(extracted).jsonObject }.getOrNull()
        }
    }

    private fun extractFirstJsonObject(raw: String): String? {
        val start = raw.indexOf('{')
        if (start < 0) {
            return null
        }
        var depth = 0
        var inString = false
        var escaped = false
        for (index in start until raw.length) {
            val ch = raw[index]
            if (escaped) {
                escaped = false
                continue
            }
            when (ch) {
                '\\' -> if (inString) escaped = true
                '"' -> inString = !inString
                '{' -> if (!inString) depth += 1
                '}' -> if (!inString) {
                    depth -= 1
                    if (depth == 0) {
                        return raw.substring(start, index + 1)
                    }
                }
            }
        }
        return null
    }

    private fun JsonObject.stringValue(key: String): String =
        this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

    private fun lineCount(text: String): Int =
        if (text.isBlank()) 0 else text.lineSequence().count()

    private fun findLineNumber(content: String, needle: String): Int? {
        if (needle.isBlank()) {
            return null
        }
        val charIndex = content.indexOf(needle)
        if (charIndex < 0) {
            return null
        }
        return content.substring(0, charIndex).count { it == '\n' } + 1
    }

    private fun createLineRange(startLine: Int, count: Int): List<Int> {
        if (count <= 0) {
            return emptyList()
        }
        return (startLine until (startLine + count)).toList()
    }

    private fun List<TerminalOutputLine>.toHostLines(): List<HostTerminalLine> =
        takeLast(400).map { line ->
            HostTerminalLine(
                text = line.text,
                isCommand = line.kind == TerminalLineKind.COMMAND,
                isError = line.kind == TerminalLineKind.STDERR,
            )
        }

    private suspend fun buildAttachment(uri: Uri, preferImage: Boolean): MessageAttachment =
        withContext(Dispatchers.IO) {
            val resolver = getApplication<Application>().contentResolver
            val mimeType = resolver.getType(uri)
            val (name, sizeBytes) = queryOpenable(uri)
            val kind = if (preferImage || mimeType?.startsWith("image/") == true) {
                AttachmentKind.IMAGE
            } else {
                AttachmentKind.FILE
            }

            val dataUrl = if (kind == AttachmentKind.IMAGE) {
                val imageBytes = readLimitedBytes(uri, MAX_IMAGE_ATTACHMENT_BYTES)
                imageBytes?.let {
                    val mime = mimeType ?: inferImageMime(name)
                    "data:$mime;base64,${Base64.encodeToString(it, Base64.NO_WRAP)}"
                }
            } else {
                null
            }

            val textPreview = if (kind == AttachmentKind.FILE && isLikelyText(name, mimeType, sizeBytes)) {
                readLimitedBytes(uri, MAX_TEXT_ATTACHMENT_BYTES)
                    ?.toString(Charsets.UTF_8)
                    ?.take(MAX_TEXT_ATTACHMENT_CHARS)
            } else {
                null
            }

            MessageAttachment(
                name = name,
                mimeType = mimeType,
                uri = uri.toString(),
                kind = kind,
                sizeBytes = sizeBytes,
                textPreview = textPreview,
                dataUrl = dataUrl,
            )
        }

    private fun queryOpenable(uri: Uri): Pair<String, Long?> {
        val resolver = getApplication<Application>().contentResolver
        resolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (cursor.moveToFirst()) {
                val name = if (nameIndex >= 0) cursor.getString(nameIndex) else null
                val size = if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) cursor.getLong(sizeIndex) else null
                return (name ?: uri.lastPathSegment ?: "attachment") to size
            }
        }
        return (uri.lastPathSegment ?: "attachment") to null
    }

    private fun readLimitedBytes(uri: Uri, maxBytes: Int): ByteArray? {
        val resolver = getApplication<Application>().contentResolver
        resolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > maxBytes) return null
                output.write(buffer, 0, read)
            }
            return output.toByteArray()
        }
        return null
    }

    private fun isLikelyText(name: String, mimeType: String?, sizeBytes: Long?): Boolean {
        if (sizeBytes != null && sizeBytes > MAX_TEXT_ATTACHMENT_BYTES) return false
        val mime = mimeType.orEmpty().lowercase()
        if (mime.startsWith("text/") || mime.contains("json") || mime.contains("xml")) return true
        val extension = name.substringAfterLast('.', "").lowercase()
        return extension in setOf(
            "txt", "md", "json", "xml", "html", "css", "js", "ts", "tsx", "jsx",
            "kt", "java", "gradle", "properties", "yaml", "yml", "toml", "py",
            "sh", "bat", "ps1", "c", "cpp", "h", "hpp", "rs", "go", "php",
            "rb", "lua", "smali", "manifest",
        )
    }

    private fun inferImageMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        else -> "image/jpeg"
    }

    private fun extractFileSystemPath(uri: String?): String? {
        if (uri.isNullOrBlank()) return null
        return runCatching {
            val parsed = Uri.parse(uri)
            when {
                parsed.scheme.equals("file", ignoreCase = true) -> parsed.path
                parsed.scheme.equals("content", ignoreCase = true) &&
                    parsed.pathSegments.any { segment -> segment == "tree" } -> {
                    val documentId = DocumentsContract.getTreeDocumentId(parsed)
                    when {
                        documentId.startsWith("primary:", ignoreCase = true) -> {
                            val relativePath = documentId.substringAfter(':', "")
                            File(Environment.getExternalStorageDirectory(), relativePath).absolutePath
                        }

                        documentId.startsWith("home:", ignoreCase = true) -> {
                            val relativePath = documentId.substringAfter(':', "")
                            File(
                                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                                relativePath,
                            ).absolutePath
                        }

                        documentId.startsWith("raw:", ignoreCase = true) -> {
                            documentId.removePrefix("raw:")
                        }

                        ':' in documentId -> {
                            val volume = documentId.substringBefore(':')
                            val relativePath = documentId.substringAfter(':', "")
                            File("/storage/$volume", relativePath).absolutePath
                        }

                        else -> null
                    }
                }

                else -> null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun toEditorWorkspacePath(path: String): String {
        val file = File(path)
        return if (file.isDirectory) file.absolutePath else file.parentFile?.absolutePath ?: file.absolutePath
    }

    private fun extractApkOutputDir(output: String, summary: String): String? {
        val patterns = listOf(
            Regex("""OUTPUT_DIR=([^\r\n]+)"""),
            Regex("""(?i)output:\s*([^\r\n]+)"""),
        )
        patterns.forEach { pattern ->
            pattern.find(output)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
            pattern.find(summary)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return Regex("""/(?:sdcard|storage|data)/[^\s\r\n]+apk-unpack[^\s\r\n]*""")
            .find(output)
            ?.value
            ?.trim()
    }

    private fun resourceNodesToEntries(nodes: List<ResourceNode>): List<WorkspaceEntry> =
        nodes.map { node ->
            WorkspaceEntry(
                name = node.name,
                path = node.path,
                isDirectory = node.isDirectory || node.type == ResourceType.DIRECTORY,
                size = node.size,
            )
        }

    private companion object {
        const val TAG = "AndroidAssistant"
        const val MAX_IMAGE_ATTACHMENT_BYTES = 2_500_000
        const val MAX_TEXT_ATTACHMENT_BYTES = 96_000
        const val MAX_TEXT_ATTACHMENT_CHARS = 24_000
    }
}
