package com.linbo.androidassistant.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.linbo.androidassistant.model.InstalledAppEntry
import com.linbo.androidassistant.model.ResourceMode
import com.linbo.androidassistant.model.ResourceNode
import com.linbo.androidassistant.model.ResourcePreviewKind
import com.linbo.androidassistant.model.ResourcePreviewState
import com.linbo.androidassistant.model.ResourceType
import com.linbo.androidassistant.model.ResourceWorkspaceState
import com.linbo.androidassistant.model.WorkspaceEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipFile
import kotlin.concurrent.thread

data class SearchHit(
    val path: String,
    val lineNumber: Int,
    val lineText: String,
)

data class TextPatchResult(
    val replacements: Int,
    val bytes: Int,
)

data class ShellCommandResult(
    val exitCode: Int,
    val timedOut: Boolean,
    val stdout: String,
    val stderr: String,
)

data class EditorWorkspaceBinding(
    val workspacePath: String,
    val initialFile: String?,
)

data class ConnectedResourceWorkspace(
    val workspace: ResourceWorkspaceState,
    val nodes: List<ResourceNode>,
    val preview: ResourcePreviewState?,
    val editorBinding: EditorWorkspaceBinding,
)

private data class ShellInvocation(
    val executable: String,
    val argsBeforeCommand: List<String>,
    val warning: String = "",
)

class WorkspaceService(
    private val context: Context,
) {
    private val packageManager = context.packageManager
    private val developerEnvironmentService = DeveloperEnvironmentService(context)
    private val rootAccessService = RootAccessService(context)
    private val noRootPowerService = NoRootPowerService(context)

    private val binaryExtensions = setOf(
        "png", "jpg", "jpeg", "gif", "webp", "ico", "mp3", "wav", "ogg",
        "mp4", "mkv", "avi", "apk", "aab", "zip", "rar", "7z", "so", "dex",
        "jar", "keystore", "db", "sqlite", "pdf",
    )

    private val imageExtensions = setOf(
        "png", "jpg", "jpeg", "gif", "webp", "bmp", "svg", "ico",
    )

    private val frontendDocumentExtensions = setOf(
        "html", "htm", "svg",
    )

    private val aliasAwareExtensions = setOf(
        "html", "htm", "svg", "css", "js", "mjs", "cjs", "json",
        "xml", "md", "txt", "log", "kt", "java", "smali", "gradle", "properties",
    )

    private val skippedDirectories = setOf(
        ".git", ".gradle", ".idea", "build", "dist", "node_modules",
    )

    private val appPrivatePrefixes by lazy {
        listOf(
            "/data/data/${context.packageName}",
            "/data/user/0/${context.packageName}",
        )
    }

    suspend fun resolveWorkspaceName(uri: Uri): String = withContext(Dispatchers.IO) {
        DocumentFile.fromTreeUri(context, uri)?.name ?: "工作区"
    }

    suspend fun resolveSingleFileName(uri: Uri): String = withContext(Dispatchers.IO) {
        DocumentFile.fromSingleUri(context, uri)?.name
            ?: queryDisplayName(uri)
            ?: uri.lastPathSegment
            ?: "single-file workspace"
    }

    suspend fun prepareEditorWorkspaceForUri(uri: Uri): EditorWorkspaceBinding =
        withContext(Dispatchers.IO) {
            if (uri.scheme.equals("file", ignoreCase = true)) {
                val file = File(uri.path ?: throw FileNotFoundException("鏃犳硶瑙ｆ瀽鏂囦欢璺緞"))
                if (!file.exists()) {
                    throw FileNotFoundException("鏂囦欢涓嶅瓨鍦? ${file.path}")
                }
                return@withContext if (file.isDirectory) {
                    EditorWorkspaceBinding(
                        workspacePath = file.absolutePath,
                        initialFile = null,
                    )
                } else if (file.extension.equals("apk", ignoreCase = true) || !file.canRead()) {
                    copyFileIntoEditorWorkspace(file, file.name)
                } else {
                    EditorWorkspaceBinding(
                        workspacePath = file.parentFile?.absolutePath ?: file.absolutePath,
                        initialFile = file.absolutePath.takeUnless { it.endsWith(".apk", ignoreCase = true) },
                    )
                }
            }

            val isTreeUri = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                DocumentsContract.isTreeUri(uri)
            } else {
                uri.toString().contains("/tree/", ignoreCase = true)
            }
            if (isTreeUri) {
                val rootDocument = DocumentFile.fromTreeUri(context, uri)
                    ?: throw FileNotFoundException("Unable to open workspace tree: $uri")
                return@withContext copyTreeIntoEditorWorkspace(
                    rootDocument = rootDocument,
                    originalName = rootDocument.name ?: "imported-workspace",
                )
            }

            val originalName = resolveSingleFileName(uri).ifBlank { "imported-file" }
            val safeName = sanitizeImportedName(originalName)
            val importRoot = File(context.filesDir, "editor-imports")
            val workspaceDir = File(importRoot, "${System.currentTimeMillis()}-$safeName")
            workspaceDir.mkdirs()
            val targetFile = File(workspaceDir, safeName)

            context.contentResolver.openInputStream(uri)?.use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: throw FileNotFoundException("鏃犳硶鎵撳紑闄勪欢鏂囦欢: $originalName")

            EditorWorkspaceBinding(
                workspacePath = workspaceDir.absolutePath,
                initialFile = targetFile.absolutePath.takeUnless { it.endsWith(".apk", ignoreCase = true) },
            )
        }

    suspend fun connectFolderWorkspace(uri: Uri): ConnectedResourceWorkspace =
        withContext(Dispatchers.IO) {
            val name = resolveWorkspaceName(uri).ifBlank { "工作区" }
            val editorBinding = prepareEditorWorkspaceForUri(uri)
            val workspace = ResourceWorkspaceState(
                rootId = uri.toString(),
                rootType = ResourceType.DIRECTORY,
                displayName = name,
                localMirrorPath = editorBinding.workspacePath,
                currentPath = editorBinding.workspacePath,
                currentMode = ResourceMode.BROWSE,
                sourceUri = uri.toString(),
            )
            ConnectedResourceWorkspace(
                workspace = workspace,
                nodes = refreshResourceNodes(workspace),
                preview = null,
                editorBinding = editorBinding,
            )
        }

    suspend fun connectFileWorkspace(uri: Uri): ConnectedResourceWorkspace =
        withContext(Dispatchers.IO) {
            val name = resolveSingleFileName(uri).ifBlank { "单文件工作区" }
            val editorBinding = prepareEditorWorkspaceForUri(uri)
            val primaryFile = detectPrimaryFile(editorBinding.workspacePath, name)
            val rootType = when {
                primaryFile == null -> ResourceType.FILE
                primaryFile.extension.equals("apk", ignoreCase = true) -> ResourceType.APK_FILE
                isFrontendPreviewable(primaryFile.name) -> ResourceType.TEXT
                primaryFile.extension.lowercase(Locale.getDefault()) in imageExtensions -> ResourceType.IMAGE
                looksLikeText(primaryFile.name) -> ResourceType.TEXT
                else -> ResourceType.BINARY
            }
            val currentMode = if (rootType == ResourceType.APK_FILE) {
                ResourceMode.APK_CONTAINER
            } else {
                ResourceMode.BROWSE
            }
            val workspace = ResourceWorkspaceState(
                rootId = uri.toString(),
                rootType = rootType,
                displayName = name,
                localMirrorPath = editorBinding.workspacePath,
                currentPath = if (currentMode == ResourceMode.APK_CONTAINER) "" else editorBinding.workspacePath,
                currentMode = currentMode,
                apkFilePath = primaryFile?.takeIf { it.extension.equals("apk", ignoreCase = true) }?.absolutePath,
                containerIndexReady = currentMode == ResourceMode.APK_CONTAINER,
                sourceUri = uri.toString(),
            )
            val preview = if (currentMode == ResourceMode.APK_CONTAINER || primaryFile == null) {
                if (currentMode == ResourceMode.APK_CONTAINER) {
                    buildApkInfoPreview(workspace, primaryFile!!)
                } else {
                    null
                }
            } else {
                openFilesystemPreview(workspace, primaryFile)
            }
            ConnectedResourceWorkspace(
                workspace = workspace,
                nodes = refreshResourceNodes(workspace),
                preview = preview,
                editorBinding = editorBinding,
            )
        }

    suspend fun connectInstalledAppWorkspace(entry: InstalledAppEntry): ConnectedResourceWorkspace =
        withContext(Dispatchers.IO) {
            val workspaceUri = "file://${entry.apkPath}"
            val editorBinding = prepareEditorWorkspaceForUri(Uri.parse(workspaceUri))
            val primaryFile = detectPrimaryFile(editorBinding.workspacePath, "base.apk")
                ?: throw FileNotFoundException("无法准备已安装应用 APK")
            val workspace = ResourceWorkspaceState(
                rootId = entry.packageName,
                rootType = ResourceType.INSTALLED_APP,
                displayName = entry.label,
                localMirrorPath = editorBinding.workspacePath,
                currentPath = "",
                currentMode = ResourceMode.APK_CONTAINER,
                apkFilePath = primaryFile.absolutePath,
                containerIndexReady = true,
                sourceUri = workspaceUri,
            )
            ConnectedResourceWorkspace(
                workspace = workspace,
                nodes = refreshResourceNodes(workspace),
                preview = buildApkInfoPreview(workspace, primaryFile, entry.packageName),
                editorBinding = editorBinding,
            )
        }

    suspend fun connectDirectoryPathWorkspace(
        path: String,
        displayName: String,
        sourceUri: String = "file://$path",
    ): ConnectedResourceWorkspace = withContext(Dispatchers.IO) {
        val directory = File(path)
        ensureLocalPathAccessible(directory, expectDirectory = true)
        require(directory.exists() && directory.isDirectory) { "工作区目录不存在: $path" }
        val editorBinding = EditorWorkspaceBinding(
            workspacePath = directory.absolutePath,
            initialFile = null,
        )
        val workspace = ResourceWorkspaceState(
            rootId = sourceUri,
            rootType = ResourceType.DIRECTORY,
            displayName = displayName.ifBlank { directory.name.ifBlank { "工作区" } },
            localMirrorPath = directory.absolutePath,
            currentPath = directory.absolutePath,
            currentMode = ResourceMode.BROWSE,
            sourceUri = sourceUri,
        )
        ConnectedResourceWorkspace(
            workspace = workspace,
            nodes = refreshResourceNodes(workspace),
            preview = null,
            editorBinding = editorBinding,
        )
    }

    suspend fun connectApkProjectWorkspace(
        projectDir: String,
        displayName: String,
        sourceUri: String? = null,
        apkFilePath: String? = null,
    ): ConnectedResourceWorkspace = withContext(Dispatchers.IO) {
        val directory = File(projectDir)
        ensureLocalPathAccessible(directory, expectDirectory = true)
        require(directory.exists() && directory.isDirectory) { "APK 工程目录不存在: $projectDir" }
        val workspace = ResourceWorkspaceState(
            rootId = sourceUri ?: directory.absolutePath,
            rootType = ResourceType.APK_PROJECT,
            displayName = displayName.ifBlank { directory.name.ifBlank { "APK 工程" } },
            localMirrorPath = directory.absolutePath,
            currentPath = directory.absolutePath,
            currentMode = ResourceMode.APK_PROJECT,
            apkProjectDir = directory.absolutePath,
            apkFilePath = apkFilePath,
            containerIndexReady = true,
            projectIndexReady = true,
            sourceUri = sourceUri,
        )
        val nodes = refreshResourceNodes(workspace)
        val preview = findPreferredProjectPreview(workspace)
        ConnectedResourceWorkspace(
            workspace = workspace,
            nodes = nodes,
            preview = preview,
            editorBinding = EditorWorkspaceBinding(
                workspacePath = directory.absolutePath,
                initialFile = preview?.takeIf { it.kind == ResourcePreviewKind.TEXT }?.path,
            ),
        )
    }

    suspend fun refreshResourceNodes(
        workspace: ResourceWorkspaceState,
        path: String? = null,
    ): List<ResourceNode> = withContext(Dispatchers.IO) {
        when (workspace.currentMode) {
            ResourceMode.APK_CONTAINER -> listApkContainerNodes(
                apkFilePath = workspace.apkFilePath
                    ?: throw FileNotFoundException("APK 文件不存在"),
                internalPath = normalizePath(path ?: workspace.currentPath),
            )

            ResourceMode.APK_PROJECT,
            ResourceMode.BROWSE,
            -> listFilesystemNodes(
                directoryPath = path ?: workspace.currentPath.ifBlank { workspace.localMirrorPath },
            )
        }
    }

    suspend fun openResourceNode(
        workspace: ResourceWorkspaceState,
        nodePath: String,
    ): ResourcePreviewState = withContext(Dispatchers.IO) {
        when (workspace.currentMode) {
            ResourceMode.APK_CONTAINER -> openApkContainerEntry(
                workspace = workspace,
                nodePath = normalizePath(nodePath),
            )

            ResourceMode.APK_PROJECT,
            ResourceMode.BROWSE,
            -> openFilesystemPreview(
                workspace = workspace,
                file = File(nodePath),
            )
        }
    }

    suspend fun writeResourcePreview(
        workspace: ResourceWorkspaceState,
        preview: ResourcePreviewState,
        content: String,
    ) = withContext(Dispatchers.IO) {
        require(preview.editable) { "当前预览不可编辑" }
        require(workspace.currentMode != ResourceMode.APK_CONTAINER) { "APK 容器视图不可直接写入" }
        val target = File(preview.path)
        target.parentFile?.mkdirs()
        target.writeText(content)
    }

    suspend fun listEntries(workspaceUri: String, relativePath: String = ""): List<WorkspaceEntry> =
        withContext(Dispatchers.IO) {
            if (isFileWorkspace(workspaceUri)) {
                val root = rootFile(workspaceUri)
                val normalizedPath = normalizePath(relativePath)
                if (root.isFile && (normalizedPath.isBlank() || normalizedPath == root.name)) {
                    return@withContext listOf(
                        WorkspaceEntry(
                            name = root.name,
                            path = root.name,
                            isDirectory = false,
                            size = root.length(),
                        ),
                    )
                }
                return@withContext listFileEntries(workspaceUri, relativePath)
            }
            if (isSingleDocumentWorkspace(workspaceUri)) {
                return@withContext listSingleDocumentEntry(workspaceUri, relativePath)
            }

            val document = resolveDocument(workspaceUri, relativePath)
                ?: throw FileNotFoundException("目录不存在: ${relativePath.ifBlank { "/" }}")
            if (!document.isDirectory) {
                throw IllegalArgumentException("不是目录: $relativePath")
            }

            document.listFiles()
                .mapNotNull { child ->
                    val name = child.name ?: return@mapNotNull null
                    WorkspaceEntry(
                        name = name,
                        path = joinPath(relativePath, name),
                        isDirectory = child.isDirectory,
                        size = child.length(),
                    )
                }
                .sortedWith(
                    compareByDescending<WorkspaceEntry> { it.isDirectory }
                        .thenBy { it.name.lowercase(Locale.getDefault()) },
                )
        }

    suspend fun readTextFile(workspaceUri: String, relativePath: String): String =
        withContext(Dispatchers.IO) {
            if (isFileWorkspace(workspaceUri)) {
                val file = resolveFile(workspaceUri, relativePath)
                if (!file.exists()) {
                    throw FileNotFoundException("文件不存在: $relativePath")
                }
                if (file.isDirectory) {
                    throw IllegalArgumentException("不能读取目录: $relativePath")
                }
                return@withContext file.readText()
            }
            if (isSingleDocumentWorkspace(workspaceUri)) {
                return@withContext readSingleDocumentText(workspaceUri, relativePath)
            }

            val document = resolveDocument(workspaceUri, relativePath)
                ?: throw FileNotFoundException("文件不存在: $relativePath")
            if (document.isDirectory) {
                throw IllegalArgumentException("不能读取目录: $relativePath")
            }

            context.contentResolver.openInputStream(document.uri)?.bufferedReader()?.use { reader ->
                reader.readText()
            } ?: throw FileNotFoundException("无法打开文件: $relativePath")
        }

    suspend fun writeTextFile(workspaceUri: String, relativePath: String, content: String) =
        withContext(Dispatchers.IO) {
            if (isFileWorkspace(workspaceUri)) {
                val file = resolveFile(workspaceUri, relativePath)
                file.parentFile?.mkdirs()
                file.writeText(content)
                return@withContext
            }
            if (isSingleDocumentWorkspace(workspaceUri)) {
                writeSingleDocumentText(workspaceUri, relativePath, content)
                return@withContext
            }

            val normalizedPath = normalizePath(relativePath)
            require(normalizedPath.isNotBlank()) { "目标路径不能为空" }

            val target = ensureFile(workspaceUri, normalizedPath)
                ?: throw FileNotFoundException("无法创建文件: $relativePath")

            val outputStream = try {
                context.contentResolver.openOutputStream(target.uri, "wt")
            } catch (_: Exception) {
                context.contentResolver.openOutputStream(target.uri, "w")
            }

            outputStream?.bufferedWriter()?.use { writer ->
                writer.write(content)
            } ?: throw FileNotFoundException("无法写入文件: $relativePath")
        }

    suspend fun deleteEntry(workspaceUri: String, relativePath: String) =
        withContext(Dispatchers.IO) {
            val normalizedPath = normalizePath(relativePath)
            require(normalizedPath.isNotBlank()) { "鐩爣璺緞涓嶈兘涓虹┖" }

            if (isFileWorkspace(workspaceUri)) {
                val file = resolveFile(workspaceUri, normalizedPath)
                if (!file.exists()) {
                    throw FileNotFoundException("鏂囦欢涓嶅瓨鍦? $relativePath")
                }
                val deleted = if (file.isDirectory) file.deleteRecursively() else file.delete()
                if (!deleted) {
                    throw IllegalStateException("鏃犳硶鍒犻櫎鏂囦欢: $relativePath")
                }
                return@withContext
            }

            if (isSingleDocumentWorkspace(workspaceUri)) {
                throw IllegalArgumentException("Single-file workspaces do not support delete operations.")
            }

            val document = resolveDocument(workspaceUri, normalizedPath)
                ?: throw FileNotFoundException("鏂囦欢涓嶅瓨鍦? $relativePath")
            if (!document.delete()) {
                throw IllegalStateException("鏃犳硶鍒犻櫎鏂囦欢: $relativePath")
            }
        }

    suspend fun replaceText(
        workspaceUri: String,
        relativePath: String,
        oldText: String,
        newText: String,
        replaceAll: Boolean = false,
        expectedReplacements: Int? = null,
    ): TextPatchResult = withContext(Dispatchers.IO) {
        val original = readTextFile(workspaceUri, relativePath)
        val occurrences = countOccurrences(original, oldText)

        if (occurrences == 0) {
            throw IllegalArgumentException("old_text was not found in $relativePath")
        }

        val replacementCount = if (replaceAll) occurrences else 1
        if (expectedReplacements != null && expectedReplacements != replacementCount) {
            throw IllegalArgumentException(
                "Replacement count mismatch for $relativePath: expected $expectedReplacements, got $replacementCount",
            )
        }

        if (!replaceAll && occurrences > 1 && expectedReplacements == null) {
            throw IllegalArgumentException(
                "old_text appears $occurrences times in $relativePath; add more context or set expected_replacements.",
            )
        }

        val updated = if (replaceAll) {
            original.replace(oldText, newText)
        } else {
            original.replaceFirst(oldText, newText)
        }

        writeTextFile(workspaceUri, relativePath, updated)
        TextPatchResult(
            replacements = replacementCount,
            bytes = updated.length,
        )
    }

    suspend fun runShellCommand(
        workspaceUri: String,
        command: String,
        timeoutSeconds: Int,
        shellPath: String = "/system/bin/sh",
    ): ShellCommandResult = withContext(Dispatchers.IO) {
        if (!isFileWorkspace(workspaceUri)) {
            throw IllegalArgumentException("run_shell requires a file workspace such as /sdcard. SAF document workspaces cannot be used as a process working directory.")
        }

        val root = resolveFile(workspaceUri, "")
        if (!root.exists()) {
            throw FileNotFoundException("Workspace directory does not exist: ${root.path}")
        }
        if (!root.isDirectory) {
            throw IllegalArgumentException("Workspace is not a directory: ${root.path}")
        }

        val timeout = timeoutSeconds.coerceIn(1, MAX_SHELL_TIMEOUT_SECONDS)
        val invocation = resolveShellInvocation(shellPath)
        val process = runCatching {
            ProcessBuilder(listOf(invocation.executable) + invocation.argsBeforeCommand + command)
                .directory(root)
                .start()
        }.getOrElse { throwable ->
            return@withContext ShellCommandResult(
                exitCode = -1,
                timedOut = false,
                stdout = "",
                stderr = invocation.warning + "Failed to start shell ${invocation.executable}: ${throwable.message ?: "unknown"}",
            )
        }

        val stdoutBuilder = StringBuilder()
        val stderrBuilder = StringBuilder()
        val stdoutReader = thread(start = true, name = "assistant-shell-stdout") {
            readStream(process.inputStream, stdoutBuilder)
        }
        val stderrReader = thread(start = true, name = "assistant-shell-stderr") {
            readStream(process.errorStream, stderrBuilder)
        }

        val completed = waitForProcess(process, timeout)
        if (!completed) {
            process.destroy()
        }

        stdoutReader.join(1_000)
        stderrReader.join(1_000)

        ShellCommandResult(
            exitCode = if (completed) process.exitValue() else -1,
            timedOut = !completed,
            stdout = stdoutBuilder.toString(),
            stderr = invocation.warning + stderrBuilder.toString(),
        )
    }

    suspend fun searchText(
        workspaceUri: String,
        query: String,
        relativePath: String = "",
        maxResults: Int = 60,
        maxFiles: Int = 250,
    ): List<SearchHit> = withContext(Dispatchers.IO) {
        if (isFileWorkspace(workspaceUri)) {
            return@withContext searchFileText(
                workspaceUri = workspaceUri,
                query = query,
                relativePath = relativePath,
                maxResults = maxResults,
                maxFiles = maxFiles,
            )
        }
        if (isSingleDocumentWorkspace(workspaceUri)) {
            return@withContext searchSingleDocumentText(
                workspaceUri = workspaceUri,
                query = query,
                relativePath = relativePath,
                maxResults = maxResults,
            )
        }

        val root = resolveDocument(workspaceUri, relativePath)
            ?: throw FileNotFoundException("目录不存在: ${relativePath.ifBlank { "/" }}")
        val loweredQuery = query.trim().lowercase(Locale.getDefault())
        if (loweredQuery.isBlank()) {
            return@withContext emptyList()
        }

        val results = mutableListOf<SearchHit>()
        var scannedFiles = 0

        fun walk(document: DocumentFile, currentPath: String) {
            if (results.size >= maxResults || scannedFiles >= maxFiles) {
                return
            }

            if (document.isDirectory) {
                document.listFiles()
                    .filterNot { child -> skippedDirectories.contains(child.name.orEmpty()) }
                    .sortedBy { it.name.orEmpty().lowercase(Locale.getDefault()) }
                    .forEach { child ->
                        walk(child, joinPath(currentPath, child.name.orEmpty()))
                        if (results.size >= maxResults || scannedFiles >= maxFiles) {
                            return
                        }
                    }
                return
            }

            scannedFiles += 1
            if (!looksLikeText(document.name.orEmpty())) {
                return
            }

            val text = runCatching {
                context.contentResolver.openInputStream(document.uri)?.bufferedReader()?.use { reader ->
                    reader.readText()
                }
            }.getOrNull() ?: return

            text.lineSequence().forEachIndexed { index, line ->
                if (line.lowercase(Locale.getDefault()).contains(loweredQuery)) {
                    results += SearchHit(
                        path = currentPath,
                        lineNumber = index + 1,
                        lineText = line.take(280),
                    )
                }
            }
        }

        walk(root, normalizePath(relativePath))
        results.take(maxResults)
    }

    suspend fun inspectDeveloperEnvironment(): DeveloperEnvironmentReport =
        developerEnvironmentService.inspect()

    suspend fun inspectTermuxEnvironment(): TermuxEnvironmentStatus =
        developerEnvironmentService.inspectTermuxEnvironment()

    suspend fun setupTermuxCodingEnvironment(profile: String): TermuxCodingSetupResult =
        developerEnvironmentService.setupTermuxCodingEnvironment(profile)

    suspend fun unpackApk(
        workspaceUri: String?,
        apkPath: String,
        outputDir: String?,
        mode: String,
        force: Boolean,
    ): ApkUnpackResult = withContext(Dispatchers.IO) {
        val preparedApkPath = prepareApkPathForTermux(workspaceUri, apkPath)
        developerEnvironmentService.unpackApk(
            apkPath = preparedApkPath,
            outputDir = outputDir,
            mode = mode,
            force = force,
        )
    }

    suspend fun inspectApkProject(projectDir: String): ApkProjectCommandResult =
        developerEnvironmentService.inspectApkProject(projectDir)

    suspend fun searchApkProject(
        projectDir: String,
        query: String,
        maxResults: Int,
    ): ApkProjectCommandResult = developerEnvironmentService.searchApkProject(
        projectDir = projectDir,
        query = query,
        maxResults = maxResults,
    )

    suspend fun readApkProjectFile(
        projectDir: String,
        relativePath: String,
        maxChars: Int,
    ): ApkProjectCommandResult = developerEnvironmentService.readApkProjectFile(
        projectDir = projectDir,
        relativePath = relativePath,
        maxChars = maxChars,
    )

    suspend fun patchApkProjectFile(
        projectDir: String,
        relativePath: String,
        oldText: String,
        newText: String,
        replaceAll: Boolean,
        expectedReplacements: Int?,
    ): ApkProjectCommandResult = developerEnvironmentService.patchApkProjectFile(
        projectDir = projectDir,
        relativePath = relativePath,
        oldText = oldText,
        newText = newText,
        replaceAll = replaceAll,
        expectedReplacements = expectedReplacements,
    )

    suspend fun rebuildSignApk(
        projectDir: String,
        outputName: String?,
        install: Boolean,
    ): ApkProjectCommandResult = developerEnvironmentService.rebuildSignApk(
        projectDir = projectDir,
        outputName = outputName,
        install = install,
    )

    fun openEnvironmentSetup(targetId: String): EnvironmentActionResult = when (targetId) {
        "all_files_access" -> developerEnvironmentService.openAllFilesAccessSettings()
        "install_unknown_apps" -> developerEnvironmentService.openInstallUnknownAppsSettings()
        else -> developerEnvironmentService.openSetupTarget(targetId)
    }

    fun getTermuxBootstrapScript(profile: String): String =
        developerEnvironmentService.manualBootstrapScript(profile)

    suspend fun runTermuxCommand(
        command: String,
        workdir: String = TermuxBridge.TERMUX_HOME,
        timeoutSeconds: Int = 120,
        background: Boolean = true,
        stdin: String? = null,
    ): TermuxRunResult = developerEnvironmentService.runTermuxCommand(
        command = command,
        workdir = workdir,
        timeoutSeconds = timeoutSeconds,
        background = background,
        stdin = stdin,
    )

    fun inspectNoRootCapabilities(): NoRootCapabilityReport = noRootPowerService.inspect()

    fun openNoRootSetupTarget(target: String): NoRootSetupResult = noRootPowerService.openSetup(target)

    suspend fun inspectRootAccess(): RootAccessReport =
        rootAccessService.inspect()

    suspend fun configureRootAccess(): RootConfigureResult =
        rootAccessService.configure()

    suspend fun runRootCommand(command: String, timeoutSeconds: Int): ShellCommandResult =
        rootAccessService.runRootCommand(command, timeoutSeconds)

    suspend fun listInstalledApps(query: String = ""): List<InstalledAppEntry> = withContext(Dispatchers.IO) {
        val normalizedQuery = query.trim().lowercase(Locale.getDefault())
        val packages = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            packageManager.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getInstalledPackages(0)
        }

        val entriesByPackage = linkedMapOf<String, InstalledAppEntry>()
        packages
            .mapNotNull { pkg ->
                installedAppEntryFromPackage(
                    packageName = pkg.packageName,
                    appInfo = pkg.applicationInfo,
                    versionName = pkg.versionName,
                )
            }
            .forEach { entry ->
                entriesByPackage[entry.packageName] = entry
            }

        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launcherApps = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                launcherIntent,
                PackageManager.ResolveInfoFlags.of(0),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(launcherIntent, 0)
        }

        launcherApps.forEach { resolveInfo ->
            val packageName = resolveInfo.activityInfo?.packageName.orEmpty()
            if (packageName.isBlank() || entriesByPackage.containsKey(packageName)) {
                return@forEach
            }
            val appInfo = runCatching {
                packageManager.getApplicationInfo(packageName, 0)
            }.getOrNull() ?: resolveInfo.activityInfo?.applicationInfo
            val versionName = runCatching {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0)).versionName
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.getPackageInfo(packageName, 0).versionName
                }
            }.getOrNull()
            installedAppEntryFromResolveInfo(resolveInfo, appInfo, versionName)?.let { entry ->
                entriesByPackage[entry.packageName] = entry
            }
        }

        entriesByPackage
            .values
            .filter { entry ->
                if (normalizedQuery.isBlank()) {
                    true
                } else {
                    entry.label.lowercase(Locale.getDefault()).contains(normalizedQuery) ||
                        entry.packageName.lowercase(Locale.getDefault()).contains(normalizedQuery)
                }
            }
            .sortedWith(
                compareBy<InstalledAppEntry> { it.isSystemApp }
                    .thenBy { it.label.lowercase(Locale.getDefault()) }
                    .thenBy { it.packageName.lowercase(Locale.getDefault()) },
            )
    }

    private fun installedAppEntryFromPackage(
        packageName: String,
        appInfo: ApplicationInfo?,
        versionName: String?,
    ): InstalledAppEntry? {
        val resolvedInfo = appInfo ?: return null
        val apkPath = resolvedInfo.publicSourceDir ?: resolvedInfo.sourceDir ?: return null
        val apkFile = File(apkPath)
        if (!apkFile.exists() || !apkFile.isFile) {
            return null
        }
        val label = runCatching {
            resolvedInfo.loadLabel(packageManager)?.toString()
        }.getOrNull().orEmpty().ifBlank { packageName }
        val isSystemApp = (resolvedInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        return InstalledAppEntry(
            label = label,
            packageName = packageName,
            versionName = versionName.orEmpty(),
            apkPath = apkPath,
            isSystemApp = isSystemApp,
        )
    }

    private fun installedAppEntryFromResolveInfo(
        resolveInfo: android.content.pm.ResolveInfo,
        appInfo: ApplicationInfo?,
        versionName: String?,
    ): InstalledAppEntry? {
        val resolvedInfo = appInfo ?: resolveInfo.activityInfo?.applicationInfo ?: return null
        val packageName = resolveInfo.activityInfo?.packageName ?: return null
        val apkPath = resolvedInfo.publicSourceDir ?: resolvedInfo.sourceDir ?: return null
        val apkFile = File(apkPath)
        if (!apkFile.exists() || !apkFile.isFile) {
            return null
        }
        val label = runCatching {
            resolveInfo.loadLabel(packageManager)?.toString()
        }.getOrNull().orEmpty().ifBlank {
            runCatching { resolvedInfo.loadLabel(packageManager)?.toString() }.getOrNull().orEmpty()
        }.ifBlank { packageName }
        val isSystemApp = (resolvedInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        return InstalledAppEntry(
            label = label,
            packageName = packageName,
            versionName = versionName.orEmpty(),
            apkPath = apkPath,
            isSystemApp = isSystemApp,
        )
    }

    private fun listSingleDocumentEntry(workspaceUri: String, relativePath: String): List<WorkspaceEntry> {
        if (normalizePath(relativePath).isNotBlank()) {
            return emptyList()
        }
        val uri = Uri.parse(workspaceUri)
        val document = DocumentFile.fromSingleUri(context, uri)
        val name = document?.name ?: queryDisplayName(uri) ?: "selected-file"
        return listOf(
            WorkspaceEntry(
                name = name,
                path = name,
                isDirectory = false,
                size = document?.length() ?: 0L,
            ),
        )
    }

    private fun readSingleDocumentText(workspaceUri: String, relativePath: String): String {
        val uri = Uri.parse(workspaceUri)
        ensureSingleDocumentPath(uri, relativePath)
        return context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
            reader.readText()
        } ?: throw FileNotFoundException("Unable to open selected file.")
    }

    private fun writeSingleDocumentText(workspaceUri: String, relativePath: String, content: String) {
        val uri = Uri.parse(workspaceUri)
        ensureSingleDocumentPath(uri, relativePath)
        val outputStream = try {
            context.contentResolver.openOutputStream(uri, "wt")
        } catch (_: Exception) {
            context.contentResolver.openOutputStream(uri, "w")
        }
        outputStream?.bufferedWriter()?.use { writer ->
            writer.write(content)
        } ?: throw FileNotFoundException("Unable to write selected file.")
    }

    private fun searchSingleDocumentText(
        workspaceUri: String,
        query: String,
        relativePath: String,
        maxResults: Int,
    ): List<SearchHit> {
        val uri = Uri.parse(workspaceUri)
        val name = queryDisplayName(uri) ?: "selected-file"
        if (normalizePath(relativePath).isNotBlank() && normalizePath(relativePath) != name) {
            return emptyList()
        }
        val loweredQuery = query.trim().lowercase(Locale.getDefault())
        if (loweredQuery.isBlank()) {
            return emptyList()
        }
        return readSingleDocumentText(workspaceUri, name)
            .lineSequence()
            .mapIndexedNotNull { index, line ->
                if (line.lowercase(Locale.getDefault()).contains(loweredQuery)) {
                    SearchHit(
                        path = name,
                        lineNumber = index + 1,
                        lineText = line.take(280),
                    )
                } else {
                    null
                }
            }
            .take(maxResults)
            .toList()
    }

    private fun resolveShellInvocation(shellPath: String): ShellInvocation {
        val requestedShell = shellPath.trim().ifBlank { "/system/bin/sh" }
        val requestedLower = requestedShell.lowercase(Locale.ROOT)
        if (requestedLower == "su" || requestedLower == "root" || requestedLower.endsWith("/su")) {
            val suExecutable = resolveSuExecutable(requestedShell)
            return ShellInvocation(
                executable = suExecutable,
                argsBeforeCommand = listOf("-c"),
                warning = if (suExecutable == requestedShell || requestedLower == "su" || requestedLower == "root") {
                    ""
                } else {
                    "Configured su path is not executable from this app sandbox: $requestedShell. Using detected su: $suExecutable.\n"
                },
            )
        }

        if (File(requestedShell).canExecute()) {
            return ShellInvocation(
                executable = requestedShell,
                argsBeforeCommand = listOf("-c"),
            )
        }

        return ShellInvocation(
            executable = "/system/bin/sh",
            argsBeforeCommand = listOf("-c"),
            warning = if (requestedShell != "/system/bin/sh") {
                "Configured shell is not executable from this app sandbox: $requestedShell. Fell back to /system/bin/sh.\n"
            } else {
                ""
            },
        )
    }

    private fun resolveSuExecutable(requestedShell: String): String {
        if (requestedShell.contains('/') && File(requestedShell).canExecute()) {
            return requestedShell
        }

        listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/debug_ramdisk/su",
            "/data/adb/magisk/su",
        ).firstOrNull { path -> File(path).canExecute() }?.let { return it }

        return runCatching {
            val process = ProcessBuilder(
                "/system/bin/sh",
                "-c",
                "command -v su 2>/dev/null || which su 2>/dev/null",
            ).start()
            val completed = waitForProcess(process, 2)
            if (!completed) {
                process.destroy()
                return@runCatching "su"
            }
            if (process.exitValue() != 0) {
                return@runCatching "su"
            }
            process.inputStream.bufferedReader().readText()
                .lineSequence()
                .map { it.trim() }
                .firstOrNull { it.isNotBlank() }
                ?: "su"
        }.getOrDefault("su")
    }

    private fun ensureSingleDocumentPath(uri: Uri, relativePath: String) {
        val normalizedPath = normalizePath(relativePath)
        if (normalizedPath.isBlank()) {
            return
        }
        val name = DocumentFile.fromSingleUri(context, uri)?.name ?: queryDisplayName(uri)
        if (name != null && normalizedPath != name) {
            throw FileNotFoundException("Selected file workspace only contains $name, not $relativePath")
        }
    }

    private suspend fun prepareApkPathForTermux(workspaceUri: String?, apkPath: String): String {
        val trimmedPath = apkPath.trim()
        require(trimmedPath.isNotBlank()) { "apk_path cannot be empty" }

        if (trimmedPath.startsWith(TermuxBridge.TERMUX_HOME)) {
            return trimmedPath
        }
        if (trimmedPath.startsWith("/")) {
            val file = File(trimmedPath)
            if (file.exists() && file.isFile) {
                if (isDirectTermuxReadable(file)) {
                    return trimmedPath
                }
                return copyStreamToSharedApkInput(file.name, file.inputStream())
            }
            return trimmedPath
        }
        if (trimmedPath.startsWith("file://")) {
            val path = Uri.parse(trimmedPath).path ?: trimmedPath
            val file = File(path)
            return if (file.exists() && file.isFile) {
                if (isDirectTermuxReadable(file)) {
                    file.absolutePath
                } else {
                    copyStreamToSharedApkInput(file.name, file.inputStream())
                }
            } else {
                path
            }
        }
        if (trimmedPath.startsWith("content://")) {
            val uri = Uri.parse(trimmedPath)
            val name = DocumentFile.fromSingleUri(context, uri)?.name
                ?: queryDisplayName(uri)
                ?: "selected.apk"
            return copyUriToSharedApkInput(uri, name)
        }
        if (workspaceUri.isNullOrBlank()) {
            return trimmedPath
        }

        if (isFileWorkspace(workspaceUri)) {
            val root = rootFile(workspaceUri)
            if (root.isFile && (trimmedPath == root.name || normalizePath(trimmedPath).isBlank())) {
                if (isDirectTermuxReadable(root)) {
                    return root.absolutePath
                }
                return copyStreamToSharedApkInput(root.name, root.inputStream())
            }
            val file = resolveFile(workspaceUri, trimmedPath)
            if (isDirectTermuxReadable(file)) {
                return file.absolutePath
            }
            return copyStreamToSharedApkInput(file.name, file.inputStream())
        }
        if (isSingleDocumentWorkspace(workspaceUri)) {
            val uri = Uri.parse(workspaceUri)
            val name = DocumentFile.fromSingleUri(context, uri)?.name ?: queryDisplayName(uri) ?: "selected.apk"
            ensureSingleDocumentPath(uri, trimmedPath)
            return copyUriToSharedApkInput(uri, name)
        }

        val document = resolveDocument(workspaceUri, trimmedPath)
            ?: throw FileNotFoundException("APK not found in workspace: $trimmedPath")
        if (document.isDirectory) {
            throw IllegalArgumentException("APK path is a directory: $trimmedPath")
        }
        return copyUriToSharedApkInput(document.uri, document.name ?: File(trimmedPath).name)
    }

    private fun copyUriToSharedApkInput(uri: Uri, displayName: String): String {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw FileNotFoundException("Unable to open APK input: $displayName")
        return copyStreamToSharedApkInput(displayName, input)
    }

    private fun copyStreamToSharedApkInput(displayName: String, inputStream: InputStream): String {
        val safeName = displayName
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .ifBlank { "input.apk" }
        val directory = File(Environment.getExternalStorageDirectory(), "Download/Linodx/apk-inputs")
        if (!directory.exists() && !directory.mkdirs()) {
            throw IllegalStateException("无法创建 APK 共享目录：${directory.absolutePath}。请先给 Linodx 授予全部文件访问权限。")
        }
        val target = File(directory, "${System.currentTimeMillis()}-$safeName")
        inputStream.use { input ->
            target.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        if (!target.isFile || target.length() <= 0L) {
            throw IllegalStateException("APK 复制到共享目录失败：${target.absolutePath}")
        }
        return target.absolutePath
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\"'\"'") + "'"

    private fun isDirectTermuxReadable(file: File): Boolean {
        val path = file.absolutePath
        return file.isFile && (
            path.startsWith(TermuxBridge.TERMUX_HOME) ||
                path.startsWith("/storage/") ||
                path.startsWith("/sdcard/") ||
                path.startsWith("/mnt/")
            )
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index >= 0) cursor.getString(index) else null
                    } else {
                        null
                    }
                }
        }.getOrNull()
    }

    private fun resolveTreeWorkspacePath(uri: Uri): String? {
        return runCatching {
            val documentId = DocumentsContract.getTreeDocumentId(uri)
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
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun sanitizeImportedName(value: String): String {
        val cleaned = value.replace(Regex("""[\\/:*?"<>|]"""), "_").trim()
        return cleaned.ifBlank { "imported-file" }
    }

    private fun copyFileIntoEditorWorkspace(file: File, originalName: String): EditorWorkspaceBinding {
        return createEditorImportWorkspace(originalName) { targetFile ->
            file.inputStream().use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        }
    }

    private fun copyTreeIntoEditorWorkspace(
        rootDocument: DocumentFile,
        originalName: String,
    ): EditorWorkspaceBinding {
        val safeName = sanitizeImportedName(originalName)
        val importRoot = File(context.filesDir, "editor-imports")
        val workspaceDir = File(importRoot, "${System.currentTimeMillis()}-$safeName")
        workspaceDir.mkdirs()
        copyDocumentTree(rootDocument, workspaceDir)
        return EditorWorkspaceBinding(
            workspacePath = workspaceDir.absolutePath,
            initialFile = null,
        )
    }

    private fun copyDocumentTree(source: DocumentFile, targetDirectory: File) {
        source.listFiles().forEach { child ->
            val childName = child.name ?: return@forEach
            if (child.isDirectory) {
                val directory = File(targetDirectory, childName)
                directory.mkdirs()
                copyDocumentTree(child, directory)
            } else {
                val targetFile = File(targetDirectory, childName)
                context.contentResolver.openInputStream(child.uri)?.use { input ->
                    targetFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }
        }
    }

    private fun createEditorImportWorkspace(
        originalName: String,
        writer: (File) -> Unit,
    ): EditorWorkspaceBinding {
        val safeName = sanitizeImportedName(originalName)
        val importRoot = File(context.filesDir, "editor-imports")
        val workspaceDir = File(importRoot, "${System.currentTimeMillis()}-$safeName")
        workspaceDir.mkdirs()
        val targetFile = File(workspaceDir, safeName)
        writer(targetFile)
        return EditorWorkspaceBinding(
            workspacePath = workspaceDir.absolutePath,
            initialFile = targetFile.absolutePath.takeUnless { it.endsWith(".apk", ignoreCase = true) },
        )
    }

    private fun resolveDocument(workspaceUri: String, relativePath: String): DocumentFile? {
        val root = DocumentFile.fromTreeUri(context, Uri.parse(workspaceUri)) ?: return null
        val normalizedPath = normalizePath(relativePath)
        if (normalizedPath.isBlank()) {
            return root
        }

        var current: DocumentFile? = root
        normalizedPath.split("/").forEach { segment ->
            current = current?.listFiles()?.firstOrNull { child -> child.name == segment }
        }
        return current
    }

    private fun isFileWorkspace(workspaceUri: String): Boolean =
        workspaceUri.startsWith("file://") || workspaceUri.startsWith("/")

    private fun isSingleDocumentWorkspace(workspaceUri: String): Boolean {
        if (!workspaceUri.startsWith("content://")) {
            return false
        }
        val uri = Uri.parse(workspaceUri)
        return !isTreeUriCompat(uri)
    }

    private fun isTreeUriCompat(uri: Uri): Boolean =
        uri.pathSegments.any { segment -> segment == "tree" }

    private fun rootFile(workspaceUri: String): File {
        return if (workspaceUri.startsWith("file://")) {
            File(Uri.parse(workspaceUri).path ?: "/sdcard")
        } else {
            File(workspaceUri)
        }
    }

    private fun resolveFile(workspaceUri: String, relativePath: String): File {
        val root = rootFile(workspaceUri).canonicalFile
        val normalizedPath = normalizePath(relativePath)
        if (root.isFile) {
            if (normalizedPath.isBlank() || normalizedPath == root.name) {
                return root
            }
            throw IllegalArgumentException("File workspace does not contain nested path: $relativePath")
        }
        val target = if (normalizedPath.isBlank()) {
            root
        } else {
            File(root, normalizedPath)
        }.canonicalFile

        if (target.path != root.path && !target.path.startsWith(root.path + File.separator)) {
            throw IllegalArgumentException("路径越界: $relativePath")
        }
        return target
    }

    private fun listFileEntries(workspaceUri: String, relativePath: String): List<WorkspaceEntry> {
        val directory = resolveFile(workspaceUri, relativePath)
        ensureLocalPathAccessible(directory, expectDirectory = true)
        if (!directory.exists()) {
            throw FileNotFoundException("目录不存在: ${relativePath.ifBlank { "/" }}")
        }
        if (!directory.isDirectory) {
            throw IllegalArgumentException("不是目录: $relativePath")
        }

        return (directory.listFiles()
            ?: throw IllegalStateException(buildLocalAccessDeniedMessage(directory, expectDirectory = true)))
            ?.map { child ->
                WorkspaceEntry(
                    name = child.name,
                    path = joinPath(relativePath, child.name),
                    isDirectory = child.isDirectory,
                    size = child.length(),
                )
            }
            ?.sortedWith(
                compareByDescending<WorkspaceEntry> { it.isDirectory }
                    .thenBy { it.name.lowercase(Locale.getDefault()) },
            )
            .orEmpty()
    }

    private fun searchFileText(
        workspaceUri: String,
        query: String,
        relativePath: String,
        maxResults: Int,
        maxFiles: Int,
    ): List<SearchHit> {
        val root = resolveFile(workspaceUri, relativePath)
        val loweredQuery = query.trim().lowercase(Locale.getDefault())
        if (loweredQuery.isBlank() || !root.exists()) {
            return emptyList()
        }

        val results = mutableListOf<SearchHit>()
        var scannedFiles = 0

        fun walk(file: File) {
            if (results.size >= maxResults || scannedFiles >= maxFiles) {
                return
            }

            if (file.isDirectory) {
                if (file.name in skippedDirectories) {
                    return
                }
                file.listFiles()
                    ?.sortedBy { it.name.lowercase(Locale.getDefault()) }
                    ?.forEach { child -> walk(child) }
                return
            }

            scannedFiles += 1
            if (!looksLikeText(file.name)) {
                return
            }

            val text = runCatching { file.readText() }.getOrNull() ?: return
            val relative = file.canonicalFile.relativeTo(rootFile(workspaceUri).canonicalFile)
                .path
                .replace(File.separatorChar, '/')

            text.lineSequence().forEachIndexed { index, line ->
                if (line.lowercase(Locale.getDefault()).contains(loweredQuery)) {
                    results += SearchHit(
                        path = relative,
                        lineNumber = index + 1,
                        lineText = line.take(280),
                    )
                }
            }
        }

        walk(root)
        return results.take(maxResults)
    }

    private fun ensureFile(workspaceUri: String, relativePath: String): DocumentFile? {
        val root = DocumentFile.fromTreeUri(context, Uri.parse(workspaceUri)) ?: return null
        val segments = normalizePath(relativePath).split("/")
        val fileName = segments.lastOrNull() ?: return null
        var current = root

        segments.dropLast(1).forEach { segment ->
            val existing = current.listFiles().firstOrNull { child -> child.name == segment }
            current = if (existing != null) {
                existing
            } else {
                current.createDirectory(segment) ?: return null
            }
        }

        val existingFile = current.listFiles().firstOrNull { child -> child.name == fileName }
        return existingFile ?: current.createFile("text/plain", fileName)
    }

    private fun normalizePath(path: String): String = path
        .replace("\\", "/")
        .trim()
        .removePrefix("/")
        .removeSuffix("/")

    private fun joinPath(base: String, leaf: String): String = if (base.isBlank()) leaf else "$base/$leaf"

    private fun countOccurrences(text: String, needle: String): Int {
        if (needle.isEmpty()) {
            return 0
        }

        var count = 0
        var index = 0
        while (true) {
            val next = text.indexOf(needle, startIndex = index)
            if (next == -1) {
                return count
            }
            count += 1
            index = next + needle.length
        }
    }

    private fun readStream(inputStream: InputStream, output: StringBuilder) {
        inputStream.bufferedReader().use { reader ->
            val buffer = CharArray(4096)
            while (true) {
                val read = reader.read(buffer)
                if (read == -1) {
                    break
                }
                val remaining = MAX_SHELL_OUTPUT_CHARS - output.length
                if (remaining > 0) {
                    output.append(buffer, 0, minOf(read, remaining))
                }
            }
        }
    }

    private fun waitForProcess(process: Process, timeoutSeconds: Int): Boolean {
        val deadlineMillis = System.currentTimeMillis() + timeoutSeconds * 1_000L
        while (System.currentTimeMillis() < deadlineMillis) {
            try {
                process.exitValue()
                return true
            } catch (_: IllegalThreadStateException) {
                Thread.sleep(50)
            }
        }
        return try {
            process.exitValue()
            true
        } catch (_: IllegalThreadStateException) {
            false
        }
    }

    private fun looksLikeText(fileName: String): Boolean {
        val extension = canonicalExtension(fileName)
        return extension !in binaryExtensions
    }

    private fun isFrontendPreviewable(fileName: String): Boolean {
        return canonicalExtension(fileName) in frontendDocumentExtensions
    }

    private fun canonicalExtension(fileName: String): String {
        val segments = fileName
            .lowercase(Locale.getDefault())
            .split('.')
            .filter { it.isNotBlank() }
        if (segments.isEmpty()) {
            return ""
        }
        val last = segments.last()
        if (last == "txt" && segments.size >= 2) {
            val previous = segments[segments.lastIndex - 1]
            if (previous in aliasAwareExtensions) {
                return previous
            }
        }
        return last
    }

    private fun detectPrimaryFile(workspacePath: String, preferredName: String? = null): File? {
        val directory = File(workspacePath)
        if (!directory.exists()) {
            return null
        }
        if (directory.isFile) {
            return directory
        }
        val files = directory.listFiles().orEmpty().filter { it.isFile }
        preferredName?.let { preferred ->
            files.firstOrNull { it.name.equals(preferred, ignoreCase = true) }?.let { return it }
        }
        return files.sortedBy { it.name.lowercase(Locale.getDefault()) }.firstOrNull()
    }

    private fun listFilesystemNodes(directoryPath: String): List<ResourceNode> {
        val directory = File(directoryPath)
        ensureLocalPathAccessible(directory, expectDirectory = true)
        if (!directory.exists()) {
            throw FileNotFoundException("目录不存在: $directoryPath")
        }
        if (!directory.isDirectory) {
            throw IllegalArgumentException("不是目录: $directoryPath")
        }
        return (directory.listFiles()
            ?: throw IllegalStateException(buildLocalAccessDeniedMessage(directory, expectDirectory = true)))
            ?.filterNot { it.name in skippedDirectories }
            ?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase(Locale.getDefault()) })
            ?.map { file ->
                val (type, previewKind, editable) = classifyLocalFile(file)
                ResourceNode(
                    id = file.absolutePath,
                    name = file.name,
                    path = file.absolutePath,
                    type = type,
                    size = file.length(),
                    childrenLoaded = file.isDirectory,
                    editable = editable,
                    previewKind = previewKind,
                    isDirectory = file.isDirectory,
                )
            }
            .orEmpty()
    }

    private fun listApkContainerNodes(
        apkFilePath: String,
        internalPath: String,
    ): List<ResourceNode> {
        val apkFile = File(apkFilePath)
        if (!apkFile.exists() || !apkFile.isFile) {
            throw FileNotFoundException("APK 文件不存在: $apkFilePath")
        }
        val normalized = normalizePath(internalPath)
        val prefix = normalized.takeIf { it.isNotBlank() }?.let { "$it/" } ?: ""
        val nodes = linkedMapOf<String, ResourceNode>()

        ZipFile(apkFile).use { zip ->
            zip.entries().asSequence().forEach { entry ->
                val fullName = entry.name.removePrefix("/")
                if (fullName.isBlank()) return@forEach
                if (prefix.isNotBlank()) {
                    if (!fullName.startsWith(prefix)) return@forEach
                    if (fullName == prefix.removeSuffix("/")) return@forEach
                }
                val remainder = if (prefix.isBlank()) fullName else fullName.removePrefix(prefix)
                if (remainder.isBlank()) return@forEach
                val childName = remainder.substringBefore('/')
                val isDirectory = remainder.contains('/')
                val childPath = if (normalized.isBlank()) childName else joinPath(normalized, childName)
                if (nodes.containsKey(childPath)) return@forEach
                val type = when {
                    isDirectory -> ResourceType.DIRECTORY
                    childName.endsWith(".apk", ignoreCase = true) -> ResourceType.APK_FILE
                    childName.substringAfterLast('.', "").lowercase(Locale.getDefault()) in imageExtensions -> ResourceType.IMAGE
                    looksLikeText(childName) -> ResourceType.TEXT
                    else -> ResourceType.BINARY
                }
                val previewKind = when {
                    isDirectory -> ResourcePreviewKind.DIRECTORY
                    type == ResourceType.IMAGE -> ResourcePreviewKind.IMAGE
                    type == ResourceType.TEXT -> ResourcePreviewKind.TEXT
                    type == ResourceType.APK_FILE -> ResourcePreviewKind.APK_INFO
                    else -> ResourcePreviewKind.BINARY_INFO
                }
                nodes[childPath] = ResourceNode(
                    id = childPath,
                    name = childName,
                    path = childPath,
                    type = if (!isDirectory) ResourceType.ZIP_ENTRY else type,
                    size = if (isDirectory) 0L else entry.size.coerceAtLeast(0L),
                    childrenLoaded = isDirectory,
                    editable = false,
                    previewKind = previewKind,
                    isDirectory = isDirectory,
                )
            }
        }

        return nodes.values.sortedWith(
            compareByDescending<ResourceNode> { it.isDirectory }
                .thenBy { it.name.lowercase(Locale.getDefault()) },
        )
    }

    private fun classifyLocalFile(file: File): Triple<ResourceType, ResourcePreviewKind, Boolean> {
        if (file.isDirectory) {
            return Triple(ResourceType.DIRECTORY, ResourcePreviewKind.DIRECTORY, false)
        }
        val extension = canonicalExtension(file.name)
        return when {
            extension == "apk" -> Triple(ResourceType.APK_FILE, ResourcePreviewKind.APK_INFO, false)
            isFrontendPreviewable(file.name) -> Triple(ResourceType.TEXT, ResourcePreviewKind.WEB, true)
            extension in imageExtensions -> Triple(ResourceType.IMAGE, ResourcePreviewKind.IMAGE, false)
            looksLikeText(file.name) -> Triple(ResourceType.TEXT, ResourcePreviewKind.TEXT, true)
            else -> Triple(ResourceType.BINARY, ResourcePreviewKind.BINARY_INFO, false)
        }
    }

    private fun openFilesystemPreview(
        workspace: ResourceWorkspaceState,
        file: File,
    ): ResourcePreviewState {
        ensureLocalPathAccessible(file, expectDirectory = file.isDirectory)
        if (!file.exists()) {
            throw FileNotFoundException("文件不存在: ${file.absolutePath}")
        }
        val (type, previewKind, editable) = classifyLocalFile(file)
        val relativePath = runCatching {
            file.absoluteFile.relativeTo(File(workspace.localMirrorPath).absoluteFile).path.replace(File.separatorChar, '/')
        }.getOrDefault(file.name)
        return when {
            file.isDirectory -> ResourcePreviewState(
                path = file.absolutePath,
                title = file.name.ifBlank { workspace.displayName },
                relativePath = relativePath,
                kind = ResourcePreviewKind.DIRECTORY,
                type = ResourceType.DIRECTORY,
                info = buildInfoMap(
                    "路径" to file.absolutePath,
                    "类型" to "目录",
                    "子项数量" to (file.listFiles()?.size ?: 0).toString(),
                ),
                message = "点击目录项可继续进入，查看其内部文件。",
            )

            previewKind == ResourcePreviewKind.TEXT || previewKind == ResourcePreviewKind.WEB -> ResourcePreviewState(
                path = file.absolutePath,
                title = file.name,
                relativePath = relativePath,
                kind = previewKind,
                type = type,
                editable = editable,
                textContent = file.readText(),
                originalTextContent = file.readText(),
                mimeType = guessMimeType(file.name),
                size = file.length(),
                info = buildInfoMap(
                    "路径" to file.absolutePath,
                    "大小" to formatBytes(file.length()),
                    "类型" to "文本",
                ),
            )

            previewKind == ResourcePreviewKind.IMAGE -> ResourcePreviewState(
                path = file.absolutePath,
                title = file.name,
                relativePath = relativePath,
                kind = ResourcePreviewKind.IMAGE,
                type = ResourceType.IMAGE,
                imagePath = file.absolutePath,
                mimeType = guessMimeType(file.name),
                size = file.length(),
                info = buildInfoMap(
                    "路径" to file.absolutePath,
                    "大小" to formatBytes(file.length()),
                    "类型" to "图片",
                ),
            )

            previewKind == ResourcePreviewKind.APK_INFO -> buildApkInfoPreview(workspace, file)

            else -> ResourcePreviewState(
                path = file.absolutePath,
                title = file.name,
                relativePath = relativePath,
                kind = ResourcePreviewKind.BINARY_INFO,
                type = type,
                mimeType = guessMimeType(file.name),
                size = file.length(),
                info = buildInfoMap(
                    "路径" to file.absolutePath,
                    "大小" to formatBytes(file.length()),
                    "类型" to "二进制",
                ),
                message = "该文件暂不提供直接编辑，可用外部工具打开，或切换到解包工程后继续分析。",
            )
        }
    }

    private fun openApkContainerEntry(
        workspace: ResourceWorkspaceState,
        nodePath: String,
    ): ResourcePreviewState {
        val apkFilePath = workspace.apkFilePath ?: throw FileNotFoundException("APK 文件不存在")
        if (nodePath.isBlank()) {
            return buildApkInfoPreview(workspace, File(apkFilePath))
        }
        ZipFile(apkFilePath).use { zip ->
            val directEntry = zip.getEntry(nodePath)
            if (directEntry != null && !directEntry.isDirectory) {
                val fileName = File(nodePath).name
                val type = when {
                    fileName.substringAfterLast('.', "").lowercase(Locale.getDefault()) in imageExtensions -> ResourceType.IMAGE
                    looksLikeText(fileName) -> ResourceType.TEXT
                    else -> ResourceType.ZIP_ENTRY
                }
                return if (type == ResourceType.TEXT) {
                    val content = zip.getInputStream(directEntry).bufferedReader().use { it.readText() }
                    ResourcePreviewState(
                        path = nodePath,
                        title = fileName,
                        relativePath = nodePath,
                        kind = ResourcePreviewKind.TEXT,
                        type = ResourceType.ZIP_ENTRY,
                        editable = false,
                        textContent = content,
                        originalTextContent = content,
                        size = directEntry.size.coerceAtLeast(0L),
                        info = buildInfoMap(
                            "APK 内路径" to nodePath,
                            "大小" to formatBytes(directEntry.size.coerceAtLeast(0L)),
                            "类型" to "容器文本",
                        ),
                    )
                } else {
                    ResourcePreviewState(
                        path = nodePath,
                        title = fileName,
                        relativePath = nodePath,
                        kind = ResourcePreviewKind.BINARY_INFO,
                        type = type,
                        size = directEntry.size.coerceAtLeast(0L),
                        info = buildInfoMap(
                            "APK 内路径" to nodePath,
                            "大小" to formatBytes(directEntry.size.coerceAtLeast(0L)),
                            "类型" to if (type == ResourceType.IMAGE) "容器图片" else "容器二进制",
                        ),
                        message = "当前是 APK 容器视图。若要直接修改，请等待后台解包完成后切到 APK 工程模式。",
                    )
                }
            }
        }
        return ResourcePreviewState(
            path = nodePath,
            title = File(nodePath).name.ifBlank { workspace.displayName },
            relativePath = nodePath,
            kind = ResourcePreviewKind.DIRECTORY,
            type = ResourceType.DIRECTORY,
            info = buildInfoMap(
                "APK 容器目录" to nodePath,
                "模式" to "APK 容器",
            ),
            message = "这是 APK 容器目录，点击子项可继续查看，后台解包完成后会自动切换到工程模式。",
        )
    }

    private fun buildApkInfoPreview(
        workspace: ResourceWorkspaceState,
        file: File,
        packageName: String? = null,
    ): ResourcePreviewState {
        return ResourcePreviewState(
            path = file.absolutePath,
            title = file.name,
            relativePath = file.name,
            kind = ResourcePreviewKind.APK_INFO,
            type = if (workspace.rootType == ResourceType.INSTALLED_APP) ResourceType.INSTALLED_APP else ResourceType.APK_FILE,
            size = file.length(),
            info = buildInfoMap(
                "APK 路径" to file.absolutePath,
                "大小" to formatBytes(file.length()),
                "包名" to (packageName ?: "待解析"),
                "当前模式" to if (workspace.currentMode == ResourceMode.APK_PROJECT) "APK 工程" else "APK 容器",
            ),
            message = "可先浏览 APK 容器结构，Linodx 也会在后台自动解包，完成后切到 APK 工程模式。",
        )
    }

    private fun findPreferredProjectPreview(workspace: ResourceWorkspaceState): ResourcePreviewState? {
        val projectDir = workspace.apkProjectDir ?: return null
        val candidates = listOf(
            File(projectDir, "apktool/AndroidManifest.xml"),
            File(projectDir, "jadx/resources/AndroidManifest.xml"),
            File(projectDir, "unzip/AndroidManifest.xml"),
        )
        val target = candidates.firstOrNull { it.exists() && it.isFile } ?: return null
        return openFilesystemPreview(workspace, target)
    }

    private fun buildInfoMap(vararg pairs: Pair<String, String>): Map<String, String> =
        linkedMapOf<String, String>().apply {
            pairs.forEach { (key, value) ->
                if (value.isNotBlank()) {
                    put(key, value)
                }
            }
        }

    private fun ensureLocalPathAccessible(file: File, expectDirectory: Boolean? = null) {
        diagnoseLocalPathIssue(file, expectDirectory)?.let { message ->
            throw IllegalStateException(message)
        }
    }

    private fun buildLocalAccessDeniedMessage(
        file: File,
        expectDirectory: Boolean? = null,
    ): String {
        return diagnoseLocalPathIssue(file, expectDirectory)
            ?: if (expectDirectory == true) {
                "系统拒绝访问目录：${file.absolutePath}"
            } else {
                "系统拒绝访问文件：${file.absolutePath}"
            }
    }

    private fun diagnoseLocalPathIssue(
        file: File,
        expectDirectory: Boolean? = null,
    ): String? {
        val normalizedPath = runCatching { file.absoluteFile.path.replace('\\', '/') }
            .getOrDefault(file.path.replace('\\', '/'))
        val externalRoots = listOf(
            "/sdcard",
            "/storage/emulated/0",
            Environment.getExternalStorageDirectory().absolutePath.replace('\\', '/'),
        ).distinct()
        val inExternalStorage = externalRoots.any { root ->
            normalizedPath == root || normalizedPath.startsWith("$root/")
        }
        val inOtherAppPrivateDir =
            (normalizedPath.startsWith("/data/data/") || normalizedPath.startsWith("/data/user/0/")) &&
                appPrivatePrefixes.none { prefix ->
                    normalizedPath == prefix || normalizedPath.startsWith("$prefix/")
                }

        if (inOtherAppPrivateDir) {
            return "这是其他应用的私有目录，Android ${Build.VERSION.RELEASE} 无 Root 不能直接访问：$normalizedPath"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            inExternalStorage &&
            !Environment.isExternalStorageManager()
        ) {
            return "当前手机还没有给 Linodx 全部文件访问权限，无法访问：$normalizedPath。请先到设置里点“全部文件权限”。"
        }

        if (expectDirectory == true && file.exists() && !file.canRead()) {
            return "系统拒绝读取目录：$normalizedPath。请检查全部文件权限，或改用文件夹授权方式重新接入。"
        }

        if (expectDirectory == false && file.exists() && !file.canRead()) {
            return "系统拒绝读取文件：$normalizedPath。请检查全部文件权限，或改用文件选择器重新接入。"
        }

        return null
    }

    private fun guessMimeType(fileName: String): String =
        when (canonicalExtension(fileName)) {
            "xml" -> "text/xml"
            "json" -> "application/json"
            "js" -> "text/javascript"
            "ts" -> "text/typescript"
            "html", "htm" -> "text/html"
            "css" -> "text/css"
            "svg" -> "image/svg+xml"
            "md" -> "text/markdown"
            "smali", "kt", "java", "txt", "log" -> "text/plain"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            else -> "application/octet-stream"
        }

    private fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024L -> "${bytes} B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    private companion object {
        const val MAX_SHELL_TIMEOUT_SECONDS = 120
        const val MAX_SHELL_OUTPUT_CHARS = 32_000
    }
}
