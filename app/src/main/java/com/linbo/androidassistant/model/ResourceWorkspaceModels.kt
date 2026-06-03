package com.linbo.androidassistant.model

enum class ResourceType {
    DIRECTORY,
    FILE,
    APK_FILE,
    ZIP_ENTRY,
    INSTALLED_APP,
    APK_PROJECT,
    IMAGE,
    TEXT,
    BINARY,
}

enum class ResourceMode {
    BROWSE,
    APK_CONTAINER,
    APK_PROJECT,
}

enum class ResourcePreviewKind {
    EMPTY,
    DIRECTORY,
    TEXT,
    WEB,
    IMAGE,
    BINARY_INFO,
    APK_INFO,
}

data class ResourceNode(
    val id: String,
    val name: String,
    val path: String,
    val type: ResourceType,
    val mimeType: String? = null,
    val size: Long = 0L,
    val childrenLoaded: Boolean = false,
    val editable: Boolean = false,
    val previewKind: ResourcePreviewKind = ResourcePreviewKind.BINARY_INFO,
    val isDirectory: Boolean = false,
)

data class ResourcePreviewState(
    val path: String,
    val title: String,
    val relativePath: String,
    val kind: ResourcePreviewKind,
    val type: ResourceType,
    val editable: Boolean = false,
    val textContent: String? = null,
    val originalTextContent: String? = null,
    val imagePath: String? = null,
    val mimeType: String? = null,
    val size: Long = 0L,
    val info: Map<String, String> = emptyMap(),
    val message: String? = null,
) {
    val isDirty: Boolean
        get() = editable && textContent != originalTextContent
}

data class ApkTaskState(
    val title: String,
    val status: String,
    val command: String = "",
    val outputDir: String? = null,
    val message: String = "",
    val stdout: String = "",
    val stderr: String = "",
    val running: Boolean = false,
)

data class ResourcePanelState(
    val expandedDirectories: Set<String> = emptySet(),
    val searchQuery: String = "",
    val showTaskPanel: Boolean = true,
    val showDiffPanel: Boolean = false,
)

data class ResourceWorkspaceState(
    val rootId: String,
    val rootType: ResourceType,
    val displayName: String,
    val localMirrorPath: String,
    val currentPath: String,
    val currentMode: ResourceMode,
    val apkProjectDir: String? = null,
    val containerIndexReady: Boolean = false,
    val projectIndexReady: Boolean = false,
    val apkFilePath: String? = null,
    val sourceUri: String? = null,
) {
    val effectiveBrowsePath: String
        get() = when (currentMode) {
            ResourceMode.APK_PROJECT -> apkProjectDir ?: localMirrorPath
            ResourceMode.BROWSE -> currentPath.ifBlank { localMirrorPath }
            ResourceMode.APK_CONTAINER -> currentPath
        }
}
