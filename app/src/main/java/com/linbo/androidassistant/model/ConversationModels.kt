package com.linbo.androidassistant.model

import kotlinx.serialization.Serializable
import java.util.UUID

enum class AppScreen(val title: String) {
    CHAT("对话"),
    FILES("资源工作台"),
    TERMINAL("安卓终端"),
    EDITOR("代码空间"),
    SETTINGS("设置"),
}

@Serializable
enum class MessageRole {
    USER,
    ASSISTANT,
    TOOL,
}

@Serializable
enum class AttachmentKind {
    FILE,
    IMAGE,
}

@Serializable
data class MessageAttachment(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val mimeType: String? = null,
    val uri: String,
    val kind: AttachmentKind,
    val sizeBytes: Long? = null,
    val textPreview: String? = null,
    val dataUrl: String? = null,
)

@Serializable
data class ConversationMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val content: String,
    val label: String? = null,
    val attachments: List<MessageAttachment> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
enum class SessionTodoStatus {
    PENDING,
    IN_PROGRESS,
    BLOCKED,
    COMPLETED,
}

@Serializable
data class SessionTodoItem(
    val id: String = UUID.randomUUID().toString(),
    val content: String,
    val status: SessionTodoStatus = SessionTodoStatus.PENDING,
    val note: String? = null,
)

@Serializable
enum class SessionTaskStatus {
    PLANNED,
    IN_PROGRESS,
    BLOCKED,
    COMPLETED,
}

@Serializable
data class SessionTaskState(
    val goal: String,
    val status: SessionTaskStatus = SessionTaskStatus.IN_PROGRESS,
    val summary: String? = null,
    val currentStep: String,
    val nextStep: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Serializable
data class ConversationSession(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "新对话",
    val messages: List<ConversationMessage> = emptyList(),
    val todos: List<SessionTodoItem> = emptyList(),
    val taskState: SessionTaskState? = null,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    companion object {
        fun fresh(title: String = "新对话"): ConversationSession = ConversationSession(title = title)
    }
}

data class WorkspaceEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long = 0L,
)

data class InstalledAppEntry(
    val label: String,
    val packageName: String,
    val versionName: String,
    val apkPath: String,
    val isSystemApp: Boolean,
)

data class AssistantUiState(
    val currentScreen: AppScreen,
    val settings: AssistantSettings,
    val settingsDraft: SettingsDraft,
    val sessions: List<ConversationSession>,
    val archivedSessions: List<ConversationSession>,
    val currentSessionId: String,
    val composerText: String,
    val composerAttachments: List<MessageAttachment>,
    val isSending: Boolean,
    val activeToolLabel: String? = null,
    val activeToolInput: String? = null,
    val modelChannelTestStatus: String? = null,
    val modelChannelTestOk: Boolean? = null,
    val snackbarMessage: String?,
    val fileBrowserPath: String,
    val fileEntries: List<WorkspaceEntry>,
    val isLoadingFiles: Boolean,
    val currentEditorPath: String?,
    val currentEditorContent: String,
    val currentEditorOriginalContent: String,
    val isSavingFile: Boolean,
    val ideWorkspacePath: String?,
    val ideInitialFile: String?,
    val terminalSessions: List<TerminalSession>,
    val currentTerminalSessionId: String,
    val toolHosts: List<ToolHostStatus>,
    val resourceWorkspace: ResourceWorkspaceState? = null,
    val resourceNodes: List<ResourceNode> = emptyList(),
    val resourcePreview: ResourcePreviewState? = null,
    val resourcePanelState: ResourcePanelState = ResourcePanelState(),
    val resourceNodesLoading: Boolean = false,
    val apkTaskState: ApkTaskState? = null,
    val installedAppPickerVisible: Boolean,
    val installedApps: List<InstalledAppEntry>,
    val installedAppsQuery: String,
    val isLoadingInstalledApps: Boolean,
) {
    companion object {
        private val initialSession = ConversationSession.fresh()
        private val initialTerminalSnapshot = TerminalSnapshot.initial()

        fun initial(): AssistantUiState = AssistantUiState(
            currentScreen = AppScreen.CHAT,
            settings = AssistantSettings(),
            settingsDraft = SettingsDraft.from(AssistantSettings()),
            sessions = listOf(initialSession),
            archivedSessions = emptyList(),
            currentSessionId = initialSession.id,
            composerText = "",
            composerAttachments = emptyList(),
            isSending = false,
            activeToolLabel = null,
            activeToolInput = null,
            modelChannelTestStatus = null,
            modelChannelTestOk = null,
            snackbarMessage = null,
            fileBrowserPath = "",
            fileEntries = emptyList(),
            isLoadingFiles = false,
            currentEditorPath = null,
            currentEditorContent = "",
            currentEditorOriginalContent = "",
            isSavingFile = false,
            ideWorkspacePath = null,
            ideInitialFile = null,
            terminalSessions = initialTerminalSnapshot.sessions,
            currentTerminalSessionId = initialTerminalSnapshot.currentSessionId,
            toolHosts = emptyList(),
            resourceWorkspace = null,
            resourceNodes = emptyList(),
            resourcePreview = null,
            resourcePanelState = ResourcePanelState(),
            resourceNodesLoading = false,
            apkTaskState = null,
            installedAppPickerVisible = false,
            installedApps = emptyList(),
            installedAppsQuery = "",
            isLoadingInstalledApps = false,
        )
    }
}
