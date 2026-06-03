package com.linbo.editor.files

import com.linbo.editor.model.FileNode
import com.linbo.editor.model.SearchResult
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

/**
 * 文件管理器 — 处理所有文件系统操作
 * 与 VS Code 的文件操作能力对标
 */
class FileManager {

    companion object {
        private val BINARY_EXTENSIONS = setOf(
            "png", "jpg", "jpeg", "gif", "bmp", "webp", "ico",
            "mp3", "mp4", "avi", "mkv", "flac", "wav", "ogg",
            "zip", "tar", "gz", "7z", "rar", "jar", "apk", "aab",
            "class", "dex", "so", "o", "exe", "dll",
            "pdf", "doc", "docx", "xls", "xlsx",
            "ttf", "otf", "woff", "woff2",
            "sqlite", "db",
        )

        private val IGNORED_DIRS = setOf(
            ".git", ".gradle", ".idea", "build", "node_modules",
            "__pycache__", ".svn", ".hg", ".DS_Store",
        )

        private const val MAX_FILE_SIZE = 5 * 1024 * 1024L // 5MB
        private const val MAX_SEARCH_RESULTS = 500
    }

    /**
     * 构建文件树 — 递归扫描文件目录
     */
    fun buildFileTree(rootPath: String, depth: Int = 0, maxDepth: Int = 1): List<FileNode> {
        val dir = File(rootPath)
        if (!dir.exists() || !dir.isDirectory) return emptyList()

        val files = dir.listFiles() ?: return emptyList()
        return files
            .filter { it.name !in IGNORED_DIRS && !it.name.startsWith(".") || it.name == ".gitignore" }
            .sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
            .map { file ->
                val children = if (file.isDirectory && depth < maxDepth) {
                    buildFileTree(file.absolutePath, depth + 1, maxDepth)
                } else {
                    emptyList()
                }
                FileNode(
                    name = file.name,
                    path = file.absolutePath,
                    isDirectory = file.isDirectory,
                    children = children,
                    depth = depth,
                )
            }
    }

    /**
     * 读取文件内容
     */
    fun readFile(path: String): String? {
        val file = File(path)
        if (!file.exists() || !file.isFile) return null
        if (file.length() > MAX_FILE_SIZE) return "// File too large to display (${file.length()} bytes)"
        val ext = file.extension.lowercase()
        if (ext in BINARY_EXTENSIONS) return "// Binary file: ${file.name}"
        return try {
            file.readText(Charsets.UTF_8)
        } catch (e: Exception) {
            "// Error reading file: ${e.message}"
        }
    }

    /**
     * 写入文件内容
     */
    fun writeFile(path: String, content: String): Boolean {
        return try {
            File(path).writeText(content, Charsets.UTF_8)
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 创建新文件
     */
    fun createFile(parentPath: String, name: String): Boolean {
        return try {
            val file = File(parentPath, name)
            file.parentFile?.mkdirs()
            file.createNewFile()
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 创建文件夹
     */
    fun createFolder(parentPath: String, name: String): Boolean {
        return try {
            File(parentPath, name).mkdirs()
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 删除文件或文件夹
     */
    fun deleteFile(path: String): Boolean {
        return try {
            val file = File(path)
            if (file.isDirectory) file.deleteRecursively() else file.delete()
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 重命名文件
     */
    fun renameFile(oldPath: String, newName: String): String? {
        return try {
            val oldFile = File(oldPath)
            val newFile = File(oldFile.parentFile, newName)
            if (oldFile.renameTo(newFile)) newFile.absolutePath else null
        } catch (e: Exception) {
            null
        }
    }

    /**
     * 在文件中搜索文本 — 类似 VS Code 的全局搜索
     */
    fun searchInFiles(
        rootPath: String,
        query: String,
        isRegex: Boolean = false,
        caseSensitive: Boolean = false,
    ): List<SearchResult> {
        if (query.isEmpty()) return emptyList()
        val results = mutableListOf<SearchResult>()
        val regex = try {
            if (isRegex) {
                val options = if (!caseSensitive) setOf(RegexOption.IGNORE_CASE) else emptySet()
                Regex(query, options)
            } else {
                val escaped = Regex.escape(query)
                val options = if (!caseSensitive) setOf(RegexOption.IGNORE_CASE) else emptySet()
                Regex(escaped, options)
            }
        } catch (e: Exception) {
            return emptyList()
        }

        searchRecursive(File(rootPath), regex, results)
        return results.take(MAX_SEARCH_RESULTS)
    }

    private fun searchRecursive(dir: File, regex: Regex, results: MutableList<SearchResult>) {
        val files = dir.listFiles() ?: return
        for (file in files) {
            if (results.size >= MAX_SEARCH_RESULTS) return
            if (file.isDirectory) {
                if (file.name !in IGNORED_DIRS) {
                    searchRecursive(file, regex, results)
                }
            } else {
                if (file.extension.lowercase() !in BINARY_EXTENSIONS && file.length() <= MAX_FILE_SIZE) {
                    searchInFile(file, regex, results)
                }
            }
        }
    }

    private fun searchInFile(file: File, regex: Regex, results: MutableList<SearchResult>) {
        try {
            file.bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEachIndexed { index, line ->
                    if (results.size >= MAX_SEARCH_RESULTS) return
                    val matches = regex.findAll(line)
                    for (match in matches) {
                        if (results.size >= MAX_SEARCH_RESULTS) return
                        results.add(
                            SearchResult(
                                filePath = file.absolutePath,
                                fileName = file.name,
                                lineNumber = index + 1,
                                lineContent = line,
                                matchStart = match.range.first,
                                matchEnd = match.range.last + 1,
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            // 跳过无法读取的文件
        }
    }

    /**
     * 执行 Shell 命令
     */
    fun executeCommand(command: String, workingDir: String): String {
        return try {
            val shell = when {
                File("/system/bin/sh").exists() -> "/system/bin/sh"
                File("/bin/sh").exists() -> "/bin/sh"
                else -> "sh"
            }
            val escapedDir = workingDir.replace("'", "'\\''")
            val process = ProcessBuilder(shell, "-c", "cd '$escapedDir' 2>/dev/null && $command")
                .redirectErrorStream(true)
                .start()
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val output = StringBuilder()
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                output.appendLine(line)
            }
            process.waitFor()
            output.toString().trimEnd()
        } catch (e: Exception) {
            "Error: ${e.message}"
        }
    }

    /**
     * 获取文件信息
     */
    fun getFileInfo(path: String): Map<String, String> {
        val file = File(path)
        return mapOf(
            "name" to file.name,
            "path" to file.absolutePath,
            "size" to formatFileSize(file.length()),
            "lastModified" to java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date(file.lastModified())),
            "isDirectory" to file.isDirectory.toString(),
            "canRead" to file.canRead().toString(),
            "canWrite" to file.canWrite().toString(),
        )
    }

    private fun formatFileSize(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
            bytes < 1024 * 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
            else -> "%.1f GB".format(bytes / (1024.0 * 1024 * 1024))
        }
    }
}
