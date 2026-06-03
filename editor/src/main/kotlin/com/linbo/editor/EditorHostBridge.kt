package com.linbo.editor

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class HostTerminalLine(
    val text: String,
    val isCommand: Boolean = false,
    val isError: Boolean = false,
)

sealed interface EditorHostEvent {
    data class SetWorkspace(
        val workspacePath: String,
        val initialFile: String? = null,
    ) : EditorHostEvent

    data class OpenFile(
        val filePath: String,
        val line: Int? = null,
        val addedLines: List<Int> = emptyList(),
        val deletedLines: List<Int> = emptyList(),
    ) : EditorHostEvent

    data class AppendTerminal(
        val lines: List<HostTerminalLine>,
        val reveal: Boolean = true,
    ) : EditorHostEvent

    data class SyncTerminalState(
        val title: String,
        val cwd: String,
        val input: String,
        val lines: List<HostTerminalLine>,
        val running: Boolean,
        val reveal: Boolean = true,
    ) : EditorHostEvent

    data class AppendOutput(
        val lines: List<String>,
        val reveal: Boolean = false,
    ) : EditorHostEvent

    data object RefreshWorkspace : EditorHostEvent
}

object EditorHostBridge {
    private val _events = MutableSharedFlow<EditorHostEvent>(
        replay = 0,
        extraBufferCapacity = 128,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    val events = _events.asSharedFlow()

    suspend fun emit(event: EditorHostEvent) {
        _events.emit(event)
    }

    fun tryEmit(event: EditorHostEvent): Boolean = _events.tryEmit(event)
}

sealed interface EditorClientEvent {
    data class TerminalInputChanged(
        val input: String,
    ) : EditorClientEvent

    data class TerminalCommandSubmitted(
        val command: String,
    ) : EditorClientEvent

    data object TerminalCleared : EditorClientEvent

    data object TerminalNewSessionRequested : EditorClientEvent
}

object EditorClientBridge {
    private val _events = MutableSharedFlow<EditorClientEvent>(
        replay = 0,
        extraBufferCapacity = 128,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    val events = _events.asSharedFlow()

    suspend fun emit(event: EditorClientEvent) {
        _events.emit(event)
    }

    fun tryEmit(event: EditorClientEvent): Boolean = _events.tryEmit(event)
}
