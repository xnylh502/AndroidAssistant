package com.linbo.androidassistant.data

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import kotlin.concurrent.thread

data class RootAccessReport(
    val suCandidate: String?,
    val granted: Boolean,
    val uidLine: String,
    val managerPackages: List<String>,
    val message: String,
)

data class RootConfigureResult(
    val ok: Boolean,
    val report: RootAccessReport,
    val stdout: String,
    val stderr: String,
    val message: String,
)

class RootAccessService(
    private val context: Context,
) {
    suspend fun inspect(timeoutSeconds: Int = 8): RootAccessReport = withContext(Dispatchers.IO) {
        val su = resolveSuCandidate()
        if (su == null) {
            return@withContext RootAccessReport(
                suCandidate = null,
                granted = false,
                uidLine = "",
                managerPackages = installedManagers(),
                message = "未检测到 su。设备可能未 root，或 su 不在常见路径/PATH 中。",
            )
        }

        val result = runRootCommand("id", timeoutSeconds)
        val uidLine = (result.stdout.lineSequence().firstOrNull { it.contains("uid=") } ?: result.stdout).trim()
        val granted = result.exitCode == 0 && uidLine.contains("uid=0")
        RootAccessReport(
            suCandidate = su,
            granted = granted,
            uidLine = uidLine,
            managerPackages = installedManagers(),
            message = if (granted) {
                "Root 授权可用。"
            } else {
                "检测到 su，但没有拿到 uid=0。请在 Magisk/KernelSU/APatch 弹窗里授权本 App。"
            },
        )
    }

    suspend fun configure(timeoutSeconds: Int = 20): RootConfigureResult = withContext(Dispatchers.IO) {
        val before = inspect(timeoutSeconds = 8)
        if (!before.granted) {
            return@withContext RootConfigureResult(
                ok = false,
                report = before,
                stdout = "",
                stderr = "",
                message = before.message,
            )
        }

        val packageName = context.packageName
        val script = buildString {
            appendLine("id")
            appendLine("appops set --uid $packageName MANAGE_EXTERNAL_STORAGE allow 2>/dev/null || appops set $packageName MANAGE_EXTERNAL_STORAGE allow 2>/dev/null || true")
            appendLine("appops set --uid $packageName REQUEST_INSTALL_PACKAGES allow 2>/dev/null || appops set $packageName REQUEST_INSTALL_PACKAGES allow 2>/dev/null || true")
            if (Build.VERSION.SDK_INT <= 32) {
                appendLine("pm grant $packageName android.permission.READ_EXTERNAL_STORAGE 2>/dev/null || true")
            }
            if (Build.VERSION.SDK_INT <= 28) {
                appendLine("pm grant $packageName android.permission.WRITE_EXTERNAL_STORAGE 2>/dev/null || true")
            }
            appendLine("appops get $packageName 2>/dev/null | grep -E 'MANAGE_EXTERNAL_STORAGE|REQUEST_INSTALL_PACKAGES' || true")
        }

        val result = runRootCommand(script, timeoutSeconds)
        val after = inspect(timeoutSeconds = 8)
        RootConfigureResult(
            ok = after.granted && result.exitCode == 0,
            report = after,
            stdout = result.stdout,
            stderr = result.stderr,
            message = if (after.granted) {
                "Root 配置流程已执行。本 App 已尝试通过 appops/pm 授予可用权限。"
            } else {
                "Root 配置未完成：没有拿到 uid=0。"
            },
        )
    }

    suspend fun runRootCommand(command: String, timeoutSeconds: Int = 30): ShellCommandResult = withContext(Dispatchers.IO) {
        val su = resolveSuCandidate() ?: "su"
        val process = runCatching {
            ProcessBuilder(su, "-c", command).start()
        }.getOrElse { throwable ->
            return@withContext ShellCommandResult(
                exitCode = -1,
                timedOut = false,
                stdout = "",
                stderr = "无法启动 su：${throwable.message ?: "unknown"}",
            )
        }

        val stdoutBuilder = StringBuilder()
        val stderrBuilder = StringBuilder()
        val stdoutReader = thread(start = true, name = "assistant-root-stdout") {
            readRootStream(process.inputStream, stdoutBuilder)
        }
        val stderrReader = thread(start = true, name = "assistant-root-stderr") {
            readRootStream(process.errorStream, stderrBuilder)
        }

        val timeout = timeoutSeconds.coerceIn(1, 600)
        val completed = waitForProcess(process, timeout)
        if (!completed) {
            process.destroy()
        }
        stdoutReader.join(1_000)
        stderrReader.join(1_000)

        ShellCommandResult(
            exitCode = if (completed) process.exitValue() else -1,
            timedOut = !completed,
            stdout = stdoutBuilder.toString(),
            stderr = stderrBuilder.toString(),
        )
    }

    private fun installedManagers(): List<String> = ROOT_MANAGER_PACKAGES.filter { packageName ->
        runCatching { context.packageManager.getPackageInfo(packageName, 0) }.isSuccess
    }

    private fun resolveSuCandidate(): String? {
        SU_CANDIDATES
            .filter { candidate -> candidate.contains('/') }
            .firstOrNull { candidate -> File(candidate).canExecute() }
            ?.let { return it }

        return findSuInPath()
    }

    private fun findSuInPath(): String? = runCatching {
        val process = ProcessBuilder(
            "/system/bin/sh",
            "-c",
            "command -v su 2>/dev/null || which su 2>/dev/null",
        ).start()
        val completed = waitForProcess(process, 2)
        if (!completed) {
            process.destroy()
            return@runCatching null
        }
        if (process.exitValue() != 0) {
            return@runCatching null
        }
        process.inputStream.bufferedReader().readText()
            .lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() }
    }.getOrNull()

    private fun readRootStream(stream: InputStream, target: StringBuilder) {
        stream.bufferedReader().useLines { lines ->
            lines.forEach { line ->
                if (target.length < MAX_CAPTURE_CHARS) {
                    target.appendLine(line)
                }
            }
        }
    }

    private fun waitForProcess(process: Process, timeoutSeconds: Int): Boolean {
        val deadlineMillis = System.currentTimeMillis() + timeoutSeconds.coerceAtLeast(1) * 1_000L
        while (System.currentTimeMillis() < deadlineMillis) {
            try {
                process.exitValue()
                return true
            } catch (_: IllegalThreadStateException) {
                Thread.sleep(50)
            }
        }
        return try {
            process.exitValue()
            true
        } catch (_: IllegalThreadStateException) {
            false
        }
    }

    companion object {
        private const val MAX_CAPTURE_CHARS = 80_000
        private val SU_CANDIDATES = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/debug_ramdisk/su",
            "/data/adb/magisk/su",
        )
        private val ROOT_MANAGER_PACKAGES = listOf(
            "com.topjohnwu.magisk",
            "io.github.huskydg.magisk",
            "me.weishu.kernelsu",
            "io.github.vvb2060.magisk",
            "me.bmax.apatch",
        )
    }
}
