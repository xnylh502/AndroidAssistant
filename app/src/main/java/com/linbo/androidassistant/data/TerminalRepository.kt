package com.linbo.androidassistant.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.linbo.androidassistant.model.DEFAULT_TERMINAL_CWD
import com.linbo.androidassistant.model.TerminalBackend
import com.linbo.androidassistant.model.TerminalLineKind
import com.linbo.androidassistant.model.TerminalOutputLine
import com.linbo.androidassistant.model.TerminalSession
import com.linbo.androidassistant.model.TerminalSnapshot
import com.linbo.androidassistant.model.defaultTerminalCwdForBackend
import com.linbo.androidassistant.model.label
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.terminalDataStore by preferencesDataStore(name = "assistant_terminal")

class TerminalRepository(
    private val context: Context,
) {
    private object Keys {
        val snapshot = stringPreferencesKey("terminal_snapshot_json")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val snapshotFlow: Flow<TerminalSnapshot> = context.terminalDataStore.data.map { preferences ->
        decode(preferences[Keys.snapshot])
    }

    suspend fun currentSnapshot(): TerminalSnapshot =
        decode(context.terminalDataStore.data.first()[Keys.snapshot])

    suspend fun createSession(
        backend: TerminalBackend = TerminalBackend.LOCAL_PTY,
        cwd: String = defaultTerminalCwdForBackend(TerminalBackend.LOCAL_PTY),
        linkedWorkspacePath: String? = null,
    ): TerminalSession {
        var created: TerminalSession? = null
        update { snapshot ->
            val session = TerminalSession.fresh(
                index = snapshot.sessions.size + 1,
                backend = backend,
                cwd = cwd,
                linkedWorkspacePath = linkedWorkspacePath,
            )
            created = session
            snapshot.copy(
                sessions = listOf(session) + snapshot.sessions,
                currentSessionId = session.id,
            )
        }
        return checkNotNull(created)
    }

    suspend fun selectSession(sessionId: String) {
        update { snapshot ->
            if (snapshot.sessions.none { it.id == sessionId }) {
                snapshot
            } else {
                snapshot.copy(currentSessionId = sessionId)
            }
        }
    }

    suspend fun updateInput(sessionId: String, input: String) {
        mutateSession(sessionId) { session ->
            session.copy(
                input = input,
                updatedAt = System.currentTimeMillis(),
            )
        }
    }

    suspend fun bindWorkspace(sessionId: String, workspacePath: String?) {
        mutateSession(sessionId) { session ->
            session.copy(
                cwd = if (!session.running && !workspacePath.isNullOrBlank()) {
                    defaultTerminalCwdForBackend(session.backend, workspacePath)
                } else {
                    session.cwd
                },
                linkedWorkspacePath = workspacePath,
                updatedAt = System.currentTimeMillis(),
            )
        }
    }

    suspend fun setBackend(
        sessionId: String,
        backend: TerminalBackend,
        preferredCwd: String? = null,
        linkedWorkspacePath: String? = null,
    ) {
        mutateSession(sessionId) { session ->
            val resolvedCwd = defaultTerminalCwdForBackend(
                backend = backend,
                preferredPath = preferredCwd ?: linkedWorkspacePath ?: session.linkedWorkspacePath ?: session.cwd,
            )
            val note = TerminalOutputLine(
                text = "backend switched to ${backend.label}",
                kind = TerminalLineKind.SYSTEM,
            )
            session.copy(
                backend = backend,
                cwd = resolvedCwd,
                linkedWorkspacePath = linkedWorkspacePath ?: session.linkedWorkspacePath,
                running = false,
                activeRunId = null,
                input = "",
                lines = clampLines(session.lines + note),
                updatedAt = System.currentTimeMillis(),
            )
        }
    }

    suspend fun clearTranscript(sessionId: String) {
        mutateSession(sessionId) { session ->
            session.copy(
                lines = emptyList(),
                updatedAt = System.currentTimeMillis(),
            )
        }
    }

    suspend fun appendLines(sessionId: String, lines: List<TerminalOutputLine>) {
        if (lines.isEmpty()) return
        mutateSession(sessionId) { session ->
            session.copy(
                lines = clampLines(session.lines + lines),
                updatedAt = System.currentTimeMillis(),
            )
        }
    }

    suspend fun startRun(
        sessionId: String,
        command: String,
        cwd: String,
        runId: String,
    ) {
        mutateSession(sessionId) { session ->
            session.copy(
                cwd = cwd.ifBlank { session.cwd },
                input = "",
                lastCommand = command,
                running = true,
                activeRunId = runId,
                lines = clampLines(
                    session.lines + TerminalOutputLine(
                        text = "$ $command",
                        kind = TerminalLineKind.COMMAND,
                    ),
                ),
                updatedAt = System.currentTimeMillis(),
            )
        }
    }

    suspend fun finishRun(
        sessionId: String,
        exitCode: Int?,
        cwd: String?,
        trailingLines: List<TerminalOutputLine> = emptyList(),
    ) {
        mutateSession(sessionId) { session ->
            val lines = buildList {
                addAll(session.lines)
                addAll(trailingLines)
                if (exitCode != null) {
                    add(
                        TerminalOutputLine(
                            text = "exit code: $exitCode",
                            kind = if (exitCode == 0) TerminalLineKind.SYSTEM else TerminalLineKind.STDERR,
                        ),
                    )
                }
            }
            session.copy(
                cwd = cwd?.ifBlank { session.cwd } ?: session.cwd,
                running = false,
                activeRunId = null,
                lines = clampLines(lines),
                updatedAt = System.currentTimeMillis(),
            )
        }
    }

    suspend fun markRunFailure(
        sessionId: String,
        message: String,
        cwd: String? = null,
    ) {
        mutateSession(sessionId) { session ->
            session.copy(
                cwd = cwd?.ifBlank { session.cwd } ?: session.cwd,
                running = false,
                activeRunId = null,
                lines = clampLines(
                    session.lines + TerminalOutputLine(
                        text = message,
                        kind = TerminalLineKind.STDERR,
                    ),
                ),
                updatedAt = System.currentTimeMillis(),
            )
        }
    }

    suspend fun updateWorkingDirectory(
        sessionId: String,
        cwd: String,
    ) {
        mutateSession(sessionId) { session ->
            session.copy(
                cwd = cwd.ifBlank { session.cwd },
                updatedAt = System.currentTimeMillis(),
            )
        }
    }

    private suspend fun mutateSession(
        sessionId: String,
        transform: (TerminalSession) -> TerminalSession,
    ) {
        update { snapshot ->
            snapshot.copy(
                sessions = snapshot.sessions.map { session ->
                    if (session.id == sessionId) {
                        normalizeSession(transform(session))
                    } else {
                        normalizeSession(session)
                    }
                },
            )
        }
    }

    private suspend fun update(transform: (TerminalSnapshot) -> TerminalSnapshot): TerminalSnapshot {
        var updated = TerminalSnapshot.initial()
        context.terminalDataStore.edit { preferences ->
            updated = sanitize(transform(decode(preferences[Keys.snapshot])))
            preferences[Keys.snapshot] = json.encodeToString(TerminalSnapshot.serializer(), updated)
        }
        return updated
    }

    private fun decode(raw: String?): TerminalSnapshot =
        runCatching {
            if (raw.isNullOrBlank()) {
                TerminalSnapshot.initial()
            } else {
                json.decodeFromString(TerminalSnapshot.serializer(), raw)
            }
        }.getOrElse {
            TerminalSnapshot.initial()
        }.let(::sanitize)

    private fun sanitize(snapshot: TerminalSnapshot): TerminalSnapshot {
        val cleanSessions = snapshot.sessions
            .ifEmpty { listOf(TerminalSession.fresh()) }
            .take(MAX_SESSIONS)
            .mapIndexed { index, session ->
                normalizeSession(
                    session.copy(
                        title = session.title.ifBlank { "终端 ${index + 1}" },
                        lines = clampLines(session.lines),
                    ),
                )
            }
        val safeCurrentSessionId = snapshot.currentSessionId
            .takeIf { id -> cleanSessions.any { it.id == id } }
            ?: cleanSessions.first().id
        return TerminalSnapshot(
            sessions = cleanSessions.sortedByDescending { it.updatedAt },
            currentSessionId = safeCurrentSessionId,
        )
    }

    private fun normalizeSession(session: TerminalSession): TerminalSession =
        session.copy(
            cwd = defaultTerminalCwdForBackend(session.backend, session.cwd),
            lines = clampLines(session.lines),
        )

    private fun clampLines(lines: List<TerminalOutputLine>): List<TerminalOutputLine> =
        lines.takeLast(MAX_LINES)

    private companion object {
        const val MAX_LINES = 600
        const val MAX_SESSIONS = 12
    }
}
