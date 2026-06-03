package com.linbo.androidassistant.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class TermuxRunResult(
    val ok: Boolean,
    val started: Boolean,
    val timedOut: Boolean,
    val exitCode: Int?,
    val stdout: String,
    val stderr: String,
    val message: String,
)

data class TermuxLaunchResult(
    val started: Boolean,
    val message: String,
)

class TermuxBridge(
    private val context: Context,
) {
    fun isInstalled(): Boolean =
        runCatching { context.packageManager.getPackageInfo(TERMUX_PACKAGE, 0) }.isSuccess

    suspend fun runCommand(
        command: String,
        workdir: String = TERMUX_HOME,
        timeoutSeconds: Int = 120,
        background: Boolean = true,
        stdin: String? = null,
    ): TermuxRunResult = withContext(Dispatchers.IO) {
        if (!isInstalled()) {
            return@withContext TermuxRunResult(
                ok = false,
                started = false,
                timedOut = false,
                exitCode = null,
                stdout = "",
                stderr = "",
                message = "未检测到 Termux，请先安装 GitHub/F-Droid 版 Termux。",
            )
        }

        val (requestCode, deferred) = TermuxCommandResults.register()
        val resultIntent = Intent(context, TermuxResultService::class.java)
            .putExtra(TermuxResultService.EXTRA_REQUEST_CODE, requestCode)

        val pendingIntent = PendingIntent.getService(
            context,
            requestCode,
            resultIntent,
            PendingIntent.FLAG_ONE_SHOT or pendingIntentMutabilityFlag(),
        )

        val intent = Intent(ACTION_RUN_COMMAND)
            .setClassName(TERMUX_PACKAGE, RUN_COMMAND_SERVICE)
            .putExtra(EXTRA_COMMAND_PATH, TERMUX_BASH)
            .putExtra(EXTRA_ARGUMENTS, arrayOf("-lc", command))
            .putExtra(EXTRA_WORKDIR, workdir.ifBlank { TERMUX_HOME })
            .putExtra(EXTRA_BACKGROUND, background)
            .putExtra(EXTRA_COMMAND_LABEL, "Linodx")
            .putExtra(EXTRA_PENDING_INTENT, pendingIntent)
            .apply {
                if (stdin != null) {
                    putExtra(EXTRA_STDIN, stdin)
                }
                if (!background) {
                    putExtra(EXTRA_SESSION_ACTION, SESSION_ACTION_SWITCH_TO_NEW_SESSION_AND_OPEN_ACTIVITY)
                }
            }

        runCatching {
            context.startService(intent)
        }.onFailure { throwable ->
            TermuxCommandResults.remove(requestCode)
            return@withContext TermuxRunResult(
                ok = false,
                started = false,
                timedOut = false,
                exitCode = null,
                stdout = "",
                stderr = "",
                message = "无法启动 Termux RUN_COMMAND：${throwable.message ?: "unknown"}。请确认 Termux 已安装、Linodx 已获得 RUN_COMMAND 权限，并且 ~/.termux/termux.properties 已设置 allow-external-apps=true。",
            )
        }

        val timeoutMillis = timeoutSeconds.coerceIn(5, 600) * 1000L
        try {
            withTimeout(timeoutMillis) {
                deferred.await()
            }
        } catch (_: TimeoutCancellationException) {
            TermuxCommandResults.remove(requestCode)
            TermuxRunResult(
                ok = false,
                started = true,
                timedOut = true,
                exitCode = null,
                stdout = "",
                stderr = "",
                message = "Termux 命令已启动，但在 ${timeoutSeconds.coerceIn(5, 600)} 秒内没有返回结果。",
            )
        }
    }

    fun startDetachedCommand(
        command: String,
        workdir: String = TERMUX_HOME,
        label: String = "Linodx Terminal",
        background: Boolean = true,
    ): TermuxLaunchResult {
        if (!isInstalled()) {
            return TermuxLaunchResult(
                started = false,
                message = "未检测到 Termux，请先安装并完成首次启动。",
            )
        }

        val intent = Intent(ACTION_RUN_COMMAND)
            .setClassName(TERMUX_PACKAGE, RUN_COMMAND_SERVICE)
            .putExtra(EXTRA_COMMAND_PATH, TERMUX_BASH)
            .putExtra(EXTRA_ARGUMENTS, arrayOf("-lc", command))
            .putExtra(EXTRA_WORKDIR, workdir.ifBlank { TERMUX_HOME })
            .putExtra(EXTRA_BACKGROUND, background)
            .putExtra(EXTRA_COMMAND_LABEL, label)
            .apply {
                if (!background) {
                    putExtra(EXTRA_SESSION_ACTION, SESSION_ACTION_SWITCH_TO_NEW_SESSION_AND_OPEN_ACTIVITY)
                }
            }

        return runCatching {
            context.startService(intent)
            TermuxLaunchResult(
                started = true,
                message = if (background) {
                    "Termux 后台命令已提交。"
                } else {
                    "Termux 可见会话已启动。"
                },
            )
        }.getOrElse { throwable ->
            TermuxLaunchResult(
                started = false,
                message = throwable.message ?: "无法启动 Termux RUN_COMMAND。",
            )
        }
    }

    private fun pendingIntentMutabilityFlag(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE
        } else {
            0
        }

    companion object {
        const val TERMUX_PACKAGE = "com.termux"
        const val RUN_COMMAND_PERMISSION = "com.termux.permission.RUN_COMMAND"
        const val RUN_COMMAND_SERVICE = "com.termux.app.RunCommandService"
        const val ACTION_RUN_COMMAND = "com.termux.RUN_COMMAND"
        const val TERMUX_HOME = "/data/data/com.termux/files/home"
        const val TERMUX_BASH = "/data/data/com.termux/files/usr/bin/bash"

        const val EXTRA_COMMAND_PATH = "com.termux.RUN_COMMAND_PATH"
        const val EXTRA_ARGUMENTS = "com.termux.RUN_COMMAND_ARGUMENTS"
        const val EXTRA_STDIN = "com.termux.RUN_COMMAND_STDIN"
        const val EXTRA_WORKDIR = "com.termux.RUN_COMMAND_WORKDIR"
        const val EXTRA_BACKGROUND = "com.termux.RUN_COMMAND_BACKGROUND"
        const val EXTRA_SESSION_ACTION = "com.termux.RUN_COMMAND_SESSION_ACTION"
        const val EXTRA_COMMAND_LABEL = "com.termux.RUN_COMMAND_COMMAND_LABEL"
        const val EXTRA_PENDING_INTENT = "com.termux.RUN_COMMAND_PENDING_INTENT"

        const val EXTRA_PLUGIN_RESULT_BUNDLE = "result"
        const val RESULT_KEY_STDOUT = "stdout"
        const val RESULT_KEY_STDERR = "stderr"
        const val RESULT_KEY_EXIT_CODE = "exitCode"
        const val RESULT_KEY_ERR = "err"
        const val RESULT_KEY_ERRMSG = "errmsg"

        const val SESSION_ACTION_SWITCH_TO_NEW_SESSION_AND_OPEN_ACTIVITY = "0"
    }
}

object TermuxCommandResults {
    private val nextRequestCode = AtomicInteger(10_000)
    private val pending = ConcurrentHashMap<Int, CompletableDeferred<TermuxRunResult>>()

    fun register(): Pair<Int, CompletableDeferred<TermuxRunResult>> {
        val requestCode = nextRequestCode.incrementAndGet()
        val deferred = CompletableDeferred<TermuxRunResult>()
        pending[requestCode] = deferred
        return requestCode to deferred
    }

    fun complete(requestCode: Int, result: TermuxRunResult) {
        pending.remove(requestCode)?.complete(result)
    }

    fun remove(requestCode: Int) {
        pending.remove(requestCode)
    }

    fun resultFromBundle(bundle: Bundle?): TermuxRunResult {
        if (bundle == null) {
            return TermuxRunResult(
                ok = false,
                started = true,
                timedOut = false,
                exitCode = null,
                stdout = "",
                stderr = "",
                message = "Termux 没有返回结果 Bundle。",
            )
        }

        val exitCode = bundle.getInt(TermuxBridge.RESULT_KEY_EXIT_CODE, Int.MIN_VALUE)
            .takeIf { it != Int.MIN_VALUE }
        val err = bundle.getInt(TermuxBridge.RESULT_KEY_ERR, TERMUX_RESULT_OK)
        val errmsg = bundle.getString(TermuxBridge.RESULT_KEY_ERRMSG).orEmpty()
        val stdout = bundle.getString(TermuxBridge.RESULT_KEY_STDOUT).orEmpty()
        val stderr = bundle.getString(TermuxBridge.RESULT_KEY_STDERR).orEmpty()
        val ok = err == TERMUX_RESULT_OK && (exitCode == null || exitCode == 0)

        return TermuxRunResult(
            ok = ok,
            started = true,
            timedOut = false,
            exitCode = exitCode,
            stdout = stdout,
            stderr = stderr,
            message = if (ok) {
                "Termux 命令执行完成。"
            } else {
                errmsg.ifBlank { "Termux 命令执行失败。" }
            },
        )
    }

    private const val TERMUX_RESULT_OK = -1
}
