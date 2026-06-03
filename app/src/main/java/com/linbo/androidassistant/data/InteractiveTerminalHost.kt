package com.linbo.androidassistant.data

import android.content.Context
import android.os.Environment
import com.linbo.androidassistant.model.DEFAULT_LOCAL_TERMINAL_CWD
import com.linbo.androidassistant.model.TerminalLineKind
import com.linbo.androidassistant.model.TerminalOutputLine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.BufferedWriter
import java.io.File
import java.io.OutputStreamWriter
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

object InteractiveTerminalHost {
    private const val DONE_PREFIX = "__LINODX_DONE__"
    private const val DEFAULT_TIMEOUT_SECONDS = 600

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val runtimes = ConcurrentHashMap<String, InteractiveRuntime>()

    suspend fun submitCommand(
        context: Context,
        sessionId: String,
        command: String,
        cwd: String,
        linkedWorkspacePath: String?,
        waitForCompletion: Boolean,
        timeoutSeconds: Int = DEFAULT_TIMEOUT_SECONDS,
    ): AttachedTerminalCommandResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val repository = TerminalRepository(appContext)
        val effectiveCwd = resolveWorkingDirectory(
            preferred = cwd,
            linkedWorkspacePath = linkedWorkspacePath,
            context = appContext,
        )
        val runtime = ensureRuntime(
            context = appContext,
            sessionId = sessionId,
            startupCwd = effectiveCwd,
        )
        val normalizedCommand = command.trimEnd()
        if (normalizedCommand.isBlank()) {
            return@withContext AttachedTerminalCommandResult(
                sessionId = sessionId,
                liveStreaming = true,
                started = false,
                timedOut = false,
                exitCode = null,
                stdout = "",
                stderr = "命令为空。",
                message = "命令为空。",
                cwd = effectiveCwd,
            )
        }

        val deferred = CompletableDeferred<AttachedTerminalCommandResult>()
        val pending = PendingInteractiveCommand(
            marker = UUID.randomUUID().toString(),
            command = normalizedCommand,
            requestedCwd = effectiveCwd,
            waitForCompletion = waitForCompletion,
            deferred = deferred,
        )

        val accepted = runtime.lock.withLock {
            if (runtime.pending != null) {
                false
            } else {
                runtime.pending = pending
                true
            }
        }
        if (!accepted) {
            return@withContext AttachedTerminalCommandResult(
                sessionId = sessionId,
                liveStreaming = true,
                started = false,
                timedOut = false,
                exitCode = null,
                stdout = "",
                stderr = "当前 Android PTY 会话还有上一条命令未完成。",
                message = "当前 Android PTY 会话还有上一条命令未完成。",
                cwd = effectiveCwd,
            )
        }

        repository.bindWorkspace(sessionId, linkedWorkspacePath)
        repository.startRun(
            sessionId = sessionId,
            command = normalizedCommand,
            cwd = effectiveCwd,
            runId = pending.marker,
        )

        val payload = buildInteractivePayload(
            command = normalizedCommand,
            cwd = effectiveCwd,
            marker = pending.marker,
        )
        val writeError = runCatching {
            runtime.writer.write(payload)
            runtime.writer.flush()
        }.exceptionOrNull()
        if (writeError != null) {
            runtime.lock.withLock {
                runtime.pending = null
            }
            val message = writeError.message ?: "无法把命令写入 Android PTY。"
            repository.markRunFailure(sessionId, message, effectiveCwd)
            return@withContext AttachedTerminalCommandResult(
                sessionId = sessionId,
                liveStreaming = true,
                started = false,
                timedOut = false,
                exitCode = null,
                stdout = "",
                stderr = message,
                message = message,
                cwd = effectiveCwd,
            )
        }

        if (!waitForCompletion) {
            return@withContext AttachedTerminalCommandResult(
                sessionId = sessionId,
                liveStreaming = true,
                started = true,
                timedOut = false,
                exitCode = null,
                stdout = "",
                stderr = "",
                message = "Android PTY 已接收命令，输出会持续回流到当前终端会话。",
                cwd = effectiveCwd,
            )
        }

        val safeTimeout = timeoutSeconds.coerceIn(5, DEFAULT_TIMEOUT_SECONDS)
        try {
            withTimeout(safeTimeout * 1000L) {
                deferred.await()
            }
        } catch (_: TimeoutCancellationException) {
            AttachedTerminalCommandResult(
                sessionId = sessionId,
                liveStreaming = true,
                started = true,
                timedOut = true,
                exitCode = null,
                stdout = pending.stdout.toString(),
                stderr = pending.stderr.toString(),
                message = "Android PTY 命令仍在运行，${safeTimeout} 秒内没有结束。",
                cwd = effectiveCwd,
            )
        }
    }

    suspend fun releaseSession(sessionId: String) {
        val runtime = runtimes.remove(sessionId) ?: return
        runtime.lock.withLock {
            val pending = runtime.pending
            runtime.pending = null
            pending?.deferred?.complete(
                AttachedTerminalCommandResult(
                    sessionId = sessionId,
                    liveStreaming = true,
                    started = false,
                    timedOut = false,
                    exitCode = null,
                    stdout = pending.stdout.toString(),
                    stderr = pending.stderr.toString(),
                    message = "Android PTY 会话已关闭。",
                    cwd = pending.requestedCwd,
                ),
            )
        }
        runCatching { runtime.process.destroy() }
    }

    private suspend fun ensureRuntime(
        context: Context,
        sessionId: String,
        startupCwd: String,
    ): InteractiveRuntime {
        runtimes[sessionId]?.let { existing ->
            if (existing.process.isAlive) {
                return existing
            }
            runtimes.remove(sessionId)
        }

        val workdir = resolveDirectory(startupCwd, context)
        val process = ProcessBuilder("/system/bin/sh")
            .directory(workdir)
            .redirectErrorStream(false)
            .start()
        val writer = BufferedWriter(OutputStreamWriter(process.outputStream, Charsets.UTF_8))
        val runtime = InteractiveRuntime(
            sessionId = sessionId,
            process = process,
            writer = writer,
        )
        runtimes[sessionId] = runtime

        launchReader(
            sessionId = sessionId,
            runtime = runtime,
            kind = TerminalLineKind.STDOUT,
            context = context,
            lines = process.inputStream.bufferedReader(Charsets.UTF_8).lineSequence(),
        )
        launchReader(
            sessionId = sessionId,
            runtime = runtime,
            kind = TerminalLineKind.STDERR,
            context = context,
            lines = process.errorStream.bufferedReader(Charsets.UTF_8).lineSequence(),
        )
        scope.launch {
            process.waitFor()
            handleProcessExit(context, sessionId, runtime)
        }
        return runtime
    }

    private fun launchReader(
        sessionId: String,
        runtime: InteractiveRuntime,
        kind: TerminalLineKind,
        context: Context,
        lines: Sequence<String>,
    ) {
        scope.launch {
            val repository = TerminalRepository(context)
            runCatching {
                for (line in lines) {
                    if (!handleSpecialLine(repository, runtime, sessionId, line)) {
                        repository.appendLines(
                            sessionId,
                            listOf(TerminalOutputLine(text = line, kind = kind)),
                        )
                        runtime.lock.withLock {
                            val pending = runtime.pending
                            if (pending != null) {
                                when (kind) {
                                    TerminalLineKind.STDOUT -> pending.stdout.appendLine(line)
                                    TerminalLineKind.STDERR -> pending.stderr.appendLine(line)
                                    else -> Unit
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private suspend fun handleSpecialLine(
        repository: TerminalRepository,
        runtime: InteractiveRuntime,
        sessionId: String,
        line: String,
    ): Boolean {
        if (!line.startsWith(DONE_PREFIX)) {
            return false
        }
        val payload = line.removePrefix(DONE_PREFIX)
        val segments = payload.split('\t', limit = 3)
        val marker = segments.getOrNull(0).orEmpty()
        val exitCode = segments.getOrNull(1)?.toIntOrNull()
        val cwd = segments.getOrNull(2).orEmpty()
        val pending = runtime.lock.withLock {
            val current = runtime.pending
            if (current != null && current.marker == marker) {
                runtime.pending = null
                current
            } else {
                null
            }
        } ?: return true

        repository.finishRun(
            sessionId = sessionId,
            exitCode = exitCode,
            cwd = cwd.ifBlank { pending.requestedCwd },
        )
        pending.deferred.complete(
            AttachedTerminalCommandResult(
                sessionId = sessionId,
                liveStreaming = true,
                started = true,
                timedOut = false,
                exitCode = exitCode,
                stdout = pending.stdout.toString(),
                stderr = pending.stderr.toString(),
                message = if (exitCode == 0) {
                    "Android PTY 命令执行完成。"
                } else {
                    "Android PTY 命令执行结束，退出码 $exitCode。"
                },
                cwd = cwd.ifBlank { pending.requestedCwd },
            ),
        )
        return true
    }

    private suspend fun handleProcessExit(
        context: Context,
        sessionId: String,
        runtime: InteractiveRuntime,
    ) {
        runtimes.remove(sessionId, runtime)
        val pending = runtime.lock.withLock {
            val current = runtime.pending
            runtime.pending = null
            current
        } ?: return
        val repository = TerminalRepository(context)
        val message = "Android PTY shell 已退出。"
        repository.markRunFailure(sessionId, message, pending.requestedCwd)
        pending.deferred.complete(
            AttachedTerminalCommandResult(
                sessionId = sessionId,
                liveStreaming = true,
                started = false,
                timedOut = false,
                exitCode = null,
                stdout = pending.stdout.toString(),
                stderr = pending.stderr.append(message).toString(),
                message = message,
                cwd = pending.requestedCwd,
            ),
        )
    }

    private fun buildInteractivePayload(
        command: String,
        cwd: String,
        marker: String,
    ): String = buildString {
        appendLine("cd ${shellQuote(cwd)} >/dev/null 2>&1 || true")
        appendLine(command)
        appendLine("__linodx_rc=\$?")
        appendLine("printf '${DONE_PREFIX}%s\\t%s\\t%s\\n' ${shellQuote(marker)} \"\$__linodx_rc\" \"\$PWD\"")
    }

    private fun resolveWorkingDirectory(
        preferred: String,
        linkedWorkspacePath: String?,
        context: Context,
    ): String {
        val candidates = listOf(
            preferred,
            linkedWorkspacePath.orEmpty(),
            Environment.getExternalStorageDirectory()?.absolutePath.orEmpty(),
            context.getExternalFilesDir(null)?.absolutePath.orEmpty(),
            DEFAULT_LOCAL_TERMINAL_CWD,
        )
        return candidates
            .map { it.trim() }
            .firstOrNull { path ->
                path.isNotBlank() && !path.startsWith(TermuxBridge.TERMUX_HOME)
            }
            ?: DEFAULT_LOCAL_TERMINAL_CWD
    }

    private fun resolveDirectory(
        preferred: String,
        context: Context,
    ): File {
        val target = File(preferred)
        if (target.exists() && target.isDirectory) {
            return target
        }
        val shared = Environment.getExternalStorageDirectory()
        if (shared != null && shared.exists() && shared.isDirectory) {
            return shared
        }
        return context.filesDir
    }

    private fun shellQuote(value: String): String =
        "'${value.replace("'", "'\"'\"'")}'"

    private data class PendingInteractiveCommand(
        val marker: String,
        val command: String,
        val requestedCwd: String,
        val waitForCompletion: Boolean,
        val deferred: CompletableDeferred<AttachedTerminalCommandResult>,
        val stdout: StringBuilder = StringBuilder(),
        val stderr: StringBuilder = StringBuilder(),
    )

    private data class InteractiveRuntime(
        val sessionId: String,
        val process: Process,
        val writer: BufferedWriter,
        val lock: Mutex = Mutex(),
        var pending: PendingInteractiveCommand? = null,
    )
}
