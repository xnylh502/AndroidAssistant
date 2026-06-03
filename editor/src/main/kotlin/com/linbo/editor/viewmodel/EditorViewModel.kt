package com.linbo.editor.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.linbo.editor.EditorClientBridge
import com.linbo.editor.EditorClientEvent
import com.linbo.editor.EditorHostBridge
import com.linbo.editor.EditorHostEvent
import com.linbo.editor.HostTerminalLine
import com.linbo.editor.analysis.CAnalyzer
import com.linbo.editor.data.EditorSettingsStore
import com.linbo.editor.data.LayoutState
import com.linbo.editor.data.SessionStateManager
import com.linbo.editor.data.SnippetManager
import com.linbo.editor.files.FileManager
import com.linbo.editor.model.*
import com.linbo.editor.ui.theme.EditorColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class EditorUiState(
    // ─── 工作区 ──────────────────────────────────────
    val workspacePath: String = "",
    val workspaceName: String = "",

    // ─── 文件树 ──────────────────────────────────────
    val fileTree: List<FileNode> = emptyList(),
    val fileTreeLoading: Boolean = false,

    // ─── 标签页 ──────────────────────────────────────
    val tabs: List<EditorTab> = emptyList(),
    val activeTabId: String? = null,

    // ─── 布局状态 ────────────────────────────────────
    val showSidebar: Boolean = false,
    val sidebarView: SidebarView = SidebarView.EXPLORER,
    val sidebarWidth: Float = 260f,
    val showBottomPanel: Boolean = false,
    val bottomPanelTab: BottomPanelTab = BottomPanelTab.TERMINAL,
    val bottomPanelHeight: Float = 220f,
    val showCommandPalette: Boolean = false,
    val showSearchPanel: Boolean = false,

    // ─── 编辑器配置 ──────────────────────────────────
    val config: EditorConfig = EditorConfig(),
    val colors: EditorColors = EditorColors.DarkModern,
    val isDarkTheme: Boolean = true,

    // ─── 搜索 ───────────────────────────────────────
    val searchQuery: String = "",
    val searchResults: List<SearchResult> = emptyList(),
    val isSearching: Boolean = false,
    val searchCaseSensitive: Boolean = false,
    val searchRegex: Boolean = false,
    val searchWholeWord: Boolean = false,
    val replaceQuery: String = "",
    val showReplace: Boolean = false,

    // ─── 终端 ───────────────────────────────────────
    val terminalLines: List<TerminalLine> = emptyList(),
    val terminalInput: String = "",
    val terminalCwd: String = "",
    val terminalTitle: String = "android-terminal",
    val terminalRunning: Boolean = false,

    // ─── 问题面板 ────────────────────────────────────
    val diagnostics: List<DiagnosticItem> = emptyList(),

    // ─── 输出面板 ────────────────────────────────────
    val outputLines: List<String> = emptyList(),
    val highlightedFile: FileHighlight? = null,

    // ─── Git ────────────────────────────────────────
    val gitStatus: GitStatus = GitStatus(),

    // ─── 命令面板 ────────────────────────────────────
    val commands: List<CommandEntry> = emptyList(),
    val commandFilter: String = "",
) {
    val activeTab: EditorTab? get() = tabs.firstOrNull { it.id == activeTabId }
    val activeFile: EditorFile? get() = activeTab?.file
    val hasModifiedFiles: Boolean get() = tabs.any { it.file.isModified }
    val errorCount: Int get() = diagnostics.count { it.severity == DiagnosticSeverity.ERROR }
    val warningCount: Int get() = diagnostics.count { it.severity == DiagnosticSeverity.WARNING }
}

class EditorViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    private val fileManager = FileManager()
    val settingsStore = EditorSettingsStore(application)
    val sessionManager = SessionStateManager(application)
    val snippetManager = SnippetManager(application)
    val cAnalyzer = CAnalyzer()

    private var autoSaveJob: Job? = null
    private var analyzeJob: Job? = null
    private var workspaceWatchJob: Job? = null

    // ─── 编辑器操作接口（由 WebView Bridge 调用） ────────────
    var onEditorContentChanged: ((String) -> Unit)? = null
    var onEditorCursorChanged: ((Int, Int) -> Unit)? = null
    var onUndoRequested: (() -> Unit)? = null
    var onRedoRequested: (() -> Unit)? = null
    var onFindRequested: ((String) -> Unit)? = null
    var onReplaceRequested: ((String, String) -> Unit)? = null
    var onGoToLineRequested: ((Int) -> Unit)? = null

    init {
        initCommands()
        restoreSettings()
        observeHostEvents()
    }

    // ─── 设置恢复 ───────────────────────────────────────

    private fun restoreSettings() {
        viewModelScope.launch {
            // 恢复编辑器配置
            try {
                val config = settingsStore.editorConfig.first()
                _state.update { it.copy(
                    config = config,
                    isDarkTheme = config.theme.name.contains("DARK", ignoreCase = true),
                    colors = if (config.theme.name.contains("DARK", ignoreCase = true))
                        EditorColors.DarkModern else EditorColors.LightModern,
                ) }
            } catch (_: Exception) { }

            // 恢复布局状态
            try {
                val layout = settingsStore.layoutState.first()
                _state.update { it.copy(
                    showSidebar = layout.sidebarVisible,
                    sidebarWidth = layout.sidebarWidth,
                    showBottomPanel = layout.bottomPanelVisible,
                    bottomPanelHeight = layout.bottomPanelHeight,
                ) }
            } catch (_: Exception) { }
        }
    }

    private fun observeHostEvents() {
        viewModelScope.launch {
            EditorHostBridge.events.collect { event ->
                when (event) {
                    is EditorHostEvent.SetWorkspace -> {
                        setWorkspace(event.workspacePath)
                        if (!event.initialFile.isNullOrBlank()) {
                            openFileFromHost(event.initialFile)
                        }
                    }

                    is EditorHostEvent.OpenFile -> {
                        openFileFromHost(
                            path = event.filePath,
                            line = event.line,
                            addedLines = event.addedLines,
                            deletedLines = event.deletedLines,
                        )
                    }

                    is EditorHostEvent.AppendTerminal -> {
                        appendTerminalLines(event.lines, event.reveal)
                    }

                    is EditorHostEvent.SyncTerminalState -> {
                        syncTerminalState(event)
                    }

                    is EditorHostEvent.AppendOutput -> {
                        appendOutputLines(event.lines, event.reveal)
                    }

                    EditorHostEvent.RefreshWorkspace -> {
                        refreshFileTree()
                        syncActiveFileFromDisk()
                    }
                }
            }
        }
    }

    /**
     * 恢复上次会话状态 (打开的文件、活跃标签等)
     */
    fun restoreSession() {
        viewModelScope.launch {
            val session = sessionManager.loadSession() ?: return@launch
            val restoredWorkspace = sanitizeLocalPath(session.workspacePath)
            if (!restoredWorkspace.isNullOrBlank() && _state.value.workspacePath.isEmpty()) {
                setWorkspace(restoredWorkspace)
            }
            for (fileState in session.openFiles) {
                val sanitizedPath = sanitizeLocalPath(fileState.path) ?: continue
                val content = if (fileState.unsavedContent != null) {
                    fileState.unsavedContent
                } else {
                    withContext(Dispatchers.IO) { fileManager.readFile(sanitizedPath) }
                } ?: continue
                val file = EditorFile(
                    path = sanitizedPath, name = File(sanitizedPath).name, content = content,
                    cursorLine = fileState.cursorLine, cursorColumn = fileState.cursorColumn,
                    isModified = fileState.isModified,
                )
                val tab = EditorTab(
                    id = UUID.randomUUID().toString(), file = file,
                    isPinned = fileState.isPinned,
                )
                _state.update { it.copy(tabs = it.tabs + tab) }
            }
            // 恢复活跃标签
            if (session.activeFilePath != null) {
                val activePath = sanitizeLocalPath(session.activeFilePath)
                val activeTab = _state.value.tabs.firstOrNull { it.file.path == activePath }
                if (activeTab != null) {
                    _state.update { it.copy(activeTabId = activeTab.id) }
                }
            }
            // 恢复终端历史
            if (session.terminalHistory.isNotEmpty()) {
                _state.update { it.copy(
                    terminalLines = session.terminalHistory.map { line -> TerminalLine(text = line) }
                ) }
            }
        }
    }

    /**
     * 保存当前会话状态
     */
    fun saveSession() {
        viewModelScope.launch {
            val currentState = _state.value
            val session = SessionStateManager.SessionState(
                workspacePath = currentState.workspacePath,
                openFiles = currentState.tabs.map { tab ->
                    SessionStateManager.OpenFileState(
                        path = tab.file.path, name = tab.file.name,
                        cursorLine = tab.file.cursorLine, cursorColumn = tab.file.cursorColumn,
                        isPinned = tab.isPinned, isModified = tab.file.isModified,
                        unsavedContent = if (tab.file.isModified) tab.file.content else null,
                    )
                },
                activeFilePath = currentState.activeFile?.path,
                terminalHistory = currentState.terminalLines.takeLast(100).map { it.text },
            )
            sessionManager.saveSession(session)

            // 同时保存布局状态
            settingsStore.saveLayoutState(LayoutState(
                sidebarVisible = currentState.showSidebar,
                sidebarWidth = currentState.sidebarWidth,
                bottomPanelVisible = currentState.showBottomPanel,
                bottomPanelHeight = currentState.bottomPanelHeight,
            ))
        }
    }

    /**
     * 触发代码分析 (带 debounce)
     */
    private fun triggerAnalysis() {
        val file = _state.value.activeFile ?: return
        if (file.language != Language.C && file.language != Language.CPP) return
        analyzeJob?.cancel()
        analyzeJob = viewModelScope.launch {
            delay(500) // debounce 500ms
            val diagnostics = cAnalyzer.analyze(file.path, file.content)
            _state.update { it.copy(diagnostics = diagnostics) }
        }
    }

    fun dispatch(action: EditorAction) {
        when (action) {
            is EditorAction.OpenFile -> openFile(action.path)
            is EditorAction.CloseTab -> closeTab(action.tabId)
            is EditorAction.SelectTab -> selectTab(action.tabId)
            is EditorAction.SaveFile -> saveFile(action.tabId)
            is EditorAction.SaveAll -> saveAll()
            is EditorAction.Undo -> { onUndoRequested?.invoke() }
            is EditorAction.Redo -> { onRedoRequested?.invoke() }
            is EditorAction.Find -> startSearch(action.query, action.isRegex, action.caseSensitive)
            is EditorAction.Replace -> replaceText(action.query, action.replacement)
            is EditorAction.ToggleSidebar -> toggleSidebar()
            is EditorAction.ToggleBottomPanel -> toggleBottomPanel()
            is EditorAction.SwitchSidebarView -> switchSidebarView(action.view)
            is EditorAction.SwitchBottomTab -> switchBottomTab(action.tab)
            is EditorAction.ToggleCommandPalette -> toggleCommandPalette()
            is EditorAction.GoToLine -> goToLine(action.line)
            is EditorAction.ChangeLanguage -> changeLanguage(action.language)
            is EditorAction.ChangeEncoding -> changeEncoding(action.encoding)
            is EditorAction.ChangeLineEnding -> changeLineEnding(action.lineEnding)
            is EditorAction.RunTerminalCommand -> runTerminalCommand(action.command)
            is EditorAction.UpdateConfig -> updateConfig(action.config)
            is EditorAction.CreateFile -> createNewFile(action.parentPath, action.name)
            is EditorAction.CreateFolder -> createNewFolder(action.parentPath, action.name)
            is EditorAction.DeleteFile -> deleteFile(action.path)
            is EditorAction.RenameFile -> renameFile(action.oldPath, action.newName)
        }
    }

    // ─── 工作区管理 ──────────────────────────────────────

    fun setWorkspace(path: String) {
        val sanitizedInput = sanitizeLocalPath(path) ?: return
        val candidate = File(sanitizedInput)
        val normalizedWorkspace = when {
            candidate.exists() && candidate.isFile -> candidate.parentFile?.absolutePath ?: candidate.absolutePath
            else -> candidate.absolutePath
        }
        val existingState = _state.value
        val workspaceName = File(normalizedWorkspace).name.ifBlank { normalizedWorkspace }
        val retainedTabs = existingState.tabs.filter { tab ->
            sanitizeLocalPath(tab.file.path)?.startsWith(normalizedWorkspace) == true
        }
        val nextActiveTabId = existingState.activeTabId
            ?.takeIf { activeId -> retainedTabs.any { it.id == activeId } }
            ?: retainedTabs.firstOrNull()?.id
        _state.update {
            it.copy(
                workspacePath = normalizedWorkspace,
                workspaceName = workspaceName,
                terminalCwd = normalizedWorkspace,
                tabs = retainedTabs,
                activeTabId = nextActiveTabId,
                highlightedFile = null,
                sidebarView = SidebarView.EXPLORER,
                showSidebar = retainedTabs.isEmpty(),
            )
        }
        loadFileTree(normalizedWorkspace)
        startWorkspaceWatcher(normalizedWorkspace)
        // 持久化工作区 + 记录最近项目
        viewModelScope.launch {
            settingsStore.saveWorkspaceState(normalizedWorkspace, workspaceName)
            settingsStore.addRecentProject(normalizedWorkspace)
        }
        if (candidate.exists() && candidate.isFile) {
            openFile(candidate.absolutePath)
        }
    }

    private fun loadFileTree(rootPath: String) {
        viewModelScope.launch {
            _state.update { it.copy(fileTreeLoading = true) }
            val tree = withContext(Dispatchers.IO) {
                fileManager.buildFileTree(rootPath, depth = 0)
            }
            _state.update { it.copy(fileTree = tree, fileTreeLoading = false) }
            val shouldAutoOpen = _state.value.tabs.isEmpty() && _state.value.activeTabId == null
            if (shouldAutoOpen) {
                findFirstOpenableFile(tree)?.let { firstFile ->
                    openFile(firstFile.path)
                }
            }
        }
    }

    private fun findFirstOpenableFile(nodes: List<FileNode>): FileNode? {
        nodes.forEach { node ->
            if (node.isDirectory) {
                findFirstOpenableFile(node.children)?.let { return it }
            } else {
                return node
            }
        }
        return null
    }

    fun toggleFileNode(node: FileNode) {
        if (!node.isDirectory) return
        viewModelScope.launch {
            val children = if (!node.isExpanded && node.children.isEmpty()) {
                withContext(Dispatchers.IO) {
                    fileManager.buildFileTree(node.path, depth = node.depth + 1)
                }
            } else {
                node.children
            }
            _state.update { state ->
                state.copy(fileTree = updateTree(state.fileTree, node.path, children))
            }
        }
    }

    private fun updateTree(
        nodes: List<FileNode>,
        targetPath: String,
        children: List<FileNode>,
    ): List<FileNode> {
        return nodes.map { node ->
            if (node.path == targetPath) {
                node.copy(isExpanded = !node.isExpanded, children = children)
            } else if (node.isDirectory && node.isExpanded) {
                node.copy(children = updateTree(node.children, targetPath, children))
            } else {
                node
            }
        }
    }

    fun refreshFileTree() {
        val path = _state.value.workspacePath
        if (path.isNotEmpty()) loadFileTree(path)
    }

    private fun openFileFromHost(
        path: String,
        line: Int? = null,
        addedLines: List<Int> = emptyList(),
        deletedLines: List<Int> = emptyList(),
    ) {
        val sanitizedPath = sanitizeLocalPath(path)
        if (sanitizedPath.isNullOrBlank()) {
            return
        }

        val absolutePath = File(sanitizedPath).absolutePath
        val highlight = FileHighlight(
            filePath = absolutePath,
            addedLines = addedLines,
            deletedLines = deletedLines,
        )
        val existing = _state.value.tabs.firstOrNull { it.file.path == absolutePath }
        if (existing != null) {
            _state.update {
                it.copy(
                    activeTabId = existing.id,
                    highlightedFile = highlight,
                )
            }
            if (line != null) {
                viewModelScope.launch {
                    delay(120)
                    onGoToLineRequested?.invoke(line)
                }
            }
            return
        }

        viewModelScope.launch {
            val content = withContext(Dispatchers.IO) {
                fileManager.readFile(absolutePath)
            } ?: return@launch

            val tab = EditorTab(
                id = UUID.randomUUID().toString(),
                file = EditorFile(
                    path = absolutePath,
                    name = File(absolutePath).name,
                    content = content,
                ),
                isPreview = false,
            )

            _state.update { state ->
                state.copy(
                    tabs = state.tabs.filterNot { it.isPreview } + tab,
                    activeTabId = tab.id,
                    highlightedFile = highlight,
                )
            }

            if (line != null) {
                delay(120)
                onGoToLineRequested?.invoke(line)
            }
        }
    }

    private fun appendTerminalLines(lines: List<HostTerminalLine>, reveal: Boolean) {
        if (lines.isEmpty()) {
            return
        }
        _state.update { state ->
            state.copy(
                terminalLines = state.terminalLines + lines.map { line ->
                    TerminalLine(
                        text = line.text,
                        isCommand = line.isCommand,
                        isError = line.isError,
                    )
                },
                showBottomPanel = if (reveal) true else state.showBottomPanel,
                bottomPanelTab = if (reveal) BottomPanelTab.TERMINAL else state.bottomPanelTab,
            )
        }
    }

    private fun syncTerminalState(event: EditorHostEvent.SyncTerminalState) {
        _state.update { state ->
            state.copy(
                terminalTitle = event.title,
                terminalCwd = event.cwd,
                terminalInput = event.input,
                terminalRunning = event.running,
                terminalLines = event.lines.map { line ->
                    TerminalLine(
                        text = line.text,
                        isCommand = line.isCommand,
                        isError = line.isError,
                    )
                },
                showBottomPanel = if (event.reveal) true else state.showBottomPanel,
                bottomPanelTab = if (event.reveal) BottomPanelTab.TERMINAL else state.bottomPanelTab,
            )
        }
    }

    private fun appendOutputLines(lines: List<String>, reveal: Boolean) {
        if (lines.isEmpty()) {
            return
        }
        _state.update { state ->
            state.copy(
                outputLines = state.outputLines + lines,
                showBottomPanel = if (reveal) true else state.showBottomPanel,
                bottomPanelTab = if (reveal) BottomPanelTab.OUTPUT else state.bottomPanelTab,
            )
        }
    }

    private fun startWorkspaceWatcher(path: String) {
        workspaceWatchJob?.cancel()
        val root = File(path)
        if (!root.exists() || !root.isDirectory) {
            return
        }

        workspaceWatchJob = viewModelScope.launch(Dispatchers.IO) {
            var lastSnapshot = workspaceSnapshot(path)
            var lastActiveModified = activeFileModifiedAt()

            while (true) {
                delay(1500)

                val nextSnapshot = workspaceSnapshot(path)
                if (nextSnapshot != lastSnapshot) {
                    lastSnapshot = nextSnapshot
                    withContext(Dispatchers.Main) {
                        refreshFileTree()
                    }
                }

                val nextActiveModified = activeFileModifiedAt()
                if (nextActiveModified != lastActiveModified) {
                    lastActiveModified = nextActiveModified
                    withContext(Dispatchers.Main) {
                        syncActiveFileFromDisk()
                    }
                }
            }
        }
    }

    private fun workspaceSnapshot(path: String): String {
        val root = File(path)
        if (!root.exists() || !root.isDirectory) return ""
        return root.walkTopDown()
            .maxDepth(3)
            .filter { file ->
                if (file == root) {
                    true
                } else {
                    file.name !in setOf(".git", ".gradle", ".idea", "build", "node_modules", "__pycache__", ".svn", ".hg", ".DS_Store")
                }
            }
            .take(600)
            .joinToString("|") { file ->
                "${file.absolutePath}:${file.length()}:${file.lastModified()}"
            }
    }

    private fun activeFileModifiedAt(): Long {
        val path = _state.value.activeFile?.path ?: return -1L
        val file = File(path)
        return if (file.exists() && file.isFile) file.lastModified() else -1L
    }

    private fun syncActiveFileFromDisk() {
        val activeTab = _state.value.activeTab ?: return
        if (activeTab.file.isModified) {
            return
        }

        viewModelScope.launch {
            val content = withContext(Dispatchers.IO) {
                fileManager.readFile(activeTab.file.path)
            } ?: return@launch

            if (content == activeTab.file.content) {
                return@launch
            }

            _state.update { state ->
                state.copy(
                    tabs = state.tabs.map { tab ->
                        if (tab.id == activeTab.id) {
                            tab.copy(file = tab.file.copy(content = content))
                        } else {
                            tab
                        }
                    }
                )
            }
        }
    }

    // ─── 文件操作 ────────────────────────────────────────

    private fun openFile(path: String) {
        val sanitizedPath = sanitizeLocalPath(path) ?: return
        val existing = _state.value.tabs.firstOrNull { it.file.path == sanitizedPath }
        if (existing != null) {
            selectTab(existing.id)
            return
        }
        viewModelScope.launch {
            val content = withContext(Dispatchers.IO) {
                fileManager.readFile(sanitizedPath)
            } ?: return@launch
            val name = File(sanitizedPath).name
            val file = EditorFile(path = sanitizedPath, name = name, content = content)
            val tab = EditorTab(id = UUID.randomUUID().toString(), file = file)
            _state.update { state ->
                // 替换 preview 标签页
                val newTabs = if (state.tabs.any { it.isPreview }) {
                    state.tabs.map { if (it.isPreview) tab else it }
                } else {
                    state.tabs + tab
                }
                state.copy(tabs = newTabs, activeTabId = tab.id)
            }
            // 记录最近文件
            settingsStore.addRecentFile(sanitizedPath)
            // 触发代码分析
            triggerAnalysis()
        }
    }

    fun pinTab(tabId: String) {
        _state.update { state ->
            state.copy(tabs = state.tabs.map {
                if (it.id == tabId) it.copy(isPinned = true, isPreview = false) else it
            })
        }
    }

    private fun closeTab(tabId: String) {
        _state.update { state ->
            val idx = state.tabs.indexOfFirst { it.id == tabId }
            val newTabs = state.tabs.filter { it.id != tabId }
            val newActive = when {
                newTabs.isEmpty() -> null
                state.activeTabId == tabId -> newTabs[maxOf(0, idx - 1)].id
                else -> state.activeTabId
            }
            state.copy(tabs = newTabs, activeTabId = newActive)
        }
    }

    private fun selectTab(tabId: String) {
        _state.update { it.copy(activeTabId = tabId) }
    }

    private fun saveFile(tabId: String) {
        val tab = _state.value.tabs.firstOrNull { it.id == tabId } ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                fileManager.writeFile(tab.file.path, tab.file.content)
            }
            _state.update { state ->
                state.copy(tabs = state.tabs.map {
                    if (it.id == tabId) it.copy(file = it.file.copy(isModified = false)) else it
                })
            }
            appendOutput("文件已保存: ${tab.file.name}")
            // 保存后重新分析
            triggerAnalysis()
        }
    }

    private fun saveAll() {
        val modifiedTabs = _state.value.tabs.filter { it.file.isModified }
        modifiedTabs.forEach { saveFile(it.id) }
    }

    fun updateFileContent(tabId: String, content: String) {
        _state.update { state ->
            state.copy(tabs = state.tabs.map {
                if (it.id == tabId) it.copy(
                    file = it.file.copy(content = content, isModified = true),
                    isPreview = false,
                ) else it
            })
        }
        // 文件内容变更后触发代码分析
        triggerAnalysis()
    }

    fun updateCursorPosition(tabId: String, line: Int, column: Int) {
        _state.update { state ->
            state.copy(tabs = state.tabs.map {
                if (it.id == tabId) it.copy(
                    file = it.file.copy(cursorLine = line, cursorColumn = column)
                ) else it
            })
        }
    }

    // ─── 新建/删除/重命名 ───────────────────────────────

    private fun createNewFile(parentPath: String, name: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                fileManager.createFile(parentPath, name)
            }
            refreshFileTree()
            openFile("$parentPath/$name")
        }
    }

    private fun createNewFolder(parentPath: String, name: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                fileManager.createFolder(parentPath, name)
            }
            refreshFileTree()
        }
    }

    private fun deleteFile(path: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                fileManager.deleteFile(path)
            }
            // 关闭相关标签页
            val tabsToClose = _state.value.tabs.filter {
                it.file.path == path || it.file.path.startsWith("$path/")
            }
            tabsToClose.forEach { closeTab(it.id) }
            refreshFileTree()
        }
    }

    private fun renameFile(oldPath: String, newName: String) {
        viewModelScope.launch {
            val newPath = withContext(Dispatchers.IO) {
                fileManager.renameFile(oldPath, newName)
            }
            if (newPath != null) {
                _state.update { state ->
                    state.copy(tabs = state.tabs.map {
                        if (it.file.path == oldPath) it.copy(
                            file = it.file.copy(
                                path = newPath,
                                name = newName,
                                language = Language.fromFileName(newName)
                            )
                        ) else it
                    })
                }
                refreshFileTree()
            }
        }
    }

    // ─── 搜索 ───────────────────────────────────────────

    private fun startSearch(query: String, isRegex: Boolean, caseSensitive: Boolean) {
        _state.update { it.copy(
            searchQuery = query,
            searchRegex = isRegex,
            searchCaseSensitive = caseSensitive,
            isSearching = true,
        ) }
        viewModelScope.launch {
            val results = withContext(Dispatchers.IO) {
                fileManager.searchInFiles(_state.value.workspacePath, query, isRegex, caseSensitive)
            }
            _state.update { it.copy(searchResults = results, isSearching = false) }
        }
    }

    private fun replaceText(query: String, replacement: String) {
        // 当前文件内替换由 WebView 编辑器处理
    }

    fun updateSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    fun toggleSearchCaseSensitive() {
        _state.update { it.copy(searchCaseSensitive = !it.searchCaseSensitive) }
    }

    fun toggleSearchRegex() {
        _state.update { it.copy(searchRegex = !it.searchRegex) }
    }

    fun toggleSearchWholeWord() {
        _state.update { it.copy(searchWholeWord = !it.searchWholeWord) }
    }

    fun toggleShowReplace() {
        _state.update { it.copy(showReplace = !it.showReplace) }
    }

    fun updateReplaceQuery(query: String) {
        _state.update { it.copy(replaceQuery = query) }
    }

    // ─── 布局控制 ───────────────────────────────────────

    private fun toggleSidebar() {
        _state.update { it.copy(showSidebar = !it.showSidebar) }
    }

    private fun toggleBottomPanel() {
        _state.update { it.copy(showBottomPanel = !it.showBottomPanel) }
    }

    private fun switchSidebarView(view: SidebarView) {
        _state.update {
            if (it.sidebarView == view && it.showSidebar) {
                it.copy(showSidebar = false)
            } else {
                it.copy(sidebarView = view, showSidebar = true)
            }
        }
    }

    private fun switchBottomTab(tab: BottomPanelTab) {
        _state.update { it.copy(bottomPanelTab = tab, showBottomPanel = true) }
    }

    private fun toggleCommandPalette() {
        _state.update { it.copy(showCommandPalette = !it.showCommandPalette, commandFilter = "") }
    }

    fun updateCommandFilter(filter: String) {
        _state.update { it.copy(commandFilter = filter) }
    }

    fun executeCommand(command: CommandEntry) {
        command.action()
        _state.update { it.copy(showCommandPalette = false) }
    }

    // ─── 编辑器设置 ─────────────────────────────────────

    private fun changeLanguage(language: Language) {
        val tabId = _state.value.activeTabId ?: return
        _state.update { state ->
            state.copy(tabs = state.tabs.map {
                if (it.id == tabId) it.copy(file = it.file.copy(language = language)) else it
            })
        }
    }

    private fun changeEncoding(encoding: String) {
        val tabId = _state.value.activeTabId ?: return
        _state.update { state ->
            state.copy(tabs = state.tabs.map {
                if (it.id == tabId) it.copy(file = it.file.copy(encoding = encoding)) else it
            })
        }
    }

    private fun changeLineEnding(lineEnding: LineEnding) {
        val tabId = _state.value.activeTabId ?: return
        _state.update { state ->
            state.copy(tabs = state.tabs.map {
                if (it.id == tabId) it.copy(file = it.file.copy(lineEnding = lineEnding)) else it
            })
        }
    }

    private fun goToLine(line: Int) {
        onGoToLineRequested?.invoke(line)
    }

    private fun updateConfig(config: EditorConfig) {
        _state.update { it.copy(config = config) }
        viewModelScope.launch { settingsStore.saveConfig(config) }
    }

    fun toggleTheme() {
        _state.update {
            val dark = !it.isDarkTheme
            it.copy(
                isDarkTheme = dark,
                colors = if (dark) EditorColors.DarkModern else EditorColors.LightModern,
            )
        }
        viewModelScope.launch {
            val theme = if (_state.value.isDarkTheme) EditorThemeType.DARK_MODERN else EditorThemeType.LIGHT_MODERN
            settingsStore.setTheme(theme)
        }
    }

    // ─── 终端 ───────────────────────────────────────────

    private fun runTerminalCommand(command: String) {
        if (EditorClientBridge.tryEmit(EditorClientEvent.TerminalCommandSubmitted(command))) {
            _state.update { state ->
                state.copy(
                    terminalInput = "",
                    showBottomPanel = true,
                    bottomPanelTab = BottomPanelTab.TERMINAL,
                )
            }
            return
        }
        _state.update { state ->
            state.copy(
                terminalLines = state.terminalLines + TerminalLine(
                    text = "$ $command",
                    isCommand = true,
                ),
                terminalInput = "",
                showBottomPanel = true,
                bottomPanelTab = BottomPanelTab.TERMINAL,
            )
        }
        viewModelScope.launch {
            val output = withContext(Dispatchers.IO) {
                fileManager.executeCommand(command, _state.value.terminalCwd)
            }
            _state.update { state ->
                state.copy(
                    terminalLines = state.terminalLines + output.lines().map {
                        TerminalLine(text = it)
                    }
                )
            }
        }
    }

    fun updateTerminalInput(input: String) {
        _state.update { it.copy(terminalInput = input) }
        EditorClientBridge.tryEmit(EditorClientEvent.TerminalInputChanged(input))
    }

    fun submitTerminalInput() {
        val cmd = _state.value.terminalInput.trim()
        if (cmd.isNotEmpty()) {
            dispatch(EditorAction.RunTerminalCommand(cmd))
        }
    }

    fun clearTerminal() {
        if (EditorClientBridge.tryEmit(EditorClientEvent.TerminalCleared)) {
            return
        }
        _state.update { it.copy(terminalLines = emptyList()) }
    }

    fun newTerminalSession() {
        if (EditorClientBridge.tryEmit(EditorClientEvent.TerminalNewSessionRequested)) {
            return
        }
        _state.update {
            it.copy(
                terminalLines = emptyList(),
                terminalInput = "",
                terminalRunning = false,
            )
        }
    }

    // ─── 输出面板 ───────────────────────────────────────

    fun appendOutput(line: String) {
        _state.update { it.copy(outputLines = it.outputLines + line) }
    }

    fun clearOutput() {
        _state.update { it.copy(outputLines = emptyList()) }
    }

    // ─── 命令面板初始化 ─────────────────────────────────

    private fun initCommands() {
        val commands = listOf(
            CommandEntry("save", "File: Save", "File", "Ctrl+S") { dispatch(EditorAction.SaveFile(_state.value.activeTabId ?: "")) },
            CommandEntry("saveAll", "File: Save All", "File", "Ctrl+Shift+S") { dispatch(EditorAction.SaveAll) },
            CommandEntry("toggleSidebar", "View: Toggle Sidebar", "View", "Ctrl+B") { dispatch(EditorAction.ToggleSidebar) },
            CommandEntry("togglePanel", "View: Toggle Panel", "View", "Ctrl+J") { dispatch(EditorAction.ToggleBottomPanel) },
            CommandEntry("explorer", "View: Show Explorer", "View") { dispatch(EditorAction.SwitchSidebarView(SidebarView.EXPLORER)) },
            CommandEntry("search", "View: Show Search", "View", "Ctrl+Shift+F") { dispatch(EditorAction.SwitchSidebarView(SidebarView.SEARCH)) },
            CommandEntry("terminal", "View: Toggle Terminal", "View", "Ctrl+`") { switchBottomTab(BottomPanelTab.TERMINAL) },
            CommandEntry("problems", "View: Show Problems", "View") { switchBottomTab(BottomPanelTab.PROBLEMS) },
            CommandEntry("output", "View: Show Output", "View") { switchBottomTab(BottomPanelTab.OUTPUT) },
            CommandEntry("toggleWordWrap", "View: Toggle Word Wrap", "View", "Alt+Z") {
                updateConfig(_state.value.config.copy(wordWrap = !_state.value.config.wordWrap))
            },
            CommandEntry("toggleMinimap", "View: Toggle Minimap", "View") {
                updateConfig(_state.value.config.copy(minimap = !_state.value.config.minimap))
            },
            CommandEntry("toggleTheme", "Preferences: Color Theme", "Preferences") { toggleTheme() },
            CommandEntry("increaseFontSize", "Editor: Increase Font Size", "Editor") {
                updateConfig(_state.value.config.copy(fontSize = _state.value.config.fontSize + 1))
            },
            CommandEntry("decreaseFontSize", "Editor: Decrease Font Size", "Editor") {
                updateConfig(_state.value.config.copy(fontSize = maxOf(8, _state.value.config.fontSize - 1)))
            },
            CommandEntry("refreshExplorer", "File: Refresh Explorer", "File") { refreshFileTree() },
            CommandEntry("closeTab", "View: Close Editor", "View", "Ctrl+W") {
                _state.value.activeTabId?.let { dispatch(EditorAction.CloseTab(it)) }
            },
            CommandEntry("closeAllTabs", "View: Close All Editors", "View") {
                _state.value.tabs.forEach { dispatch(EditorAction.CloseTab(it.id)) }
            },
            CommandEntry("newFile", "File: New File", "File") {
                val path = _state.value.workspacePath
                if (path.isNotEmpty()) dispatch(EditorAction.CreateFile(path, "untitled"))
            },
            CommandEntry("clearTerminal", "Terminal: Clear", "Terminal") { clearTerminal() },
            CommandEntry("undo", "Edit: Undo", "Edit", "Ctrl+Z") { dispatch(EditorAction.Undo) },
            CommandEntry("redo", "Edit: Redo", "Edit", "Ctrl+Shift+Z") { dispatch(EditorAction.Redo) },
            CommandEntry("find", "Edit: Find", "Edit", "Ctrl+F") { onFindRequested?.invoke("") },
            CommandEntry("replace", "Edit: Replace", "Edit", "Ctrl+H") { onReplaceRequested?.invoke("", "") },
            CommandEntry("goToLine", "Go to Line...", "Go") { _state.update { it.copy(showCommandPalette = true) } },
        )
        _state.update { it.copy(commands = commands) }
    }

    private fun sanitizeLocalPath(path: String?): String? {
        val trimmed = path?.trim().orEmpty()
        if (trimmed.isBlank()) {
            return null
        }
        if (trimmed.startsWith("content://", ignoreCase = true)) {
            return null
        }
        return runCatching {
            File(trimmed).absolutePath
        }.getOrNull()
    }
}
