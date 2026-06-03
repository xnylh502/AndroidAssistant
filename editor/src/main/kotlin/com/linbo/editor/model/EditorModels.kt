package com.linbo.editor.model

import java.io.File

// ─── 编辑器文件模型 ─────────────────────────────────────────

data class EditorFile(
    val path: String,
    val name: String,
    val content: String = "",
    val language: Language = Language.fromFileName(name),
    val isModified: Boolean = false,
    val cursorLine: Int = 1,
    val cursorColumn: Int = 1,
    val scrollPosition: Int = 0,
    val encoding: String = "UTF-8",
    val lineEnding: LineEnding = LineEnding.LF,
)

enum class LineEnding(val display: String, val value: String) {
    LF("LF", "\n"),
    CRLF("CRLF", "\r\n"),
    CR("CR", "\r");
}

// ─── 编辑器标签页模型 ───────────────────────────────────────

data class EditorTab(
    val id: String,
    val file: EditorFile,
    val isPinned: Boolean = false,
    val isPreview: Boolean = true,
)

data class FileHighlight(
    val filePath: String,
    val addedLines: List<Int> = emptyList(),
    val deletedLines: List<Int> = emptyList(),
)

// ─── 文件树节点 ────────────────────────────────────────────

data class FileNode(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val children: List<FileNode> = emptyList(),
    val isExpanded: Boolean = false,
    val depth: Int = 0,
) {
    val extension: String get() = if (isDirectory) "" else name.substringAfterLast('.', "")
    val icon: FileIcon get() = FileIcon.fromNode(this)
}

enum class FileIcon(val emoji: String) {
    FOLDER("📁"), FOLDER_OPEN("📂"),
    KOTLIN("🟣"), JAVA("☕"), PYTHON("🐍"),
    JAVASCRIPT("🟨"), TYPESCRIPT("🔷"), HTML("🌐"),
    CSS("🎨"), JSON("📋"), XML("📄"), MARKDOWN("📝"),
    GRADLE("🐘"), YAML("⚙️"), SHELL("🖥️"),
    IMAGE("🖼️"), GIT("🔀"), TEXT("📄"), UNKNOWN("📄");

    companion object {
        fun fromNode(node: FileNode): FileIcon {
            if (node.isDirectory) return if (node.isExpanded) FOLDER_OPEN else FOLDER
            return when (node.extension.lowercase()) {
                "kt", "kts" -> KOTLIN
                "java" -> JAVA
                "py" -> PYTHON
                "js", "jsx", "mjs" -> JAVASCRIPT
                "ts", "tsx" -> TYPESCRIPT
                "html", "htm" -> HTML
                "css", "scss", "less" -> CSS
                "json" -> JSON
                "xml" -> XML
                "md", "markdown" -> MARKDOWN
                "gradle" -> GRADLE
                "yml", "yaml" -> YAML
                "sh", "bash", "zsh" -> SHELL
                "png", "jpg", "jpeg", "gif", "svg", "webp" -> IMAGE
                "gitignore", "gitattributes" -> GIT
                "txt", "log" -> TEXT
                else -> UNKNOWN
            }
        }
    }
}

// ─── 语言定义 ──────────────────────────────────────────────

enum class Language(
    val displayName: String,
    val modeId: String,
    val extensions: List<String>,
    val mimeType: String = "text/plain",
) {
    KOTLIN("Kotlin", "kotlin", listOf("kt", "kts"), "text/x-kotlin"),
    JAVA("Java", "java", listOf("java"), "text/x-java"),
    PYTHON("Python", "python", listOf("py", "pyw"), "text/x-python"),
    JAVASCRIPT("JavaScript", "javascript", listOf("js", "jsx", "mjs"), "text/javascript"),
    TYPESCRIPT("TypeScript", "typescript", listOf("ts", "tsx"), "text/typescript"),
    HTML("HTML", "html", listOf("html", "htm"), "text/html"),
    CSS("CSS", "css", listOf("css"), "text/css"),
    SCSS("SCSS", "scss", listOf("scss"), "text/x-scss"),
    LESS("LESS", "less", listOf("less"), "text/x-less"),
    JSON("JSON", "json", listOf("json"), "application/json"),
    XML("XML", "xml", listOf("xml"), "text/xml"),
    MARKDOWN("Markdown", "markdown", listOf("md", "markdown"), "text/markdown"),
    YAML("YAML", "yaml", listOf("yml", "yaml"), "text/x-yaml"),
    SHELL("Shell", "shell", listOf("sh", "bash", "zsh"), "text/x-sh"),
    SQL("SQL", "sql", listOf("sql"), "text/x-sql"),
    C("C", "c", listOf("c", "h"), "text/x-csrc"),
    CPP("C++", "cpp", listOf("cpp", "cc", "cxx", "hpp"), "text/x-c++src"),
    CSHARP("C#", "csharp", listOf("cs"), "text/x-csharp"),
    GO("Go", "go", listOf("go"), "text/x-go"),
    RUST("Rust", "rust", listOf("rs"), "text/x-rustsrc"),
    PHP("PHP", "php", listOf("php"), "text/x-php"),
    RUBY("Ruby", "ruby", listOf("rb"), "text/x-ruby"),
    SWIFT("Swift", "swift", listOf("swift"), "text/x-swift"),
    DART("Dart", "dart", listOf("dart"), "text/x-dart"),
    LUA("Lua", "lua", listOf("lua"), "text/x-lua"),
    GROOVY("Groovy", "groovy", listOf("groovy", "gradle"), "text/x-groovy"),
    TOML("TOML", "toml", listOf("toml"), "text/x-toml"),
    INI("INI", "ini", listOf("ini", "cfg", "conf"), "text/x-ini"),
    DOCKERFILE("Dockerfile", "dockerfile", listOf("dockerfile"), "text/x-dockerfile"),
    PROPERTIES("Properties", "properties", listOf("properties"), "text/x-properties"),
    PLAIN_TEXT("Plain Text", "plaintext", listOf("txt", "text", "log"), "text/plain");

    companion object {
        fun fromFileName(name: String): Language {
            val ext = name.substringAfterLast('.', "").lowercase()
            if (name.lowercase() == "dockerfile") return DOCKERFILE
            return entries.firstOrNull { ext in it.extensions } ?: PLAIN_TEXT
        }

        fun fromModeId(id: String): Language {
            return entries.firstOrNull { it.modeId == id } ?: PLAIN_TEXT
        }
    }
}

// ─── 编辑器配置 ────────────────────────────────────────────

data class EditorConfig(
    val fontSize: Int = 14,
    val tabSize: Int = 4,
    val insertSpaces: Boolean = true,
    val wordWrap: Boolean = false,
    val lineNumbers: Boolean = true,
    val minimap: Boolean = false,
    val bracketPairColorization: Boolean = true,
    val autoClosingBrackets: Boolean = true,
    val autoClosingQuotes: Boolean = true,
    val formatOnSave: Boolean = false,
    val renderWhitespace: RenderWhitespace = RenderWhitespace.SELECTION,
    val cursorStyle: CursorStyle = CursorStyle.LINE,
    val smoothScrolling: Boolean = true,
    val fontFamily: String = "monospace",
    val theme: EditorThemeType = EditorThemeType.DARK_MODERN,
)

enum class RenderWhitespace { NONE, BOUNDARY, SELECTION, ALL }
enum class CursorStyle { LINE, BLOCK, UNDERLINE }
enum class EditorThemeType {
    DARK_MODERN, DARK_PLUS, LIGHT_MODERN, LIGHT_PLUS, HIGH_CONTRAST, HIGH_CONTRAST_LIGHT,
    MONOKAI, SOLARIZED_DARK, SOLARIZED_LIGHT, ONE_DARK_PRO
}

// ─── 侧边栏视图类型 ───────────────────────────────────────

enum class SidebarView {
    EXPLORER, SEARCH, SOURCE_CONTROL, DEBUG, EXTENSIONS
}

// ─── 底部面板类型 ──────────────────────────────────────────

enum class BottomPanelTab {
    TERMINAL, OUTPUT, PROBLEMS, DEBUG_CONSOLE
}

// ─── 编辑器操作事件 ────────────────────────────────────────

sealed class EditorAction {
    data class OpenFile(val path: String) : EditorAction()
    data class CloseTab(val tabId: String) : EditorAction()
    data class SelectTab(val tabId: String) : EditorAction()
    data class SaveFile(val tabId: String) : EditorAction()
    object SaveAll : EditorAction()
    object Undo : EditorAction()
    object Redo : EditorAction()
    data class Find(val query: String, val isRegex: Boolean = false, val caseSensitive: Boolean = false) : EditorAction()
    data class Replace(val query: String, val replacement: String) : EditorAction()
    object ToggleSidebar : EditorAction()
    object ToggleBottomPanel : EditorAction()
    data class SwitchSidebarView(val view: SidebarView) : EditorAction()
    data class SwitchBottomTab(val tab: BottomPanelTab) : EditorAction()
    object ToggleCommandPalette : EditorAction()
    data class GoToLine(val line: Int) : EditorAction()
    data class ChangeLanguage(val language: Language) : EditorAction()
    data class ChangeEncoding(val encoding: String) : EditorAction()
    data class ChangeLineEnding(val lineEnding: LineEnding) : EditorAction()
    data class RunTerminalCommand(val command: String) : EditorAction()
    data class UpdateConfig(val config: EditorConfig) : EditorAction()
    data class CreateFile(val parentPath: String, val name: String) : EditorAction()
    data class CreateFolder(val parentPath: String, val name: String) : EditorAction()
    data class DeleteFile(val path: String) : EditorAction()
    data class RenameFile(val oldPath: String, val newName: String) : EditorAction()
}

// ─── 命令面板条目 ──────────────────────────────────────────

data class CommandEntry(
    val id: String,
    val label: String,
    val category: String = "",
    val keybinding: String = "",
    val action: () -> Unit,
)

// ─── 搜索结果 ─────────────────────────────────────────────

data class SearchResult(
    val filePath: String,
    val fileName: String,
    val lineNumber: Int,
    val lineContent: String,
    val matchStart: Int,
    val matchEnd: Int,
)

// ─── 问题/诊断信息 ────────────────────────────────────────

data class DiagnosticItem(
    val filePath: String,
    val line: Int,
    val column: Int,
    val message: String,
    val severity: DiagnosticSeverity,
)

enum class DiagnosticSeverity { ERROR, WARNING, INFO, HINT }

// ─── 终端输出行 ───────────────────────────────────────────

data class TerminalLine(
    val text: String,
    val isCommand: Boolean = false,
    val isError: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(),
)

// ─── Git 状态 ─────────────────────────────────────────────

data class GitStatus(
    val branch: String = "",
    val isClean: Boolean = true,
    val modified: List<String> = emptyList(),
    val staged: List<String> = emptyList(),
    val untracked: List<String> = emptyList(),
)
