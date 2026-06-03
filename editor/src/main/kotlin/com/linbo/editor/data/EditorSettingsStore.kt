package com.linbo.editor.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.linbo.editor.model.CursorStyle
import com.linbo.editor.model.EditorConfig
import com.linbo.editor.model.EditorThemeType
import com.linbo.editor.model.RenderWhitespace
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.editorDataStore: DataStore<Preferences> by preferencesDataStore(name = "editor_settings")

/**
 * 编辑器设置持久化 — 使用 DataStore
 * 对标 VS Code 的 settings.json
 */
class EditorSettingsStore(private val context: Context) {

    // ─── 编辑器设置键 ─────────────────────────────────────
    private object Keys {
        val FONT_SIZE = intPreferencesKey("editor.fontSize")
        val TAB_SIZE = intPreferencesKey("editor.tabSize")
        val INSERT_SPACES = booleanPreferencesKey("editor.insertSpaces")
        val WORD_WRAP = booleanPreferencesKey("editor.wordWrap")
        val LINE_NUMBERS = booleanPreferencesKey("editor.lineNumbers")
        val MINIMAP = booleanPreferencesKey("editor.minimap.enabled")
        val BRACKET_PAIR_COLORIZATION = booleanPreferencesKey("editor.bracketPairColorization.enabled")
        val AUTO_CLOSING_BRACKETS = booleanPreferencesKey("editor.autoClosingBrackets")
        val AUTO_CLOSING_QUOTES = booleanPreferencesKey("editor.autoClosingQuotes")
        val FORMAT_ON_SAVE = booleanPreferencesKey("editor.formatOnSave")
        val RENDER_WHITESPACE = stringPreferencesKey("editor.renderWhitespace")
        val CURSOR_STYLE = stringPreferencesKey("editor.cursorStyle")
        val SMOOTH_SCROLLING = booleanPreferencesKey("editor.smoothScrolling")
        val FONT_FAMILY = stringPreferencesKey("editor.fontFamily")
        val THEME = stringPreferencesKey("workbench.colorTheme")
        val AUTO_SAVE = stringPreferencesKey("files.autoSave")
        val AUTO_SAVE_DELAY = intPreferencesKey("files.autoSaveDelay")
        val ENCODING = stringPreferencesKey("files.encoding")
        val TRIM_TRAILING_WHITESPACE = booleanPreferencesKey("files.trimTrailingWhitespace")
        val INSERT_FINAL_NEWLINE = booleanPreferencesKey("files.insertFinalNewline")
        val STICKY_SCROLL = booleanPreferencesKey("editor.stickyScroll.enabled")
        val LINE_HEIGHT = intPreferencesKey("editor.lineHeight")
        val GUIDES_INDENTATION = booleanPreferencesKey("editor.guides.indentation")
        val GUIDES_BRACKET_PAIRS = booleanPreferencesKey("editor.guides.bracketPairs")
    }

    // ─── 工作区/项目设置键 ────────────────────────────────
    private object WorkspaceKeys {
        val LAST_WORKSPACE = stringPreferencesKey("workspace.lastPath")
        val LAST_WORKSPACE_NAME = stringPreferencesKey("workspace.lastName")
        val SIDEBAR_VISIBLE = booleanPreferencesKey("workspace.sidebarVisible")
        val SIDEBAR_WIDTH = floatPreferencesKey("workspace.sidebarWidth")
        val BOTTOM_PANEL_VISIBLE = booleanPreferencesKey("workspace.bottomPanelVisible")
        val BOTTOM_PANEL_HEIGHT = floatPreferencesKey("workspace.bottomPanelHeight")
    }

    // ─── 最近项目键 ──────────────────────────────────────
    private object RecentKeys {
        val RECENT_FILES = stringPreferencesKey("recent.files")      // JSON array
        val RECENT_PROJECTS = stringPreferencesKey("recent.projects") // JSON array
    }

    // ─── 读取编辑器配置 ──────────────────────────────────
    val editorConfig: Flow<EditorConfig> = context.editorDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
            EditorConfig(
                fontSize = prefs[Keys.FONT_SIZE] ?: 14,
                tabSize = prefs[Keys.TAB_SIZE] ?: 4,
                insertSpaces = prefs[Keys.INSERT_SPACES] ?: true,
                wordWrap = prefs[Keys.WORD_WRAP] ?: false,
                lineNumbers = prefs[Keys.LINE_NUMBERS] ?: true,
                minimap = prefs[Keys.MINIMAP] ?: false,
                bracketPairColorization = prefs[Keys.BRACKET_PAIR_COLORIZATION] ?: true,
                autoClosingBrackets = prefs[Keys.AUTO_CLOSING_BRACKETS] ?: true,
                autoClosingQuotes = prefs[Keys.AUTO_CLOSING_QUOTES] ?: true,
                formatOnSave = prefs[Keys.FORMAT_ON_SAVE] ?: false,
                renderWhitespace = prefs[Keys.RENDER_WHITESPACE]?.let {
                    RenderWhitespace.entries.firstOrNull { e -> e.name == it }
                } ?: RenderWhitespace.SELECTION,
                cursorStyle = prefs[Keys.CURSOR_STYLE]?.let {
                    CursorStyle.entries.firstOrNull { e -> e.name == it }
                } ?: CursorStyle.LINE,
                smoothScrolling = prefs[Keys.SMOOTH_SCROLLING] ?: true,
                fontFamily = prefs[Keys.FONT_FAMILY] ?: "monospace",
                theme = prefs[Keys.THEME]?.let {
                    EditorThemeType.entries.firstOrNull { e -> e.name == it }
                } ?: EditorThemeType.DARK_MODERN,
            )
        }

    // ─── 保存编辑器配置 ──────────────────────────────────
    suspend fun saveConfig(config: EditorConfig) {
        context.editorDataStore.edit { prefs ->
            prefs[Keys.FONT_SIZE] = config.fontSize
            prefs[Keys.TAB_SIZE] = config.tabSize
            prefs[Keys.INSERT_SPACES] = config.insertSpaces
            prefs[Keys.WORD_WRAP] = config.wordWrap
            prefs[Keys.LINE_NUMBERS] = config.lineNumbers
            prefs[Keys.MINIMAP] = config.minimap
            prefs[Keys.BRACKET_PAIR_COLORIZATION] = config.bracketPairColorization
            prefs[Keys.AUTO_CLOSING_BRACKETS] = config.autoClosingBrackets
            prefs[Keys.AUTO_CLOSING_QUOTES] = config.autoClosingQuotes
            prefs[Keys.FORMAT_ON_SAVE] = config.formatOnSave
            prefs[Keys.RENDER_WHITESPACE] = config.renderWhitespace.name
            prefs[Keys.CURSOR_STYLE] = config.cursorStyle.name
            prefs[Keys.SMOOTH_SCROLLING] = config.smoothScrolling
            prefs[Keys.FONT_FAMILY] = config.fontFamily
            prefs[Keys.THEME] = config.theme.name
        }
    }

    // ─── 单项设置更新 ────────────────────────────────────
    suspend fun setFontSize(size: Int) { context.editorDataStore.edit { it[Keys.FONT_SIZE] = size.coerceIn(8, 32) } }
    suspend fun setTabSize(size: Int) { context.editorDataStore.edit { it[Keys.TAB_SIZE] = size.coerceIn(1, 8) } }
    suspend fun setTheme(theme: EditorThemeType) { context.editorDataStore.edit { it[Keys.THEME] = theme.name } }
    suspend fun setWordWrap(enabled: Boolean) { context.editorDataStore.edit { it[Keys.WORD_WRAP] = enabled } }
    suspend fun setAutoSave(mode: String) { context.editorDataStore.edit { it[Keys.AUTO_SAVE] = mode } }
    suspend fun setEncoding(encoding: String) { context.editorDataStore.edit { it[Keys.ENCODING] = encoding } }

    // ─── 工作区状态保存/恢复 ──────────────────────────────
    val lastWorkspace: Flow<Pair<String, String>> = context.editorDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
            Pair(
                prefs[WorkspaceKeys.LAST_WORKSPACE] ?: "",
                prefs[WorkspaceKeys.LAST_WORKSPACE_NAME] ?: "",
            )
        }

    suspend fun saveWorkspaceState(path: String, name: String) {
        context.editorDataStore.edit { prefs ->
            prefs[WorkspaceKeys.LAST_WORKSPACE] = path
            prefs[WorkspaceKeys.LAST_WORKSPACE_NAME] = name
        }
    }

    val layoutState: Flow<LayoutState> = context.editorDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
            LayoutState(
                sidebarVisible = prefs[WorkspaceKeys.SIDEBAR_VISIBLE] ?: false,
                sidebarWidth = prefs[WorkspaceKeys.SIDEBAR_WIDTH] ?: 260f,
                bottomPanelVisible = prefs[WorkspaceKeys.BOTTOM_PANEL_VISIBLE] ?: false,
                bottomPanelHeight = prefs[WorkspaceKeys.BOTTOM_PANEL_HEIGHT] ?: 220f,
            )
        }

    suspend fun saveLayoutState(state: LayoutState) {
        context.editorDataStore.edit { prefs ->
            prefs[WorkspaceKeys.SIDEBAR_VISIBLE] = state.sidebarVisible
            prefs[WorkspaceKeys.SIDEBAR_WIDTH] = state.sidebarWidth
            prefs[WorkspaceKeys.BOTTOM_PANEL_VISIBLE] = state.bottomPanelVisible
            prefs[WorkspaceKeys.BOTTOM_PANEL_HEIGHT] = state.bottomPanelHeight
        }
    }

    // ─── 最近文件/项目 ───────────────────────────────────
    val recentFiles: Flow<List<String>> = context.editorDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
            prefs[RecentKeys.RECENT_FILES]?.split("\n")?.filter { it.isNotBlank() } ?: emptyList()
        }

    val recentProjects: Flow<List<String>> = context.editorDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
            prefs[RecentKeys.RECENT_PROJECTS]?.split("\n")?.filter { it.isNotBlank() } ?: emptyList()
        }

    suspend fun addRecentFile(path: String) {
        context.editorDataStore.edit { prefs ->
            val existing = prefs[RecentKeys.RECENT_FILES]?.split("\n")?.filter { it.isNotBlank() }?.toMutableList() ?: mutableListOf()
            existing.remove(path)
            existing.add(0, path)
            prefs[RecentKeys.RECENT_FILES] = existing.take(50).joinToString("\n")
        }
    }

    suspend fun addRecentProject(path: String) {
        context.editorDataStore.edit { prefs ->
            val existing = prefs[RecentKeys.RECENT_PROJECTS]?.split("\n")?.filter { it.isNotBlank() }?.toMutableList() ?: mutableListOf()
            existing.remove(path)
            existing.add(0, path)
            prefs[RecentKeys.RECENT_PROJECTS] = existing.take(20).joinToString("\n")
        }
    }

    suspend fun clearRecentFiles() {
        context.editorDataStore.edit { it.remove(RecentKeys.RECENT_FILES) }
    }

    suspend fun clearRecentProjects() {
        context.editorDataStore.edit { it.remove(RecentKeys.RECENT_PROJECTS) }
    }
}

data class LayoutState(
    val sidebarVisible: Boolean = false,
    val sidebarWidth: Float = 260f,
    val bottomPanelVisible: Boolean = false,
    val bottomPanelHeight: Float = 220f,
)
