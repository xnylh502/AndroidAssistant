package com.linbo.editor.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 会话状态持久化 — 保存/恢复打开的文件、光标位置等
 * 对标 VS Code 的 window state restoration
 */
class SessionStateManager(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val sessionFile get() = File(context.filesDir, "editor_session.json")

    @Serializable
    data class SessionState(
        val workspacePath: String = "",
        val openFiles: List<OpenFileState> = emptyList(),
        val activeFilePath: String? = null,
        val terminalHistory: List<String> = emptyList(),
    )

    @Serializable
    data class OpenFileState(
        val path: String,
        val name: String,
        val cursorLine: Int = 1,
        val cursorColumn: Int = 1,
        val scrollPosition: Int = 0,
        val isPinned: Boolean = false,
        val isModified: Boolean = false,
        val unsavedContent: String? = null,  // 保存未保存的修改内容
    )

    suspend fun saveSession(state: SessionState) {
        withContext(Dispatchers.IO) {
            try {
                sessionFile.writeText(json.encodeToString(state))
            } catch (_: Exception) { }
        }
    }

    suspend fun loadSession(): SessionState? {
        return withContext(Dispatchers.IO) {
            try {
                if (sessionFile.exists()) {
                    json.decodeFromString<SessionState>(sessionFile.readText())
                } else null
            } catch (_: Exception) { null }
        }
    }

    suspend fun clearSession() {
        withContext(Dispatchers.IO) {
            try { sessionFile.delete() } catch (_: Exception) { }
        }
    }
}
