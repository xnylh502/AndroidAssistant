package com.linbo.androidassistant.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Environment
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.linbo.androidassistant.MainActivity
import com.linbo.androidassistant.R
import com.linbo.androidassistant.model.TerminalBackend
import com.linbo.androidassistant.model.TerminalLineKind
import com.linbo.androidassistant.model.TerminalOutputLine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class AttachedTerminalCommandResult(
    val sessionId: String,
    val liveStreaming: Boolean,
    val started: Boolean,
    val timedOut: Boolean,
    val exitCode: Int?,
    val stdout: String,
    val stderr: String,
    val message: String,
    val cwd: String,
)

class TerminalSessionService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repository: TerminalRepository
    private lateinit var termuxBridge: TermuxBridge
    private val activeJobs = ConcurrentHashMap<String, kotlinx.coroutines.Job>()

    override fun onCreate() {
        super.onCreate()
        repository = TerminalRepository(applicationContext)
        termuxBridge = TermuxBridge(applicationContext)
        ensureNotificationChannel()
        promoteToForeground()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        promoteToForeground()
        val action = intent?.action
        if (action == ACTION_RUN_COMMAND) {
            val sessionId = intent.getStringExtra(EXTRA_SESSION_ID).orEmpty()
            val command = intent.getStringExtra(EXTRA_COMMAND).orEmpty()
            val cwd = intent.getStringExtra(EXTRA_CWD).orEmpty()
            val linkedWorkspacePath = intent.getStringExtra(EXTRA_LINKED_WORKSPACE_PATH)
            val backend = intent.getStringExtra(EXTRA_BACKEND)
                ?.let { value -> runCatching { TerminalBackend.valueOf(value) }.getOrNull() }
                ?: TerminalBackend.TERMUX
            if (sessionId.isNotBlank() && command.isNotBlank()) {
                serviceScope.launch {
                    runSessionCommand(
                        sessionId = sessionId,
                        command = command,
                        cwd = cwd,
                        linkedWorkspacePath = linkedWorkspacePath,
                        backend = backend,
                    )
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    private suspend fun runSessionCommand(
        sessionId: String,
        command: String,
        cwd: String,
        linkedWorkspacePath: String?,
        backend: TerminalBackend,
    ) {
        if (backend == TerminalBackend.LOCAL_PTY) {
            InteractiveTerminalHost.submitCommand(
                context = applicationContext,
                sessionId = sessionId,
                command = command,
                cwd = cwd,
                linkedWorkspacePath = linkedWorkspacePath,
                waitForCompletion = false,
                timeoutSeconds = DEFAULT_TIMEOUT_SECONDS,
            )
            stopIfIdle()
            return
        }

        if (activeJobs[sessionId]?.isActive == true) {
            repository.markRunFailure(
                sessionId = sessionId,
                message = "This terminal session is already running a command.",
            )
            return
        }

        val runId = UUID.randomUUID().toString()
        val runtimePaths = runCatching {
            TerminalRuntimePaths.create(
                sessionId = sessionId,
                runId = runId,
                commandBody = command,
            )
        }.getOrElse { throwable ->
            repository.markRunFailure(
                sessionId = sessionId,
                message = throwable.message ?: "Unable to prepare shared runtime directory.",
                cwd = cwd,
            )
            stopIfIdle()
            return
        }

        val effectiveCwd = cwd.ifBlank {
            linkedWorkspacePath?.ifBlank { null } ?: TermuxBridge.TERMUX_HOME
        }

        repository.bindWorkspace(sessionId, linkedWorkspacePath)
        repository.startRun(
            sessionId = sessionId,
            command = command,
            cwd = effectiveCwd,
            runId = runId,
        )

        val launched = termuxBridge.startDetachedCommand(
            command = buildWrappedCommand(runtimePaths, effectiveCwd),
            workdir = TermuxBridge.TERMUX_HOME,
            label = "Linodx Terminal",
            background = false,
        )
        if (!launched.started) {
            repository.markRunFailure(
                sessionId = sessionId,
                message = launched.message,
                cwd = effectiveCwd,
            )
            stopIfIdle()
            return
        }

        activeJobs[sessionId] = serviceScope.launch {
            pollRuntime(
                sessionId = sessionId,
                runtimePaths = runtimePaths,
                fallbackCwd = effectiveCwd,
            )
        }
        promoteToForeground()
    }

    private suspend fun pollRuntime(
        sessionId: String,
        runtimePaths: TerminalRuntimePaths,
        fallbackCwd: String,
    ) {
        val stdoutCursor = FileCursor()
        val stderrCursor = FileCursor()
        val launchedAt = System.currentTimeMillis()
        var stateObserved = false

        while (true) {
            val newStdout = readNewLines(runtimePaths.stdoutFile, stdoutCursor, TerminalLineKind.STDOUT)
            val newStderr = readNewLines(runtimePaths.stderrFile, stderrCursor, TerminalLineKind.STDERR)
            repository.appendLines(sessionId, newStdout + newStderr)

            val state = runtimePaths.stateFile.takeIf { it.exists() }
                ?.readText()
                ?.trim()
                ?.lowercase()
                .orEmpty()
            if (state == "started" || state == "running" || state == "finished") {
                stateObserved = true
            }

            val exitCode = readExitCode(runtimePaths.exitCodeFile)
            if (exitCode != null) {
                val trailing = stdoutCursor.flush(TerminalLineKind.STDOUT) +
                    stderrCursor.flush(TerminalLineKind.STDERR)
                val cwd = runtimePaths.cwdFile.takeIf { it.exists() }
                    ?.readText()
                    ?.trim()
                    ?.ifBlank { fallbackCwd }
                    ?: fallbackCwd
                repository.finishRun(
                    sessionId = sessionId,
                    exitCode = exitCode,
                    cwd = cwd,
                    trailingLines = trailing,
                )
                break
            }

            if (!stateObserved && System.currentTimeMillis() - launchedAt > STARTUP_TIMEOUT_MS) {
                repository.markRunFailure(
                    sessionId = sessionId,
                    message = "Termux 后台会话没有真正启动，命令未进入运行态。",
                    cwd = fallbackCwd,
                )
                break
            }

            delay(POLL_INTERVAL_MS)
        }

        activeJobs.remove(sessionId)
        stopIfIdle()
    }

    private fun readNewLines(
        file: File,
        cursor: FileCursor,
        kind: TerminalLineKind,
    ): List<TerminalOutputLine> {
        if (!file.exists()) {
            return emptyList()
        }

        val builder = StringBuilder(cursor.carry)
        RandomAccessFile(file, "r").use { randomAccess ->
            if (cursor.offset > randomAccess.length()) {
                cursor.offset = 0L
                cursor.carry = ""
                builder.clear()
            }
            randomAccess.seek(cursor.offset)
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = randomAccess.read(buffer)
                if (read <= 0) break
                builder.append(String(buffer, 0, read, Charsets.UTF_8))
            }
            cursor.offset = randomAccess.filePointer
        }

        val normalized = builder.toString()
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        if (normalized.isEmpty()) {
            return emptyList()
        }

        val endsWithNewLine = normalized.endsWith('\n')
        val parts = normalized.split('\n')
        cursor.carry = if (endsWithNewLine) "" else parts.lastOrNull().orEmpty()
        val completed = if (endsWithNewLine) parts.dropLast(1) else parts.dropLast(1)
        return completed.map { line ->
            TerminalOutputLine(
                text = line,
                kind = kind,
            )
        }
    }

    private fun readExitCode(file: File): Int? {
        if (!file.exists()) {
            return null
        }
        return file.readText().trim().toIntOrNull()
    }

    private fun stopIfIdle() {
        if (activeJobs.isEmpty()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_DETACH)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
            stopSelf()
        } else {
            promoteToForeground()
        }
    }

    private fun promoteToForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = android.app.PendingIntent.getActivity(
            this,
            2001,
            intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    android.app.PendingIntent.FLAG_IMMUTABLE
                } else {
                    0
                },
        )

        val activeCount = activeJobs.count { it.value.isActive }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_linodx)
            .setContentTitle("Linodx 安卓终端")
            .setContentText(
                if (activeCount > 0) {
                    "Termux 正在运行 $activeCount 个终端任务"
                } else {
                    "终端会话待命中"
                },
            )
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) {
            return
        }
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Linodx Terminal",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Keeps long-running Termux coding tasks alive."
            },
        )
    }

    private fun buildWrappedCommand(
        runtimePaths: TerminalRuntimePaths,
        cwd: String,
    ): String = buildRuntimeCommand(runtimePaths, cwd)

    private fun shellQuote(value: String): String =
        quoteForShell(value)

    private data class FileCursor(
        var offset: Long = 0L,
        var carry: String = "",
    ) {
        fun flush(kind: TerminalLineKind): List<TerminalOutputLine> {
            val pending = carry
            carry = ""
            return if (pending.isBlank()) {
                emptyList()
            } else {
                listOf(
                    TerminalOutputLine(
                        text = pending,
                        kind = kind,
                    ),
                )
            }
        }
    }

    private data class TerminalRuntimePaths(
        val runtimeDir: File,
        val commandFile: File,
        val stateFile: File,
        val stdoutFile: File,
        val stderrFile: File,
        val cwdFile: File,
        val exitCodeFile: File,
        val commandBody: String,
    ) {
        companion object {
            fun create(
                sessionId: String,
                runId: String,
                commandBody: String,
            ): TerminalRuntimePaths {
                val root = File(
                    Environment.getExternalStorageDirectory(),
                    "Linodx/runtime/$sessionId/$runId",
                )
                if (!root.exists() && !root.mkdirs()) {
                    error("Unable to create runtime directory: ${root.absolutePath}")
                }
                val normalizedCommand = commandBody
                    .replace("\r\n", "\n")
                    .replace('\r', '\n')
                    .trimEnd() + "\n"
                val commandFile = File(root, "command.sh").apply {
                    writeText(normalizedCommand, Charsets.UTF_8)
                }
                return TerminalRuntimePaths(
                    runtimeDir = root,
                    commandFile = commandFile,
                    stateFile = File(root, "state.txt"),
                    stdoutFile = File(root, "stdout.log"),
                    stderrFile = File(root, "stderr.log"),
                    cwdFile = File(root, "cwd.txt"),
                    exitCodeFile = File(root, "exit_code.txt"),
                    commandBody = commandBody,
                )
            }
        }
    }

    companion object {
        private const val ACTION_RUN_COMMAND = "com.linbo.androidassistant.terminal.RUN"
        private const val EXTRA_SESSION_ID = "session_id"
        private const val EXTRA_COMMAND = "command"
        private const val EXTRA_CWD = "cwd"
        private const val EXTRA_LINKED_WORKSPACE_PATH = "linked_workspace_path"
        private const val EXTRA_BACKEND = "backend"
        private const val CHANNEL_ID = "linodx_terminal"
        private const val NOTIFICATION_ID = 4201
        private const val POLL_INTERVAL_MS = 700L
        private const val STARTUP_TIMEOUT_MS = 12_000L
        private const val BUFFER_SIZE = 16 * 1024
        private const val DEFAULT_TIMEOUT_SECONDS = 600

        suspend fun executeAgentCommand(
            context: Context,
            sessionId: String,
            command: String,
            cwd: String,
            linkedWorkspacePath: String?,
            timeoutSeconds: Int,
            background: Boolean,
            backend: TerminalBackend,
        ): AttachedTerminalCommandResult = withContext(Dispatchers.IO) {
            if (backend == TerminalBackend.LOCAL_PTY) {
                return@withContext InteractiveTerminalHost.submitCommand(
                    context = context.applicationContext,
                    sessionId = sessionId,
                    command = command,
                    cwd = cwd,
                    linkedWorkspacePath = linkedWorkspacePath,
                    waitForCompletion = !background,
                    timeoutSeconds = timeoutSeconds,
                )
            }

            val appContext = context.applicationContext
            val repository = TerminalRepository(appContext)
            val termuxBridge = TermuxBridge(appContext)
            val effectiveCwd = cwd.ifBlank {
                linkedWorkspacePath?.ifBlank { null } ?: TermuxBridge.TERMUX_HOME
            }

            if (!termuxBridge.isInstalled()) {
                val message = "当前设备未安装 Termux。"
                repository.markRunFailure(sessionId, message, effectiveCwd)
                return@withContext AttachedTerminalCommandResult(
                    sessionId = sessionId,
                    liveStreaming = background,
                    started = false,
                    timedOut = false,
                    exitCode = null,
                    stdout = "",
                    stderr = message,
                    message = message,
                    cwd = effectiveCwd,
                )
            }

            if (!hasRunCommandPermission(appContext)) {
                val message = "Linodx 尚未获得 Termux RUN_COMMAND 权限。"
                repository.markRunFailure(sessionId, message, effectiveCwd)
                return@withContext AttachedTerminalCommandResult(
                    sessionId = sessionId,
                    liveStreaming = background,
                    started = false,
                    timedOut = false,
                    exitCode = null,
                    stdout = "",
                    stderr = message,
                    message = message,
                    cwd = effectiveCwd,
                )
            }

            repository.bindWorkspace(sessionId, linkedWorkspacePath)

            if (background) {
                return@withContext runCatching {
                    startCommand(
                        context = appContext,
                        sessionId = sessionId,
                        command = command,
                        cwd = effectiveCwd,
                        linkedWorkspacePath = linkedWorkspacePath,
                        backend = backend,
                    )
                    AttachedTerminalCommandResult(
                        sessionId = sessionId,
                        liveStreaming = true,
                        started = true,
                        timedOut = false,
                        exitCode = null,
                        stdout = "",
                        stderr = "",
                        message = "已切到可见 Termux 会话。你可以在 Termux 前台和 Linodx 面板里同时观察输出。",
                        cwd = effectiveCwd,
                    )
                }.getOrElse { throwable ->
                    val message = throwable.message ?: "无法把命令附加到 Termux 终端服务。"
                    repository.markRunFailure(sessionId, message, effectiveCwd)
                    AttachedTerminalCommandResult(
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
            }

            val runId = UUID.randomUUID().toString()
            val runtimePaths = runCatching {
                TerminalRuntimePaths.create(
                    sessionId = sessionId,
                    runId = runId,
                    commandBody = command,
                )
            }.getOrElse { throwable ->
                val message = throwable.message ?: "无法准备共享运行目录。"
                repository.markRunFailure(sessionId, message, effectiveCwd)
                return@withContext AttachedTerminalCommandResult(
                    sessionId = sessionId,
                    liveStreaming = false,
                    started = false,
                    timedOut = false,
                    exitCode = null,
                    stdout = "",
                    stderr = message,
                    message = message,
                    cwd = effectiveCwd,
                )
            }

            repository.startRun(
                sessionId = sessionId,
                command = command,
                cwd = effectiveCwd,
                runId = runId,
            )

            val result = termuxBridge.runCommand(
                command = buildRuntimeCommand(runtimePaths, effectiveCwd),
                workdir = TermuxBridge.TERMUX_HOME,
                timeoutSeconds = timeoutSeconds,
                background = false,
            )
            val resolvedCwd = runtimePaths.cwdFile.takeIf { it.exists() }
                ?.readText()
                ?.trim()
                ?.ifBlank { effectiveCwd }
                ?: effectiveCwd
            val trailingLines = buildTerminalLines(
                stdout = result.stdout,
                stderr = result.stderr,
                timedOut = result.timedOut,
                timeoutSeconds = timeoutSeconds,
            )

            when {
                !result.started -> repository.markRunFailure(
                    sessionId = sessionId,
                    message = result.message,
                    cwd = resolvedCwd,
                )

                else -> repository.finishRun(
                    sessionId = sessionId,
                    exitCode = result.exitCode,
                    cwd = resolvedCwd,
                    trailingLines = trailingLines,
                )
            }

            AttachedTerminalCommandResult(
                sessionId = sessionId,
                liveStreaming = false,
                started = result.started,
                timedOut = result.timedOut,
                exitCode = result.exitCode,
                stdout = result.stdout,
                stderr = result.stderr,
                message = result.message,
                cwd = resolvedCwd,
            )
        }

        fun startCommand(
            context: Context,
            sessionId: String,
            command: String,
            cwd: String,
            linkedWorkspacePath: String?,
            backend: TerminalBackend,
        ) {
            val intent = Intent(context, TerminalSessionService::class.java)
                .setAction(ACTION_RUN_COMMAND)
                .putExtra(EXTRA_SESSION_ID, sessionId)
                .putExtra(EXTRA_COMMAND, command)
                .putExtra(EXTRA_CWD, cwd)
                .putExtra(EXTRA_LINKED_WORKSPACE_PATH, linkedWorkspacePath)
                .putExtra(EXTRA_BACKEND, backend.name)
            ContextCompat.startForegroundService(context, intent)
        }

        private fun hasRunCommandPermission(context: Context): Boolean =
            context.packageManager.checkPermission(
                TermuxBridge.RUN_COMMAND_PERMISSION,
                context.packageName,
            ) == PackageManager.PERMISSION_GRANTED

        private fun buildRuntimeCommand(
            runtimePaths: TerminalRuntimePaths,
            cwd: String,
        ): String {
            return buildString {
                appendLine("RUNTIME_DIR=${quoteForShell(runtimePaths.runtimeDir.absolutePath)}")
                appendLine("mkdir -p \"\$RUNTIME_DIR\"")
                appendLine("chmod 700 ${quoteForShell(runtimePaths.commandFile.absolutePath)} >/dev/null 2>&1 || true")
                appendLine(": > \"\$RUNTIME_DIR/stdout.log\"")
                appendLine(": > \"\$RUNTIME_DIR/stderr.log\"")
                appendLine("printf '%s' \"started\" > \"\$RUNTIME_DIR/state.txt\"")
                appendLine("rm -f \"\$RUNTIME_DIR/exit_code.txt\" \"\$RUNTIME_DIR/cwd.txt\"")
                appendLine("if [ ! -e \"\$HOME/storage/shared\" ]; then")
                appendLine("  termux-setup-storage >/dev/null 2>&1 || true")
                appendLine("fi")
                appendLine("START_DIR=${quoteForShell(cwd)}")
                appendLine("if [ -n \"\$START_DIR\" ] && [ -d \"\$START_DIR\" ]; then")
                appendLine("  cd \"\$START_DIR\" || cd \"\$HOME\"")
                appendLine("else")
                appendLine("  cd \"\$HOME\"")
                appendLine("fi")
                appendLine("printf '%s' \"running\" > \"\$RUNTIME_DIR/state.txt\"")
                appendLine("{")
                appendLine("  source ${quoteForShell(runtimePaths.commandFile.absolutePath)}")
                appendLine("} > >(tee -a \"\$RUNTIME_DIR/stdout.log\") 2> >(tee -a \"\$RUNTIME_DIR/stderr.log\" >&2)")
                appendLine("STATUS=\$?")
                appendLine("pwd > \"\$RUNTIME_DIR/cwd.txt\"")
                appendLine("printf '%s' \"\$STATUS\" > \"\$RUNTIME_DIR/exit_code.txt\"")
                appendLine("printf '%s' \"finished\" > \"\$RUNTIME_DIR/state.txt\"")
                appendLine("exit \"\$STATUS\"")
            }
        }

        private fun quoteForShell(value: String): String =
            "'${value.replace("'", "'\"'\"'")}'"

        private fun buildTerminalLines(
            stdout: String,
            stderr: String,
            timedOut: Boolean,
            timeoutSeconds: Int,
        ): List<TerminalOutputLine> {
            val lines = buildList {
                stdout.lineSequence()
                    .forEach { line ->
                        add(TerminalOutputLine(text = line, kind = TerminalLineKind.STDOUT))
                    }
                stderr.lineSequence()
                    .forEach { line ->
                        add(TerminalOutputLine(text = line, kind = TerminalLineKind.STDERR))
                    }
                if (timedOut) {
                    add(
                        TerminalOutputLine(
                            text = "Command timed out after ${timeoutSeconds.coerceIn(5, 600)} seconds.",
                            kind = TerminalLineKind.STDERR,
                        ),
                    )
                }
            }
            return lines
        }
    }
}
