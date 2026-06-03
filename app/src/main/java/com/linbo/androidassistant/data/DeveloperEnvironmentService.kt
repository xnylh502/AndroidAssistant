package com.linbo.androidassistant.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class DeveloperEnvironmentSpec(
    val id: String,
    val name: String,
    val packageNames: List<String>,
    val category: String,
    val description: String,
    val installUrls: List<String>,
    val setupHint: String,
)

data class DeveloperEnvironmentStatus(
    val spec: DeveloperEnvironmentSpec,
    val installed: Boolean,
    val installedPackage: String?,
)

data class DeveloperEnvironmentReport(
    val androidVersion: String,
    val sdkInt: Int,
    val allFilesAccess: Boolean,
    val packageInstallerAllowed: Boolean,
    val apps: List<DeveloperEnvironmentStatus>,
    val termuxSetupChecklist: List<String>,
    val bootstrapProfiles: List<String>,
)

data class EnvironmentActionResult(
    val ok: Boolean,
    val targetId: String,
    val action: String,
    val message: String,
)

data class TermuxEnvironmentStatus(
    val installed: Boolean,
    val runCommandReachable: Boolean,
    val activated: Boolean,
    val shell: String,
    val workdir: String,
    val installedTools: List<String>,
    val missingTools: List<String>,
    val apkReady: Boolean = false,
    val installedApkTools: List<String> = emptyList(),
    val missingApkTools: List<String> = emptyList(),
    val nextStep: String,
    val message: String,
)

data class TermuxCodingSetupResult(
    val ok: Boolean,
    val profile: String,
    val installed: Boolean,
    val runCommandReachable: Boolean,
    val activated: Boolean,
    val command: String,
    val stdout: String,
    val stderr: String,
    val message: String,
)

data class ApkUnpackResult(
    val ok: Boolean,
    val apkPath: String,
    val outputDir: String,
    val command: String,
    val stdout: String,
    val stderr: String,
    val message: String,
    val usedTools: List<String>,
    val missingTools: List<String>,
)

data class ApkProjectCommandResult(
    val ok: Boolean,
    val projectDir: String,
    val command: String,
    val stdout: String,
    val stderr: String,
    val message: String,
    val outputApk: String? = null,
)

class DeveloperEnvironmentService(
    private val context: Context,
) {
    private val packageManager = context.packageManager
    private val termuxBridge = TermuxBridge(context)

    private data class TermuxToolProbe(
        val started: Boolean,
        val ok: Boolean,
        val timedOut: Boolean,
        val stdout: String,
        val stderr: String,
        val message: String,
        val installedTools: List<String>,
        val missingTools: List<String>,
    )

    suspend fun inspect(): DeveloperEnvironmentReport = withContext(Dispatchers.IO) {
        DeveloperEnvironmentReport(
            androidVersion = Build.VERSION.RELEASE ?: "unknown",
            sdkInt = Build.VERSION.SDK_INT,
            allFilesAccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else {
                true
            },
            packageInstallerAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                packageManager.canRequestPackageInstalls()
            } else {
                true
            },
            apps = EnvironmentCatalog.apps.map { spec ->
                val installedPackage = findInstalledPackage(spec.packageNames)
                DeveloperEnvironmentStatus(
                    spec = spec,
                    installed = installedPackage != null,
                    installedPackage = installedPackage,
                )
            },
            termuxSetupChecklist = termuxSetupChecklist(),
            bootstrapProfiles = EnvironmentCatalog.termuxProfiles.keys.toList(),
        )
    }

    fun openSetupTarget(targetId: String): EnvironmentActionResult {
        val spec = EnvironmentCatalog.apps.firstOrNull { it.id == targetId }
            ?: return EnvironmentActionResult(
                ok = false,
                targetId = targetId,
                action = "unknown",
                message = "未知环境: $targetId",
            )

        val installedPackage = findInstalledPackage(spec.packageNames)
        if (installedPackage != null) {
            val launchIntent = packageManager.getLaunchIntentForPackage(installedPackage)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                return EnvironmentActionResult(
                    ok = true,
                    targetId = targetId,
                    action = "launch",
                    message = if (targetId == "termux") {
                        "已打开 Termux。注意：打开 Termux 不等于 RUN_COMMAND 已激活；如需让 AI 后台执行命令，请先运行初始化命令并授权。"
                    } else {
                        "已打开 ${spec.name}"
                    },
                )
            }
        }

        if (spec.installUrls.isEmpty()) {
            return EnvironmentActionResult(
                ok = false,
                targetId = targetId,
                action = "install",
                message = "${spec.name} 没有配置安装地址",
            )
        }

        val openedUrl = spec.installUrls.firstOrNull { url -> openUrl(url) }
        if (openedUrl == null) {
            return EnvironmentActionResult(
                ok = false,
                targetId = targetId,
                action = "open_install_page",
                message = "无法打开 ${spec.name} 安装入口，请检查浏览器或应用商店。",
            )
        }

        return EnvironmentActionResult(
            ok = true,
            targetId = targetId,
            action = "open_install_page",
            message = "已打开 ${spec.name} 安装入口: $openedUrl",
        )
    }

    fun openAllFilesAccessSettings(): EnvironmentActionResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return EnvironmentActionResult(
                ok = true,
                targetId = "all_files_access",
                action = "noop",
                message = "当前 Android 版本不需要 MANAGE_EXTERNAL_STORAGE 页面",
            )
        }

        val intent = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        runCatching { context.startActivity(intent) }.getOrElse {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }

        return EnvironmentActionResult(
            ok = true,
            targetId = "all_files_access",
            action = "open_settings",
            message = "已打开全部文件访问权限页面",
        )
    }

    fun openInstallUnknownAppsSettings(): EnvironmentActionResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return EnvironmentActionResult(
                ok = true,
                targetId = "install_unknown_apps",
                action = "noop",
                message = "当前 Android 版本不需要未知来源安装页",
            )
        }

        context.startActivity(
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )

        return EnvironmentActionResult(
            ok = true,
            targetId = "install_unknown_apps",
            action = "open_settings",
            message = "已打开允许安装未知应用页面",
        )
    }

    fun bootstrapScript(profile: String): String {
        val normalizedProfile = normalizeProfile(profile)
        return EnvironmentCatalog.termuxProfiles[normalizedProfile]
            ?: EnvironmentCatalog.termuxProfiles.getValue("core")
    }

    fun manualBootstrapScript(profile: String): String =
        termuxManualSetupScript(normalizeProfile(profile))

    suspend fun runTermuxCommand(
        command: String,
        workdir: String,
        timeoutSeconds: Int,
        background: Boolean,
        stdin: String? = null,
    ): TermuxRunResult = termuxBridge.runCommand(
        command = command,
        workdir = workdir.ifBlank { TermuxBridge.TERMUX_HOME },
        timeoutSeconds = timeoutSeconds,
        background = background,
        stdin = stdin,
    )

    @Suppress("UNREACHABLE_CODE")
    suspend fun inspectTermuxEnvironment(): TermuxEnvironmentStatus = withContext(Dispatchers.IO) {
        return@withContext inspectTermuxEnvironmentRefined()
        if (!termuxBridge.isInstalled()) {
            return@withContext TermuxEnvironmentStatus(
                installed = false,
                runCommandReachable = false,
                activated = false,
                shell = TermuxBridge.TERMUX_BASH,
                workdir = TermuxBridge.TERMUX_HOME,
                installedTools = emptyList(),
                missingTools = REQUIRED_TERMUX_TOOLS,
                nextStep = "点击安装 Termux，然后复制初始化命令到 Termux 运行。",
                message = "未检测到 Termux。",
            )
        }

        val probeCommand = buildString {
            append("printf 'TERMUX_OK\\n'; ")
            append("for tool in ${REQUIRED_TERMUX_TOOLS.joinToString(" ")}; do command -v \"${'$'}tool\" >/dev/null 2>&1 && printf 'TOOL:%s\\n' \"${'$'}tool\" || printf 'MISS:%s\\n' \"${'$'}tool\"; done")
        }
        val probe = termuxBridge.runCommand(
            command = probeCommand,
            workdir = TermuxBridge.TERMUX_HOME,
            timeoutSeconds = 20,
            background = true,
        )

        if (!probe.started || probe.timedOut || !probe.ok) {
            return@withContext TermuxEnvironmentStatus(
                installed = true,
                runCommandReachable = false,
                activated = false,
                shell = TermuxBridge.TERMUX_BASH,
                workdir = TermuxBridge.TERMUX_HOME,
                installedTools = emptyList(),
                missingTools = REQUIRED_TERMUX_TOOLS,
                nextStep = "把初始化命令粘贴到 Termux 运行；如果仍不可用，再给本 App 授予 Termux RUN_COMMAND 权限。",
                message = probe.message.ifBlank { "Termux 已安装，但 RUN_COMMAND 暂不可用。" },
            )
        }

        val installedTools = probe.stdout
            .lineSequence()
            .filter { it.startsWith("TOOL:") }
            .map { it.removePrefix("TOOL:").trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
        val missingTools = REQUIRED_TERMUX_TOOLS.filterNot { it in installedTools }

        TermuxEnvironmentStatus(
            installed = true,
            runCommandReachable = true,
            activated = missingTools.isEmpty(),
            shell = TermuxBridge.TERMUX_BASH,
            workdir = TermuxBridge.TERMUX_HOME,
            installedTools = installedTools,
            missingTools = missingTools,
            nextStep = if (missingTools.isEmpty()) {
                "Termux 已激活，AI 可以优先使用 run_termux_command 处理编程任务。"
            } else {
                "复制并运行 Termux 初始化命令，补齐缺失工具：${missingTools.joinToString(", ")}。"
            },
            message = if (missingTools.isEmpty()) "Termux 已激活。" else "Termux 可调用，但工具链未补齐。",
        )
    }

    @Suppress("UNREACHABLE_CODE")
    suspend fun setupTermuxCodingEnvironment(profile: String): TermuxCodingSetupResult = withContext(Dispatchers.IO) {
        return@withContext setupTermuxCodingEnvironmentRefined(profile)
        val normalizedProfile = normalizeProfile(profile.ifBlank { "java_npm" })
        val before = inspectTermuxEnvironment()
        val bootstrap = termuxManualSetupScript(normalizedProfile)

        if (!before.installed) {
            return@withContext TermuxCodingSetupResult(
                ok = false,
                profile = normalizedProfile,
                installed = false,
                runCommandReachable = false,
                activated = false,
                command = bootstrap,
                stdout = "",
                stderr = "",
                message = "Termux 未安装。请先安装 Termux，再运行此初始化流程。",
            )
        }

        if (!before.runCommandReachable) {
            return@withContext TermuxCodingSetupResult(
                ok = false,
                profile = normalizedProfile,
                installed = true,
                runCommandReachable = false,
                activated = false,
                command = bootstrap,
                stdout = "",
                stderr = "",
                message = "Termux 已安装，但 RUN_COMMAND 暂不可用。已生成可复制的 Termux 初始化命令，请粘贴到 Termux 里运行后再回来重试。",
            )
        }

        val setupCommand = buildString {
            appendLine("set -e")
            appendLine(bootstrap)
            appendLine("printf '\\nLINODX_ENV_CHECK\\n'")
            append("for tool in ${REQUIRED_TERMUX_TOOLS.joinToString(" ")}; do ")
            append("command -v \"${'$'}tool\" >/dev/null 2>&1 && printf 'TOOL:%s\\n' \"${'$'}tool\" || printf 'MISS:%s\\n' \"${'$'}tool\"; ")
            appendLine("done")
        }

        val runResult = termuxBridge.runCommand(
            command = setupCommand,
            workdir = TermuxBridge.TERMUX_HOME,
            timeoutSeconds = 600,
            background = false,
        )
        val after = inspectTermuxEnvironment()

        TermuxCodingSetupResult(
            ok = runResult.ok && after.activated,
            profile = normalizedProfile,
            installed = true,
            runCommandReachable = after.runCommandReachable,
            activated = after.activated,
            command = setupCommand,
            stdout = runResult.stdout,
            stderr = runResult.stderr,
            message = if (after.activated) {
                "Termux Java/npm 编程环境已就绪。"
            } else {
                "Termux 初始化已执行，但工具链仍缺失：${after.missingTools.joinToString(", ")}。"
            },
        )
    }

    @Suppress("UNREACHABLE_CODE")
    suspend fun unpackApk(
        apkPath: String,
        outputDir: String?,
        mode: String,
        force: Boolean,
    ): ApkUnpackResult = withContext(Dispatchers.IO) {
        return@withContext unpackApkRefined(
            apkPath = apkPath,
            outputDir = outputDir,
            mode = mode,
            force = force,
        )
        val normalizedApkPath = apkPath.trim()
        require(normalizedApkPath.isNotBlank()) { "apk_path cannot be empty" }

        if (!termuxBridge.isInstalled()) {
            return@withContext ApkUnpackResult(
                ok = false,
                apkPath = normalizedApkPath,
                outputDir = outputDir.orEmpty(),
                command = "",
                stdout = "",
                stderr = "",
                message = "Termux 未安装。请先安装并激活 Termux，然后再解包 APK。",
                usedTools = emptyList(),
                missingTools = APK_REQUIRED_TOOLS,
            )
        }

        val safeBaseName = normalizedApkPath
            .substringAfterLast('/')
            .substringBeforeLast('.', missingDelimiterValue = normalizedApkPath.substringAfterLast('/'))
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .ifBlank { "apk" }
        val requestedOutputDir = outputDir
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "/sdcard/Download/Linodx/apk-unpack/${safeBaseName}-${System.currentTimeMillis()}"
        val fallbackOutputDir = "${TermuxBridge.TERMUX_HOME}/.linodx/apk-unpack/${safeBaseName}-${System.currentTimeMillis()}"
        val requestedMode = mode.trim().lowercase().ifBlank { "full" }

        val command = buildApkUnpackCommand(
            apkPath = normalizedApkPath,
            outputDir = requestedOutputDir,
            fallbackOutputDir = fallbackOutputDir,
            mode = requestedMode,
            force = force,
        )
        val result = termuxBridge.runCommand(
            command = command,
            workdir = TermuxBridge.TERMUX_HOME,
            timeoutSeconds = 900,
            background = false,
        )
        val usedTools = APK_OPTIONAL_TOOLS.filter { tool ->
            finalToolAvailable(result.stdout, tool)
        }
        val missingTools = APK_REQUIRED_TOOLS.filterNot { tool ->
            finalToolAvailable(result.stdout, tool)
        }
        val actualOutputDir = extractOutputDir(result.stdout) ?: requestedOutputDir
        val usedOutputFallback = result.stdout.contains("LINODX_OUTPUT_FALLBACK=")
        val unpacked = result.exitCode == 0 && (
            result.stdout.contains("LINODX_APK_UNPACK_DONE") ||
                result.stdout.contains("apktool/AndroidManifest.xml") ||
                result.stdout.contains("jadx/resources/AndroidManifest.xml") ||
                result.stdout.contains("unzip/AndroidManifest.xml") ||
                result.stdout.contains("apktool/") ||
                result.stdout.contains("unzip/")
            )

        ApkUnpackResult(
            ok = result.ok && unpacked,
            apkPath = normalizedApkPath,
            outputDir = actualOutputDir,
            command = command,
            stdout = result.stdout,
            stderr = result.stderr,
            message = when {
                !result.started -> result.message.ifBlank { "Termux 命令没有启动。" }
                result.timedOut -> "APK 解包超时。可能已有部分日志：$actualOutputDir"
                result.exitCode != 0 -> "APK 解包命令退出码 ${result.exitCode}。请查看输出目录日志：$actualOutputDir"
                !unpacked -> "APK 解包命令已运行，但没有找到可用产物。请查看日志：$actualOutputDir"
                missingTools.contains("apktool") -> "APK 基础解包完成，但 apktool 缺失，只有 unzip/aapt 级产物。输出：$actualOutputDir"
                usedOutputFallback -> "APK 解包完成。Termux 暂时不能写入下载目录，已自动回退到 Termux 私有输出：$actualOutputDir"
                else -> "APK 解包完成。输出目录：$actualOutputDir"
            },
            usedTools = usedTools,
            missingTools = missingTools,
        )
    }

    suspend fun inspectApkProject(projectDir: String): ApkProjectCommandResult = withContext(Dispatchers.IO) {
        val normalizedProjectDir = projectDir.trim()
        require(normalizedProjectDir.isNotBlank()) { "project_dir cannot be empty" }
        val command = buildInspectApkProjectCommand(normalizedProjectDir)
        val result = termuxBridge.runCommand(
            command = command,
            workdir = TermuxBridge.TERMUX_HOME,
            timeoutSeconds = 90,
            background = true,
        )
        ApkProjectCommandResult(
            ok = result.ok && result.exitCode == 0,
            projectDir = normalizedProjectDir,
            command = command,
            stdout = result.stdout,
            stderr = result.stderr,
            message = if (result.ok && result.exitCode == 0) {
                "APK 工程检查完成。"
            } else {
                result.message.ifBlank { "APK 工程检查失败。" }
            },
        )
    }

    suspend fun searchApkProject(
        projectDir: String,
        query: String,
        maxResults: Int,
    ): ApkProjectCommandResult = withContext(Dispatchers.IO) {
        val normalizedProjectDir = projectDir.trim()
        val normalizedQuery = query.trim()
        require(normalizedProjectDir.isNotBlank()) { "project_dir cannot be empty" }
        require(normalizedQuery.isNotBlank()) { "query cannot be empty" }
        val command = buildSearchApkProjectCommand(
            projectDir = normalizedProjectDir,
            query = normalizedQuery,
            maxResults = maxResults.coerceIn(1, 300),
        )
        val result = termuxBridge.runCommand(
            command = command,
            workdir = TermuxBridge.TERMUX_HOME,
            timeoutSeconds = 120,
            background = true,
        )
        ApkProjectCommandResult(
            ok = result.ok && result.exitCode == 0,
            projectDir = normalizedProjectDir,
            command = command,
            stdout = result.stdout,
            stderr = result.stderr,
            message = if (result.ok && result.exitCode == 0) {
                "APK 工程搜索完成。"
            } else {
                result.message.ifBlank { "APK 工程搜索失败。" }
            },
        )
    }

    suspend fun readApkProjectFile(
        projectDir: String,
        relativePath: String,
        maxChars: Int,
    ): ApkProjectCommandResult = withContext(Dispatchers.IO) {
        val normalizedProjectDir = projectDir.trim()
        val normalizedPath = relativePath.trim()
        require(normalizedProjectDir.isNotBlank()) { "project_dir cannot be empty" }
        require(normalizedPath.isNotBlank()) { "path cannot be empty" }
        val command = buildReadApkProjectFileCommand(
            projectDir = normalizedProjectDir,
            relativePath = normalizedPath,
            maxChars = maxChars.coerceIn(500, 120_000),
        )
        val result = termuxBridge.runCommand(
            command = command,
            workdir = TermuxBridge.TERMUX_HOME,
            timeoutSeconds = 90,
            background = true,
        )
        ApkProjectCommandResult(
            ok = result.ok && result.exitCode == 0,
            projectDir = normalizedProjectDir,
            command = command,
            stdout = result.stdout,
            stderr = result.stderr,
            message = if (result.ok && result.exitCode == 0) {
                "APK 工程文件读取完成。"
            } else {
                result.message.ifBlank { "APK 工程文件读取失败。" }
            },
        )
    }

    suspend fun patchApkProjectFile(
        projectDir: String,
        relativePath: String,
        oldText: String,
        newText: String,
        replaceAll: Boolean,
        expectedReplacements: Int?,
    ): ApkProjectCommandResult = withContext(Dispatchers.IO) {
        val normalizedProjectDir = projectDir.trim()
        val normalizedPath = relativePath.trim()
        require(normalizedProjectDir.isNotBlank()) { "project_dir cannot be empty" }
        require(normalizedPath.isNotBlank()) { "path cannot be empty" }
        require(oldText.isNotEmpty()) { "old_text cannot be empty" }
        val command = buildPatchApkProjectFileCommand(
            projectDir = normalizedProjectDir,
            relativePath = normalizedPath,
            oldText = oldText,
            newText = newText,
            replaceAll = replaceAll,
            expectedReplacements = expectedReplacements,
        )
        val result = termuxBridge.runCommand(
            command = command,
            workdir = TermuxBridge.TERMUX_HOME,
            timeoutSeconds = 120,
            background = true,
        )
        ApkProjectCommandResult(
            ok = result.ok && result.exitCode == 0 && result.stdout.contains("LINODX_APK_PATCH_DONE"),
            projectDir = normalizedProjectDir,
            command = command,
            stdout = result.stdout,
            stderr = result.stderr,
            message = if (result.ok && result.exitCode == 0 && result.stdout.contains("LINODX_APK_PATCH_DONE")) {
                "APK 工程文件已修改。"
            } else {
                result.message.ifBlank { "APK 工程文件修改失败。" }
            },
        )
    }

    @Suppress("UNREACHABLE_CODE")
    suspend fun rebuildSignApk(
        projectDir: String,
        outputName: String?,
        install: Boolean,
    ): ApkProjectCommandResult = withContext(Dispatchers.IO) {
        return@withContext rebuildSignApkRefined(
            projectDir = projectDir,
            outputName = outputName,
            install = install,
        )
        val normalizedProjectDir = projectDir.trim()
        require(normalizedProjectDir.isNotBlank()) { "project_dir cannot be empty" }
        val command = buildRebuildSignApkCommand(
            projectDir = normalizedProjectDir,
            outputName = outputName.orEmpty().trim(),
            install = install,
        )
        val result = termuxBridge.runCommand(
            command = command,
            workdir = TermuxBridge.TERMUX_HOME,
            timeoutSeconds = 900,
            background = false,
        )
        val outputApk = result.stdout.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith("SIGNED_APK=") }
            ?.removePrefix("SIGNED_APK=")
            ?.takeIf { it.isNotBlank() }
        ApkProjectCommandResult(
            ok = result.ok && result.exitCode == 0 && outputApk != null,
            projectDir = normalizedProjectDir,
            command = command,
            stdout = result.stdout,
            stderr = result.stderr,
            message = if (result.ok && result.exitCode == 0 && outputApk != null) {
                "APK 已重新打包并签名。"
            } else {
                result.message.ifBlank { "APK 重新打包签名失败。" }
            },
            outputApk = outputApk,
        )
    }

    private fun normalizeProfile(profile: String): String {
        val normalized = profile.trim().lowercase().replace("-", "_")
        return when (normalized) {
            "js", "javascript", "nodejs", "npm" -> "npm"
            "java", "jdk", "gradle" -> "java"
            "java_npm", "javanpm", "node_java", "fullstack" -> "java_npm"
            "linux", "debian", "ubuntu", "proot" -> "linux"
            else -> normalized.ifBlank { "core" }
        }
    }

    private suspend fun inspectTermuxEnvironmentRefined(): TermuxEnvironmentStatus {
        if (!termuxBridge.isInstalled()) {
            return TermuxEnvironmentStatus(
                installed = false,
                runCommandReachable = false,
                activated = false,
                shell = TermuxBridge.TERMUX_BASH,
                workdir = TermuxBridge.TERMUX_HOME,
                installedTools = emptyList(),
                missingTools = BASE_TERMUX_TOOLS,
                apkReady = false,
                installedApkTools = emptyList(),
                missingApkTools = APK_RUNTIME_REQUIRED_TOOLS,
                nextStep = "Termux 未安装，请先安装并初始化。",
                message = "未检测到 Termux。",
            )
        }

        val baselineProbe = probeTermuxTools(BASE_TERMUX_TOOLS, timeoutSeconds = 20)
        if (!baselineProbe.started || baselineProbe.timedOut || !baselineProbe.ok) {
            return TermuxEnvironmentStatus(
                installed = true,
                runCommandReachable = false,
                activated = false,
                shell = TermuxBridge.TERMUX_BASH,
                workdir = TermuxBridge.TERMUX_HOME,
                installedTools = emptyList(),
                missingTools = BASE_TERMUX_TOOLS,
                apkReady = false,
                installedApkTools = emptyList(),
                missingApkTools = APK_RUNTIME_REQUIRED_TOOLS,
                nextStep = "Termux 已安装，但 RUN_COMMAND 还不可用，请先完成授权和 allow-external-apps 配置。",
                message = baselineProbe.message.ifBlank { "Termux 已安装，但 RUN_COMMAND 暂不可用。" },
            )
        }

        val apkProbe = probeTermuxTools(APK_RUNTIME_REQUIRED_TOOLS, timeoutSeconds = 25)
        val activated = baselineProbe.missingTools.isEmpty()
        val apkReady = apkProbe.missingTools.isEmpty()

        return TermuxEnvironmentStatus(
            installed = true,
            runCommandReachable = true,
            activated = activated,
            shell = TermuxBridge.TERMUX_BASH,
            workdir = TermuxBridge.TERMUX_HOME,
            installedTools = baselineProbe.installedTools,
            missingTools = baselineProbe.missingTools,
            apkReady = apkReady,
            installedApkTools = apkProbe.installedTools,
            missingApkTools = apkProbe.missingTools,
            nextStep = when {
                !activated -> "基础 Termux 工具还没补齐，请先补齐基础工具。"
                !apkReady -> "APK 工具链还没补齐，Linodx 会优先自动补齐它。"
                else -> "Termux 和 APK 工具链都已就绪，可以直接继续解包、修改、重打包和签名。"
            },
            message = when {
                activated && apkReady -> "Termux 可用，APK 工具链已就绪。"
                activated -> "Termux 可用，但 APK 工具链还缺：${apkProbe.missingTools.joinToString(", ")}"
                else -> "Termux 可调用，但基础工具链还未补齐。"
            },
        )
    }

    private suspend fun setupTermuxCodingEnvironmentRefined(profile: String): TermuxCodingSetupResult {
        val normalizedProfile = normalizeProfile(profile.ifBlank { "java_npm" })
        val before = inspectTermuxEnvironmentRefined()
        val bootstrap = termuxManualSetupScript(normalizedProfile)

        if (!before.installed) {
            return TermuxCodingSetupResult(
                ok = false,
                profile = normalizedProfile,
                installed = false,
                runCommandReachable = false,
                activated = false,
                command = bootstrap,
                stdout = "",
                stderr = "",
                message = "Termux 未安装，请先安装后再初始化。",
            )
        }

        if (!before.runCommandReachable) {
            return TermuxCodingSetupResult(
                ok = false,
                profile = normalizedProfile,
                installed = true,
                runCommandReachable = false,
                activated = false,
                command = bootstrap,
                stdout = "",
                stderr = "",
                message = "Termux 已安装，但 RUN_COMMAND 还不可用，暂时不能自动初始化。",
            )
        }

        val setupCommand = buildString {
            appendLine("set -e")
            appendLine(bootstrap)
            appendLine("printf '\\nLINODX_ENV_CHECK\\n'")
            append("for tool in ${requiredToolsForProfile(normalizedProfile).joinToString(" ")}; do ")
            append("command -v \"${'$'}tool\" >/dev/null 2>&1 && printf 'TOOL:%s\\n' \"${'$'}tool\" || printf 'MISS:%s\\n' \"${'$'}tool\"; ")
            appendLine("done")
        }

        val runResult = termuxBridge.runCommand(
            command = setupCommand,
            workdir = TermuxBridge.TERMUX_HOME,
            timeoutSeconds = 600,
            background = false,
        )
        val afterProbe = probeTermuxTools(requiredToolsForProfile(normalizedProfile), timeoutSeconds = 30)
        val activated = afterProbe.started && afterProbe.ok && !afterProbe.timedOut && afterProbe.missingTools.isEmpty()

        return TermuxCodingSetupResult(
            ok = runResult.ok && activated,
            profile = normalizedProfile,
            installed = true,
            runCommandReachable = afterProbe.started && afterProbe.ok && !afterProbe.timedOut,
            activated = activated,
            command = setupCommand,
            stdout = runResult.stdout,
            stderr = runResult.stderr,
            message = if (activated) {
                "Termux ${normalizedProfile} 工具链已就绪。"
            } else {
                "Termux 初始化已执行，但 ${normalizedProfile} 仍缺：${afterProbe.missingTools.joinToString(", ")}"
            },
        )
    }

    private suspend fun unpackApkRefined(
        apkPath: String,
        outputDir: String?,
        mode: String,
        force: Boolean,
    ): ApkUnpackResult {
        val normalizedApkPath = apkPath.trim()
        require(normalizedApkPath.isNotBlank()) { "apk_path cannot be empty" }

        val status = inspectTermuxEnvironmentRefined()
        if (!status.installed) {
            return ApkUnpackResult(
                ok = false,
                apkPath = normalizedApkPath,
                outputDir = outputDir.orEmpty(),
                command = "",
                stdout = "",
                stderr = "",
                message = "Termux 未安装，请先安装并激活后再解包 APK。",
                usedTools = emptyList(),
                missingTools = APK_UNPACK_REQUIRED_TOOLS,
            )
        }
        if (!status.runCommandReachable) {
            return ApkUnpackResult(
                ok = false,
                apkPath = normalizedApkPath,
                outputDir = outputDir.orEmpty(),
                command = "",
                stdout = "",
                stderr = "",
                message = "Termux 已安装，但 RUN_COMMAND 不可用，暂时无法自动解包。",
                usedTools = emptyList(),
                missingTools = APK_UNPACK_REQUIRED_TOOLS,
            )
        }
        if (status.missingApkTools.any { it in APK_UNPACK_REQUIRED_TOOLS }) {
            setupTermuxCodingEnvironmentRefined("apk")
        }

        val refreshedStatus = inspectTermuxEnvironmentRefined()
        if (refreshedStatus.missingApkTools.any { it in APK_UNPACK_REQUIRED_TOOLS }) {
            return ApkUnpackResult(
                ok = false,
                apkPath = normalizedApkPath,
                outputDir = outputDir.orEmpty(),
                command = "",
                stdout = "",
                stderr = "",
                message = "APK 工具链仍未就绪：${refreshedStatus.missingApkTools.joinToString(", ")}",
                usedTools = refreshedStatus.installedApkTools,
                missingTools = refreshedStatus.missingApkTools,
            )
        }

        val safeBaseName = normalizedApkPath
            .substringAfterLast('/')
            .substringBeforeLast('.', missingDelimiterValue = normalizedApkPath.substringAfterLast('/'))
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .ifBlank { "apk" }
        val requestedOutputDir = outputDir
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "/sdcard/Download/Linodx/apk-unpack/${safeBaseName}-${System.currentTimeMillis()}"
        val fallbackOutputDir = "${TermuxBridge.TERMUX_HOME}/.linodx/apk-unpack/${safeBaseName}-${System.currentTimeMillis()}"
        val requestedMode = mode.trim().lowercase().ifBlank { "full" }

        val command = buildApkUnpackCommand(
            apkPath = normalizedApkPath,
            outputDir = requestedOutputDir,
            fallbackOutputDir = fallbackOutputDir,
            mode = requestedMode,
            force = force,
        )
        val result = termuxBridge.runCommand(
            command = command,
            workdir = TermuxBridge.TERMUX_HOME,
            timeoutSeconds = 900,
            background = false,
        )
        val usedTools = APK_OPTIONAL_TOOLS.filter { tool -> finalToolAvailable(result.stdout, tool) }
        val missingTools = APK_UNPACK_REQUIRED_TOOLS.filterNot { tool -> finalToolAvailable(result.stdout, tool) }
        val actualOutputDir = extractOutputDir(result.stdout) ?: requestedOutputDir
        val usedOutputFallback = result.stdout.contains("LINODX_OUTPUT_FALLBACK=")
        val unpacked = result.exitCode == 0 && (
            result.stdout.contains("LINODX_APK_UNPACK_DONE") ||
                result.stdout.contains("apktool/AndroidManifest.xml") ||
                result.stdout.contains("jadx/resources/AndroidManifest.xml") ||
                result.stdout.contains("unzip/AndroidManifest.xml") ||
                result.stdout.contains("apktool/") ||
                result.stdout.contains("unzip/")
            )

        return ApkUnpackResult(
            ok = result.ok && unpacked,
            apkPath = normalizedApkPath,
            outputDir = actualOutputDir,
            command = command,
            stdout = result.stdout,
            stderr = result.stderr,
            message = when {
                !result.started -> result.message.ifBlank { "Termux 命令没有启动。" }
                result.timedOut -> "APK 解包超时。可查看输出目录：$actualOutputDir"
                result.exitCode != 0 -> "APK 解包命令退出码 ${result.exitCode}。请查看输出目录日志：$actualOutputDir"
                !unpacked -> "APK 解包命令已运行，但没有找到可用产物。请查看日志：$actualOutputDir"
                missingTools.contains("apktool") -> "APK 基础解包完成，但 apktool 缺失，只产出了 unzip/aapt 级结果。输出：$actualOutputDir"
                usedOutputFallback -> "APK 解包完成。下载目录暂不可写，已回退到 Termux 私有输出：$actualOutputDir"
                else -> "APK 解包完成。输出目录：$actualOutputDir"
            },
            usedTools = usedTools,
            missingTools = missingTools,
        )
    }

    private suspend fun rebuildSignApkRefined(
        projectDir: String,
        outputName: String?,
        install: Boolean,
    ): ApkProjectCommandResult {
        val normalizedProjectDir = projectDir.trim()
        require(normalizedProjectDir.isNotBlank()) { "project_dir cannot be empty" }

        val status = inspectTermuxEnvironmentRefined()
        if (!status.installed) {
            return ApkProjectCommandResult(
                ok = false,
                projectDir = normalizedProjectDir,
                command = "",
                stdout = "",
                stderr = "",
                message = "Termux 未安装，无法重打包签名。",
            )
        }
        if (!status.runCommandReachable) {
            return ApkProjectCommandResult(
                ok = false,
                projectDir = normalizedProjectDir,
                command = "",
                stdout = "",
                stderr = "",
                message = "Termux RUN_COMMAND 不可用，无法重打包签名。",
            )
        }
        if (status.missingApkTools.any { it in APK_REBUILD_REQUIRED_TOOLS }) {
            setupTermuxCodingEnvironmentRefined("apk")
        }

        val command = buildRebuildSignApkCommand(
            projectDir = normalizedProjectDir,
            outputName = outputName.orEmpty().trim(),
            install = install,
        )
        val result = termuxBridge.runCommand(
            command = command,
            workdir = TermuxBridge.TERMUX_HOME,
            timeoutSeconds = 900,
            background = false,
        )
        val outputApk = result.stdout.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith("SIGNED_APK=") }
            ?.removePrefix("SIGNED_APK=")
            ?.takeIf { it.isNotBlank() }
        return ApkProjectCommandResult(
            ok = result.ok && result.exitCode == 0 && outputApk != null,
            projectDir = normalizedProjectDir,
            command = command,
            stdout = result.stdout,
            stderr = result.stderr,
            message = if (result.ok && result.exitCode == 0 && outputApk != null) {
                "APK 已重新打包并签名。"
            } else {
                result.message.ifBlank { "APK 重新打包签名失败。" }
            },
            outputApk = outputApk,
        )
    }

    private fun termuxManualSetupScript(profile: String): String = buildString {
        appendLine("mkdir -p ~/.termux")
        appendLine("grep -q '^allow-external-apps=true' ~/.termux/termux.properties 2>/dev/null || echo 'allow-external-apps=true' >> ~/.termux/termux.properties")
        appendLine("termux-reload-settings 2>/dev/null || true")
        appendLine(bootstrapScript(profile))
    }.trim()

    private fun buildApkUnpackCommand(
        apkPath: String,
        outputDir: String,
        fallbackOutputDir: String,
        mode: String,
        force: Boolean,
    ): String = buildString {
        appendLine("set -u")
        appendLine("export PREFIX=\${PREFIX:-${TermuxBridge.TERMUX_HOME.substringBeforeLast("/home")}/usr}")
        appendLine("export PATH=\"\$PREFIX/bin:\$PATH\"")
        appendLine("export DEBIAN_FRONTEND=noninteractive")
        appendLine("export APK=${shellQuote(apkPath)}")
        appendLine("export REQUESTED_OUT=${shellQuote(outputDir)}")
        appendLine("export FALLBACK_OUT=${shellQuote(fallbackOutputDir)}")
        appendLine("export MODE=${shellQuote(mode)}")
        appendLine("OUT=\"\$REQUESTED_OUT\"")
        appendLine("if ! mkdir -p \"\$OUT\" 2>/dev/null; then")
        appendLine("  printf 'LINODX_OUTPUT_FALLBACK=%s\\n' \"\$FALLBACK_OUT\"")
        appendLine("  OUT=\"\$FALLBACK_OUT\"")
        appendLine("  if ! mkdir -p \"\$OUT\"; then printf 'LINODX_ERROR: cannot create output dir: %s\\n' \"\$OUT\" >&2; exit 3; fi")
        appendLine("fi")
        appendLine("export OUT")
        appendLine("printf 'LINODX_APK_UNPACK_START\\n'")
        appendLine("printf 'APK=%s\\nOUT=%s\\nMODE=%s\\n' \"\$APK\" \"\$OUT\" \"\$MODE\"")
        appendLine("if [ ! -f \"\$APK\" ]; then printf 'LINODX_ERROR: APK not found: %s\\n' \"\$APK\" >&2; exit 2; fi")
        appendLine("for tool in ${APK_OPTIONAL_TOOLS.joinToString(" ")}; do command -v \"\$tool\" >/dev/null 2>&1 && printf 'TOOL:%s\\n' \"\$tool\" || printf 'MISS:%s\\n' \"\$tool\"; done")
        appendLine("if ! command -v unzip >/dev/null 2>&1 || ! command -v apktool >/dev/null 2>&1; then")
        appendLine("  if command -v apt >/dev/null 2>&1; then")
        appendLine("    printf 'LINODX_APK_TOOLCHAIN_INSTALL\\n'")
        appendLine("    apt -o Dpkg::Options::=--force-confold update || true")
        appendLine("    apt -o Dpkg::Options::=--force-confold install -y unzip aapt aapt2 apksigner android-tools file openjdk-21 ripgrep wget jadx 2>&1 || true")
        appendLine("  fi")
        appendLine("fi")
        appendLine("if ! command -v apktool >/dev/null 2>&1 && command -v wget >/dev/null 2>&1 && command -v java >/dev/null 2>&1; then")
        appendLine("  printf 'LINODX_APKTOOL_JAR_INSTALL\\n'")
        appendLine("  wget -O \"\$PREFIX/bin/apktool.jar\" \"https://github.com/iBotPeaches/Apktool/releases/download/v3.0.1/apktool_3.0.1.jar\" 2>&1 && printf '%s\\n' '#!/data/data/com.termux/files/usr/bin/sh' 'exec /data/data/com.termux/files/usr/bin/java -jar /data/data/com.termux/files/usr/bin/apktool.jar \"\$@\"' > \"\$PREFIX/bin/apktool\" && chmod 700 \"\$PREFIX/bin/apktool\" \"\$PREFIX/bin/apktool.jar\" || true")
        appendLine("fi")
        appendLine("for tool in ${APK_OPTIONAL_TOOLS.joinToString(" ")}; do command -v \"\$tool\" >/dev/null 2>&1 && printf 'TOOL:%s\\n' \"\$tool\" || printf 'MISS:%s\\n' \"\$tool\"; done")
        appendLine("file \"\$APK\" > \"\$OUT/file.txt\" 2>&1 || true")
        appendLine("unzip -l \"\$APK\" > \"\$OUT/unzip-list.txt\" 2>&1 || true")
        appendLine("mkdir -p \"\$OUT/unzip\"")
        appendLine("unzip -oq \"\$APK\" -d \"\$OUT/unzip\" > \"\$OUT/unzip-extract.log\" 2>&1")
        appendLine("UNZIP_STATUS=\$?")
        appendLine("printf 'UNZIP_STATUS=%s\\n' \"\$UNZIP_STATUS\"")
        appendLine("if command -v aapt2 >/dev/null 2>&1; then aapt2 dump badging \"\$APK\" > \"\$OUT/badging.txt\" 2>&1 || true; fi")
        appendLine("if command -v aapt >/dev/null 2>&1; then aapt dump badging \"\$APK\" > \"\$OUT/badging.txt\" 2>&1 || true; fi")
        appendLine("if command -v apktool >/dev/null 2>&1; then")
        append("  apktool d ")
        if (force) {
            append("-f ")
        }
        appendLine("\"\$APK\" -o \"\$OUT/apktool\" > \"\$OUT/apktool.log\" 2>&1 || true")
        appendLine("fi")
        appendLine("if command -v jadx >/dev/null 2>&1 && [ \"\$MODE\" != \"resources\" ]; then jadx -d \"\$OUT/jadx\" \"\$APK\" > \"\$OUT/jadx.log\" 2>&1 || true; fi")
        appendLine("find \"\$OUT\" -maxdepth 3 -type f | sed \"s#^\$OUT/##\" | sort | head -300 > \"\$OUT/linodx-files.txt\" 2>/dev/null || true")
        appendLine("UNPACK_OK=0")
        appendLine("[ -f \"\$OUT/apktool/AndroidManifest.xml\" ] && UNPACK_OK=1")
        appendLine("[ -d \"\$OUT/apktool/res\" ] && UNPACK_OK=1")
        appendLine("[ -f \"\$OUT/jadx/resources/AndroidManifest.xml\" ] && UNPACK_OK=1")
        appendLine("[ -f \"\$OUT/unzip/AndroidManifest.xml\" ] && UNPACK_OK=1")
        appendLine("[ -d \"\$OUT/unzip/res\" ] && UNPACK_OK=1")
        appendLine("if [ \"\$UNPACK_OK\" != \"1\" ]; then")
        appendLine("  printf 'LINODX_ERROR: no readable unpack output created\\n' >&2")
        appendLine("  printf 'FILES:\\n'")
        appendLine("  cat \"\$OUT/linodx-files.txt\" 2>/dev/null || true")
        appendLine("  exit 4")
        appendLine("fi")
        appendLine("printf 'LINODX_APK_UNPACK_DONE\\n'")
        appendLine("printf 'OUTPUT_DIR=%s\\n' \"\$OUT\"")
        appendLine("printf 'FILES:\\n'")
        appendLine("cat \"\$OUT/linodx-files.txt\" 2>/dev/null || true")
    }.trim()

    private fun buildInspectApkProjectCommand(projectDir: String): String = buildString {
        appendLine("set -u")
        appendLine("export PROJECT_DIR=${shellQuote(projectDir)}")
        appendLine("if [ ! -d \"\$PROJECT_DIR\" ]; then printf 'LINODX_ERROR: project dir not found: %s\\n' \"\$PROJECT_DIR\" >&2; exit 2; fi")
        appendLine("printf 'LINODX_APK_PROJECT_INSPECT\\n'")
        appendLine("printf 'PROJECT_DIR=%s\\n' \"\$PROJECT_DIR\"")
        appendLine("for p in apktool apktool/AndroidManifest.xml apktool/res apktool/assets apktool/smali apktool/smali_classes2 jadx jadx/resources jadx/sources unzip unzip/AndroidManifest.xml badging.txt linodx-files.txt; do")
        appendLine("  if [ -e \"\$PROJECT_DIR/\$p\" ]; then printf 'EXISTS:%s\\n' \"\$p\"; else printf 'MISS:%s\\n' \"\$p\"; fi")
        appendLine("done")
        appendLine("printf 'COUNTS\\n'")
        appendLine("printf 'xml=%s\\n' \"\$(find \"\$PROJECT_DIR\" -type f -name '*.xml' 2>/dev/null | wc -l)\"")
        appendLine("printf 'smali=%s\\n' \"\$(find \"\$PROJECT_DIR\" -type f -name '*.smali' 2>/dev/null | wc -l)\"")
        appendLine("printf 'java=%s\\n' \"\$(find \"\$PROJECT_DIR\" -type f -name '*.java' 2>/dev/null | wc -l)\"")
        appendLine("printf 'kt=%s\\n' \"\$(find \"\$PROJECT_DIR\" -type f -name '*.kt' 2>/dev/null | wc -l)\"")
        appendLine("printf 'png=%s\\n' \"\$(find \"\$PROJECT_DIR\" -type f -name '*.png' 2>/dev/null | wc -l)\"")
        appendLine("printf 'BADGING\\n'")
        appendLine("sed -n '1,80p' \"\$PROJECT_DIR/badging.txt\" 2>/dev/null || true")
        appendLine("printf 'TOP_FILES\\n'")
        appendLine("find \"\$PROJECT_DIR\" -maxdepth 3 -type f 2>/dev/null | sed \"s#^\$PROJECT_DIR/##\" | sort | head -160")
    }.trim()

    private fun buildSearchApkProjectCommand(
        projectDir: String,
        query: String,
        maxResults: Int,
    ): String = buildString {
        appendLine("set -u")
        appendLine("export PROJECT_DIR=${shellQuote(projectDir)}")
        appendLine("export QUERY=${shellQuote(query)}")
        appendLine("export MAX_RESULTS=${maxResults.coerceIn(1, 300)}")
        appendLine("if [ ! -d \"\$PROJECT_DIR\" ]; then printf 'LINODX_ERROR: project dir not found: %s\\n' \"\$PROJECT_DIR\" >&2; exit 2; fi")
        appendLine("printf 'LINODX_APK_PROJECT_SEARCH\\n'")
        appendLine("printf 'PROJECT_DIR=%s\\nQUERY=%s\\n' \"\$PROJECT_DIR\" \"\$QUERY\"")
        appendLine("TARGETS=\"\"")
        appendLine("for d in apktool jadx unzip; do [ -d \"\$PROJECT_DIR/\$d\" ] && TARGETS=\"\$TARGETS \\\"\$PROJECT_DIR/\$d\\\"\"; done")
        appendLine("if [ -z \"\$TARGETS\" ]; then TARGETS=\"\\\"\$PROJECT_DIR\\\"\"; fi")
        appendLine("if command -v rg >/dev/null 2>&1; then")
        appendLine("  eval \"rg -n --hidden --no-heading --color never --glob '!*.png' --glob '!*.jpg' --glob '!*.webp' --glob '!*.dex' --glob '!*.so' -- \\\"\\\$QUERY\\\" \$TARGETS\" 2>/dev/null | head -\"\$MAX_RESULTS\"")
        appendLine("else")
        appendLine("  eval \"grep -RIn --binary-files=without-match -- \\\"\\\$QUERY\\\" \$TARGETS\" 2>/dev/null | head -\"\$MAX_RESULTS\"")
        appendLine("fi")
        appendLine("printf 'LINODX_APK_PROJECT_SEARCH_DONE\\n'")
    }.trim()

    private fun buildReadApkProjectFileCommand(
        projectDir: String,
        relativePath: String,
        maxChars: Int,
    ): String = buildString {
        appendLine("set -u")
        appendLine("export PROJECT_DIR=${shellQuote(projectDir)}")
        appendLine("export REL_PATH=${shellQuote(relativePath)}")
        appendLine("export MAX_CHARS=${maxChars.coerceIn(500, 120_000)}")
        appendLine("if ! command -v python >/dev/null 2>&1; then printf 'LINODX_ERROR: python missing\\n' >&2; exit 5; fi")
        appendLine("python - <<'PY'")
        appendLine("import os, pathlib, sys")
        appendLine("base = pathlib.Path(os.environ['PROJECT_DIR']).resolve()")
        appendLine("rel = os.environ['REL_PATH'].replace('\\\\', '/')")
        appendLine("target = (base / rel).resolve()")
        appendLine("if not str(target).startswith(str(base) + os.sep):")
        appendLine("    print('LINODX_ERROR: path escapes project', file=sys.stderr); sys.exit(3)")
        appendLine("if not target.is_file():")
        appendLine("    print(f'LINODX_ERROR: file not found: {rel}', file=sys.stderr); sys.exit(2)")
        appendLine("max_chars = int(os.environ.get('MAX_CHARS', '40000'))")
        appendLine("text = target.read_text(encoding='utf-8', errors='replace')")
        appendLine("print('LINODX_APK_FILE_BEGIN')")
        appendLine("print(f'FILE={rel}')")
        appendLine("print(f'BYTES={target.stat().st_size}')")
        appendLine("print(text[:max_chars])")
        appendLine("if len(text) > max_chars:")
        appendLine("    print('\\n... output truncated ...')")
        appendLine("print('LINODX_APK_FILE_END')")
        appendLine("PY")
    }.trim()

    private fun buildPatchApkProjectFileCommand(
        projectDir: String,
        relativePath: String,
        oldText: String,
        newText: String,
        replaceAll: Boolean,
        expectedReplacements: Int?,
    ): String = buildString {
        appendLine("set -u")
        appendLine("export PROJECT_DIR=${shellQuote(projectDir)}")
        appendLine("export REL_PATH=${shellQuote(relativePath)}")
        appendLine("export OLD_TEXT=${shellQuote(oldText)}")
        appendLine("export NEW_TEXT=${shellQuote(newText)}")
        appendLine("export REPLACE_ALL=${if (replaceAll) "1" else "0"}")
        appendLine("export EXPECTED_REPLACEMENTS=${expectedReplacements?.toString() ?: ""}")
        appendLine("if ! command -v python >/dev/null 2>&1; then printf 'LINODX_ERROR: python missing\\n' >&2; exit 5; fi")
        appendLine("python - <<'PY'")
        appendLine("import os, pathlib, sys")
        appendLine("base = pathlib.Path(os.environ['PROJECT_DIR']).resolve()")
        appendLine("rel = os.environ['REL_PATH'].replace('\\\\', '/')")
        appendLine("target = (base / rel).resolve()")
        appendLine("if not str(target).startswith(str(base) + os.sep):")
        appendLine("    print('LINODX_ERROR: path escapes project', file=sys.stderr); sys.exit(3)")
        appendLine("if not target.is_file():")
        appendLine("    print(f'LINODX_ERROR: file not found: {rel}', file=sys.stderr); sys.exit(2)")
        appendLine("old = os.environ['OLD_TEXT']")
        appendLine("new = os.environ['NEW_TEXT']")
        appendLine("replace_all = os.environ.get('REPLACE_ALL') == '1'")
        appendLine("expected_raw = os.environ.get('EXPECTED_REPLACEMENTS', '').strip()")
        appendLine("expected = int(expected_raw) if expected_raw else None")
        appendLine("text = target.read_text(encoding='utf-8', errors='surrogateescape')")
        appendLine("count = text.count(old)")
        appendLine("if count == 0:")
        appendLine("    print('LINODX_ERROR: old_text not found', file=sys.stderr); sys.exit(4)")
        appendLine("replacements = count if replace_all else 1")
        appendLine("if expected is not None and replacements != expected:")
        appendLine("    print(f'LINODX_ERROR: replacement count mismatch: expected {expected}, got {replacements}', file=sys.stderr); sys.exit(6)")
        appendLine("updated = text.replace(old, new) if replace_all else text.replace(old, new, 1)")
        appendLine("target.write_text(updated, encoding='utf-8', errors='surrogateescape')")
        appendLine("print('LINODX_APK_PATCH_DONE')")
        appendLine("print(f'FILE={rel}')")
        appendLine("print(f'REPLACEMENTS={replacements}')")
        appendLine("print(f'BYTES={target.stat().st_size}')")
        appendLine("PY")
    }.trim()

    private fun buildRebuildSignApkCommand(
        projectDir: String,
        outputName: String,
        install: Boolean,
    ): String = buildString {
        appendLine("set -u")
        appendLine("export PROJECT_DIR=${shellQuote(projectDir)}")
        appendLine("export OUTPUT_NAME=${shellQuote(outputName)}")
        appendLine("export INSTALL_AFTER=${if (install) "1" else "0"}")
        appendLine("export PREFIX=\${PREFIX:-${TermuxBridge.TERMUX_HOME.substringBeforeLast("/home")}/usr}")
        appendLine("export PATH=\"\$PREFIX/bin:\$PATH\"")
        appendLine("if [ ! -d \"\$PROJECT_DIR\" ]; then printf 'LINODX_ERROR: project dir not found: %s\\n' \"\$PROJECT_DIR\" >&2; exit 2; fi")
        appendLine("WORK_DIR=\"\$PROJECT_DIR/apktool\"")
        appendLine("if [ ! -f \"\$WORK_DIR/apktool.yml\" ]; then")
        appendLine("  if [ -f \"\$PROJECT_DIR/apktool.yml\" ]; then WORK_DIR=\"\$PROJECT_DIR\"; else printf 'LINODX_ERROR: apktool project not found under %s\\n' \"\$PROJECT_DIR\" >&2; exit 3; fi")
        appendLine("fi")
        appendLine("if ! command -v apktool >/dev/null 2>&1 || ! command -v apksigner >/dev/null 2>&1; then")
        appendLine("  if command -v apt >/dev/null 2>&1; then")
        appendLine("    apt -o Dpkg::Options::=--force-confold update || true")
        appendLine("    apt -o Dpkg::Options::=--force-confold install -y openjdk-21 aapt aapt2 apksigner android-tools zip unzip wget 2>&1 || true")
        appendLine("  fi")
        appendLine("fi")
        appendLine("if ! command -v apktool >/dev/null 2>&1 && command -v wget >/dev/null 2>&1 && command -v java >/dev/null 2>&1; then")
        appendLine("  wget -O \"\$PREFIX/bin/apktool.jar\" \"https://github.com/iBotPeaches/Apktool/releases/download/v3.0.1/apktool_3.0.1.jar\" 2>&1 && printf '%s\\n' '#!/data/data/com.termux/files/usr/bin/sh' 'exec /data/data/com.termux/files/usr/bin/java -jar /data/data/com.termux/files/usr/bin/apktool.jar \"\$@\"' > \"\$PREFIX/bin/apktool\" && chmod 700 \"\$PREFIX/bin/apktool\" \"\$PREFIX/bin/apktool.jar\" || true")
        appendLine("fi")
        appendLine("command -v apktool >/dev/null 2>&1 || { printf 'LINODX_ERROR: apktool missing\\n' >&2; exit 4; }")
        appendLine("command -v apksigner >/dev/null 2>&1 || { printf 'LINODX_ERROR: apksigner missing\\n' >&2; exit 5; }")
        appendLine("DIST=\"\$PROJECT_DIR/build\"")
        appendLine("mkdir -p \"\$DIST\"")
        appendLine("SAFE_NAME=\"\$OUTPUT_NAME\"")
        appendLine("[ -n \"\$SAFE_NAME\" ] || SAFE_NAME=\"rebuilt-\$(date +%Y%m%d-%H%M%S).apk\"")
        appendLine("case \"\$SAFE_NAME\" in *.apk) ;; *) SAFE_NAME=\"\$SAFE_NAME.apk\" ;; esac")
        appendLine("SAFE_NAME=\$(printf '%s' \"\$SAFE_NAME\" | tr -c 'A-Za-z0-9._-' '_')")
        appendLine("UNSIGNED=\"\$DIST/\${SAFE_NAME%.apk}-unsigned.apk\"")
        appendLine("ALIGNED=\"\$DIST/\${SAFE_NAME%.apk}-aligned.apk\"")
        appendLine("SIGNED=\"\$DIST/\$SAFE_NAME\"")
        appendLine("printf 'LINODX_APK_REBUILD_START\\n'")
        appendLine("printf 'PROJECT_DIR=%s\\nWORK_DIR=%s\\n' \"\$PROJECT_DIR\" \"\$WORK_DIR\"")
        appendLine("apktool b \"\$WORK_DIR\" -o \"\$UNSIGNED\" > \"\$DIST/apktool-build.log\" 2>&1")
        appendLine("if command -v zipalign >/dev/null 2>&1; then zipalign -f -p 4 \"\$UNSIGNED\" \"\$ALIGNED\" > \"\$DIST/zipalign.log\" 2>&1; else cp \"\$UNSIGNED\" \"\$ALIGNED\"; fi")
        appendLine("KS=\"${TermuxBridge.TERMUX_HOME}/.linodx/linodx-debug.keystore\"")
        appendLine("mkdir -p \"\$(dirname \"\$KS\")\"")
        appendLine("if [ ! -f \"\$KS\" ]; then")
        appendLine("  keytool -genkeypair -v -keystore \"\$KS\" -storepass android -keypass android -alias linodx -keyalg RSA -keysize 2048 -validity 10000 -dname \"CN=Linodx Debug,O=Linodx,C=CN\" > \"\$DIST/keytool.log\" 2>&1")
        appendLine("fi")
        appendLine("apksigner sign --ks \"\$KS\" --ks-key-alias linodx --ks-pass pass:android --key-pass pass:android --out \"\$SIGNED\" \"\$ALIGNED\" > \"\$DIST/apksigner.log\" 2>&1")
        appendLine("apksigner verify --verbose \"\$SIGNED\" > \"\$DIST/verify.log\" 2>&1 || true")
        appendLine("FINAL=\"\$SIGNED\"")
        appendLine("EXPORT_DIR=\"/sdcard/Download/Linodx/rebuilt\"")
        appendLine("if mkdir -p \"\$EXPORT_DIR\" 2>/dev/null; then")
        appendLine("  EXPORTED=\"\$EXPORT_DIR/\$SAFE_NAME\"")
        appendLine("  if cp \"\$SIGNED\" \"\$EXPORTED\" 2>/dev/null; then FINAL=\"\$EXPORTED\"; else printf 'LINODX_EXPORT_FALLBACK=%s\\n' \"\$SIGNED\"; fi")
        appendLine("else")
        appendLine("  printf 'LINODX_EXPORT_FALLBACK=%s\\n' \"\$SIGNED\"")
        appendLine("fi")
        appendLine("if [ \"\$INSTALL_AFTER\" = \"1\" ]; then")
        appendLine("  pm install -r \"\$FINAL\" > \"\$DIST/install.log\" 2>&1 || true")
        appendLine("  printf 'INSTALL_LOG\\n'")
        appendLine("  cat \"\$DIST/install.log\" 2>/dev/null || true")
        appendLine("fi")
        appendLine("printf 'LINODX_APK_REBUILD_DONE\\n'")
        appendLine("printf 'SIGNED_APK=%s\\n' \"\$FINAL\"")
        appendLine("printf 'BUILD_DIR=%s\\n' \"\$DIST\"")
        appendLine("printf 'VERIFY_LOG\\n'")
        appendLine("cat \"\$DIST/verify.log\" 2>/dev/null || true")
    }.trim()

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\"'\"'") + "'"

    private suspend fun probeTermuxTools(
        requiredTools: List<String>,
        timeoutSeconds: Int,
    ): TermuxToolProbe {
        val probeCommand = buildString {
            append("printf 'TERMUX_OK\\n'; ")
            append("for tool in ${requiredTools.joinToString(" ")}; do command -v \"${'$'}tool\" >/dev/null 2>&1 && printf 'TOOL:%s\\n' \"${'$'}tool\" || printf 'MISS:%s\\n' \"${'$'}tool\"; done")
        }
        val result = termuxBridge.runCommand(
            command = probeCommand,
            workdir = TermuxBridge.TERMUX_HOME,
            timeoutSeconds = timeoutSeconds,
            background = true,
        )
        val installedTools = result.stdout
            .lineSequence()
            .filter { it.startsWith("TOOL:") }
            .map { it.removePrefix("TOOL:").trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
        val missingTools = requiredTools.filterNot { it in installedTools }
        return TermuxToolProbe(
            started = result.started,
            ok = result.ok,
            timedOut = result.timedOut,
            stdout = result.stdout,
            stderr = result.stderr,
            message = result.message,
            installedTools = installedTools,
            missingTools = missingTools,
        )
    }

    private fun requiredToolsForProfile(profile: String): List<String> = when (profile) {
        "apk" -> APK_RUNTIME_REQUIRED_TOOLS
        "java", "java_npm" -> listOf("git", "node", "npm", "java", "javac", "gradle", "kotlin", "rg")
        "npm", "node" -> listOf("git", "node", "npm", "npx", "python", "rg")
        "python" -> listOf("python", "git", "rg")
        "full" -> listOf("git", "python", "node", "npm", "java", "javac", "gradle", "kotlin", "clang", "cmake", "ninja", "rg")
        "linux" -> listOf("proot-distro", "git", "curl", "wget")
        else -> BASE_TERMUX_TOOLS
    }

    private fun finalToolAvailable(stdout: String, tool: String): Boolean =
        stdout.lineSequence()
            .map { it.trim() }
            .filter { line -> line == "TOOL:$tool" || line == "MISS:$tool" }
            .lastOrNull() == "TOOL:$tool"

    private fun extractOutputDir(stdout: String): String? =
        stdout.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith("OUTPUT_DIR=") }
            ?.removePrefix("OUTPUT_DIR=")
            ?.trim()
            ?.takeIf { it.isNotBlank() }

    private fun openUrl(url: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            ContextCompat.startActivity(context, intent, null)
        }.isSuccess
    }

    private fun findInstalledPackage(packageNames: List<String>): String? =
        packageNames.firstOrNull { packageName ->
            runCatching { packageManager.getPackageInfo(packageName, 0) }.isSuccess
        }

    private fun termuxSetupChecklist(): List<String> = buildList {
        add("从 F-Droid 或 GitHub 安装最新版 Termux，不建议用过旧的 Google Play 版。")
        add("在 Android 设置里给本应用授予 com.termux.permission.RUN_COMMAND。")
        add("在 Termux 中创建 ~/.termux/termux.properties，并加入 allow-external-apps=true。")
        add("在 Termux 中运行 termux-setup-storage，让 Termux 能访问 /sdcard 项目。")
        add("Java/npm 初始化推荐：pkg update -y && pkg upgrade -y && pkg install -y git nodejs-lts openjdk-21 gradle kotlin python clang make cmake ninja ripgrep nano")
        add("如果需要更完整的 Linux rootfs，可在 Termux 中安装 proot-distro，再安装 Debian/Ubuntu 环境。")
    }

    private object EnvironmentCatalog {
        val apps = listOf(
            DeveloperEnvironmentSpec(
                id = "termux",
                name = "Termux",
                packageNames = listOf("com.termux"),
                category = "Linux 终端 / 多语言工具链",
                description = "最推荐的无 Root 本地开发环境，可安装 Python、Node.js、clang、Go、Rust、Git、编辑器和构建工具。",
                installUrls = listOf(
                    "https://f-droid.org/packages/com.termux/",
                    "https://github.com/termux/termux-app/releases/latest",
                ),
                setupHint = "安装后运行 termux-setup-storage，再执行 pkg update/pkg install 初始化工具链。",
            ),
            DeveloperEnvironmentSpec(
                id = "termux_api",
                name = "Termux:API",
                packageNames = listOf("com.termux.api"),
                category = "Termux 插件 / 手机系统 API",
                description = "让 Termux 脚本调用部分 Android 能力，例如剪贴板、电池、传感器、通知、Wi-Fi 信息等。",
                installUrls = listOf(
                    "https://f-droid.org/packages/com.termux.api/",
                    "https://github.com/termux/termux-api/releases/latest",
                ),
                setupHint = "安装后在 Termux 中执行 pkg install termux-api，再按需要调用 termux-* 命令。",
            ),
            DeveloperEnvironmentSpec(
                id = "termux_boot",
                name = "Termux:Boot",
                packageNames = listOf("com.termux.boot"),
                category = "Termux 插件 / 开机任务",
                description = "让 Termux 脚本在设备启动后运行，适合长期自动化任务。",
                installUrls = listOf(
                    "https://f-droid.org/packages/com.termux.boot/",
                    "https://github.com/termux/termux-boot/releases/latest",
                ),
                setupHint = "安装后把脚本放到 ~/.termux/boot/，并确保 Termux 已关闭电池优化限制。",
            ),
            DeveloperEnvironmentSpec(
                id = "termux_widget",
                name = "Termux:Widget",
                packageNames = listOf("com.termux.widget"),
                category = "Termux 插件 / 桌面快捷任务",
                description = "把 Termux 脚本做成桌面小组件快捷执行入口。",
                installUrls = listOf(
                    "https://f-droid.org/packages/com.termux.widget/",
                    "https://github.com/termux/termux-widget/releases/latest",
                ),
                setupHint = "安装后把脚本放到 ~/.shortcuts/ 或 ~/.shortcuts/tasks/。",
            ),
            DeveloperEnvironmentSpec(
                id = "termux_tasker",
                name = "Termux:Tasker",
                packageNames = listOf("com.termux.tasker"),
                category = "Termux 插件 / 自动化",
                description = "让 Tasker 调用 Termux 脚本，适合把手机自动化和编程任务串起来。",
                installUrls = listOf(
                    "https://f-droid.org/packages/com.termux.tasker/",
                    "https://github.com/termux/termux-tasker/releases/latest",
                ),
                setupHint = "适合高级自动化；普通编程优先配置 Termux 主应用和 RUN_COMMAND。",
            ),
            DeveloperEnvironmentSpec(
                id = "shizuku",
                name = "Shizuku",
                packageNames = listOf("moe.shizuku.privileged.api"),
                category = "高级权限 / 无 Root 扩展",
                description = "通过 ADB 或 Root 启动系统服务，让受支持的应用调用更高权限 API。适合作为 Root 之外的安全增强路线。",
                installUrls = listOf(
                    "market://details?id=moe.shizuku.privileged.api",
                    "https://github.com/RikkaApps/Shizuku/releases/latest",
                ),
                setupHint = "安装后按 Shizuku 指引用无线调试或 Root 启动服务；本助手后续可把高权限文件/包管理能力接到这条通道。",
            ),
            DeveloperEnvironmentSpec(
                id = "pydroid3",
                name = "Pydroid 3",
                packageNames = listOf("ru.iiec.pydroid3"),
                category = "Python IDE",
                description = "Python 专用离线 IDE，适合脚本、数据分析、pip 包和初学者快速运行。",
                installUrls = listOf("market://details?id=ru.iiec.pydroid3", "https://play.google.com/store/apps/details?id=ru.iiec.pydroid3"),
                setupHint = "适合 Python 文件快速运行；复杂项目仍建议配合 Termux。",
            ),
            DeveloperEnvironmentSpec(
                id = "aide",
                name = "AIDE",
                packageNames = listOf("com.aide.ui"),
                category = "Android / Java IDE",
                description = "经典手机 Android IDE，可创建、编译、运行 Android/Java 项目。",
                installUrls = listOf("market://details?id=com.aide.ui", "https://play.google.com/store/apps/details?id=com.aide.ui"),
                setupHint = "适合 Java/Android 项目，Kotlin/Gradle 复杂项目建议同时使用 Termux 或 AndroidIDE。",
            ),
            DeveloperEnvironmentSpec(
                id = "jstudio",
                name = "JStudio",
                packageNames = listOf("com.qamar.ide.java", "com.qamar.ide"),
                category = "Java / Kotlin IDE",
                description = "面向 Java/Kotlin/Gradle 的手机 IDE，适合 Android 项目辅助编辑和构建。",
                installUrls = listOf("market://search?q=JStudio%20android%20ide", "https://play.google.com/store/search?q=JStudio%20android%20ide&c=apps"),
                setupHint = "安装后把项目目录放在 /sdcard，方便本助手和 IDE 同时访问。",
            ),
            DeveloperEnvironmentSpec(
                id = "androidide",
                name = "AndroidIDE / PHONE AS",
                packageNames = listOf("com.itsaky.androidide", "com.phone.as"),
                category = "Android / Kotlin IDE",
                description = "更接近 Android Studio 体验的手机端 Android/Kotlin 开发环境。",
                installUrls = listOf("https://github.com/AndroidIDEOfficial/AndroidIDE/releases/latest", "market://search?q=PHONE%20AS%20Android%20IDE"),
                setupHint = "适合 Android/Kotlin 项目；Gradle 大项目仍要注意手机性能和存储空间。",
            ),
            DeveloperEnvironmentSpec(
                id = "code_editor",
                name = "Code Editor - Compiler & IDE",
                packageNames = listOf("com.rhmsoft.code", "com.rhmsoft.code.pro"),
                category = "多语言编辑器",
                description = "多语言语法高亮、编辑、部分编译运行能力，适合与 Termux 搭配。",
                installUrls = listOf("market://details?id=com.rhmsoft.code", "https://play.google.com/store/apps/details?id=com.rhmsoft.code"),
                setupHint = "适合做轻量编辑器；运行和构建建议交给 Termux。",
            ),
            DeveloperEnvironmentSpec(
                id = "quickedit",
                name = "QuickEdit / Acode",
                packageNames = listOf("com.rhmsoft.edit", "com.rhmsoft.edit.pro", "com.foxdebug.acodefree"),
                category = "轻量代码编辑器",
                description = "轻量快速打开文本、JS、JSON、脚本和配置文件，适合做辅助编辑器。",
                installUrls = listOf("market://details?id=com.rhmsoft.edit", "https://play.google.com/store/apps/details?id=com.rhmsoft.edit"),
                setupHint = "适合快速看文件；复杂搜索、构建、包管理建议让本助手调用 Termux。",
            ),
        )

        val termuxProfiles = mapOf(
            "core" to """
                export DEBIAN_FRONTEND=noninteractive
                export APT_LISTCHANGES_FRONTEND=none
                apt -o Dpkg::Options::=--force-confold update -y
                apt -o Dpkg::Options::=--force-confold upgrade -y
                apt -o Dpkg::Options::=--force-confold install -y git openssh ripgrep nano vim tree file jq curl wget
                termux-setup-storage
            """.trimIndent(),
            "python" to """
                export DEBIAN_FRONTEND=noninteractive
                export APT_LISTCHANGES_FRONTEND=none
                apt -o Dpkg::Options::=--force-confold update -y
                apt -o Dpkg::Options::=--force-confold upgrade -y
                apt -o Dpkg::Options::=--force-confold install -y python python-pip clang make pkg-config libffi openssl
                python -m pip install --upgrade pip setuptools wheel
                termux-setup-storage
            """.trimIndent(),
            "node" to """
                export DEBIAN_FRONTEND=noninteractive
                export APT_LISTCHANGES_FRONTEND=none
                apt -o Dpkg::Options::=--force-confold update -y
                apt -o Dpkg::Options::=--force-confold upgrade -y
                apt -o Dpkg::Options::=--force-confold install -y nodejs-lts git ripgrep python make clang
                corepack enable || true
                termux-setup-storage
            """.trimIndent(),
            "npm" to """
                export DEBIAN_FRONTEND=noninteractive
                export APT_LISTCHANGES_FRONTEND=none
                apt -o Dpkg::Options::=--force-confold update -y
                apt -o Dpkg::Options::=--force-confold upgrade -y
                apt -o Dpkg::Options::=--force-confold install -y nodejs-lts git ripgrep python make clang pkg-config
                corepack enable || true
                npm config set fund false || true
                npm config set audit false || true
                node --version
                npm --version
                termux-setup-storage
            """.trimIndent(),
            "java" to """
                export DEBIAN_FRONTEND=noninteractive
                export APT_LISTCHANGES_FRONTEND=none
                apt -o Dpkg::Options::=--force-confold update -y
                apt -o Dpkg::Options::=--force-confold upgrade -y
                apt -o Dpkg::Options::=--force-confold install -y openjdk-21 gradle kotlin git ripgrep unzip zip
                java -version
                javac -version
                gradle --version || true
                termux-setup-storage
            """.trimIndent(),
            "java_npm" to """
                export DEBIAN_FRONTEND=noninteractive
                export APT_LISTCHANGES_FRONTEND=none
                apt -o Dpkg::Options::=--force-confold update -y
                apt -o Dpkg::Options::=--force-confold upgrade -y
                apt -o Dpkg::Options::=--force-confold install -y git nodejs-lts openjdk-21 gradle kotlin python clang make cmake ninja ripgrep unzip zip jq curl wget nano
                corepack enable || true
                npm config set fund false || true
                npm config set audit false || true
                java -version
                javac -version
                node --version
                npm --version
                termux-setup-storage
            """.trimIndent(),
            "android" to """
                export DEBIAN_FRONTEND=noninteractive
                export APT_LISTCHANGES_FRONTEND=none
                apt -o Dpkg::Options::=--force-confold update -y
                apt -o Dpkg::Options::=--force-confold upgrade -y
                apt -o Dpkg::Options::=--force-confold install -y git openjdk-21 gradle kotlin clang make cmake ninja ripgrep unzip zip
                termux-setup-storage
            """.trimIndent(),
            "apk" to """
                export DEBIAN_FRONTEND=noninteractive
                export APT_LISTCHANGES_FRONTEND=none
                apt -o Dpkg::Options::=--force-confold update -y
                apt -o Dpkg::Options::=--force-confold upgrade -y
                apt -o Dpkg::Options::=--force-confold install -y git openjdk-21 unzip zip android-tools ripgrep file wget jadx aapt apksigner || true
                if ! command -v apktool >/dev/null 2>&1; then
                  wget -O "${'$'}PREFIX/bin/apktool.jar" "https://github.com/iBotPeaches/Apktool/releases/download/v3.0.1/apktool_3.0.1.jar" || true
                  printf '%s\n' '#!/data/data/com.termux/files/usr/bin/sh' 'exec /data/data/com.termux/files/usr/bin/java -jar /data/data/com.termux/files/usr/bin/apktool.jar "${'$'}@"' > "${'$'}PREFIX/bin/apktool"
                  chmod 700 "${'$'}PREFIX/bin/apktool" "${'$'}PREFIX/bin/apktool.jar" || true
                fi
                termux-setup-storage
            """.trimIndent(),
            "full" to """
                export DEBIAN_FRONTEND=noninteractive
                export APT_LISTCHANGES_FRONTEND=none
                apt -o Dpkg::Options::=--force-confold update -y
                apt -o Dpkg::Options::=--force-confold upgrade -y
                apt -o Dpkg::Options::=--force-confold install -y git openssh ripgrep nano vim tree file jq curl wget python python-pip nodejs-lts clang make cmake ninja openjdk-21 gradle kotlin golang rust ruby php unzip zip android-tools
                apt -o Dpkg::Options::=--force-confold install -y aapt apksigner jadx || true
                if ! command -v apktool >/dev/null 2>&1; then
                  wget -O "${'$'}PREFIX/bin/apktool.jar" "https://github.com/iBotPeaches/Apktool/releases/download/v3.0.1/apktool_3.0.1.jar" || true
                  printf '%s\n' '#!/data/data/com.termux/files/usr/bin/sh' 'exec /data/data/com.termux/files/usr/bin/java -jar /data/data/com.termux/files/usr/bin/apktool.jar "${'$'}@"' > "${'$'}PREFIX/bin/apktool"
                  chmod 700 "${'$'}PREFIX/bin/apktool" "${'$'}PREFIX/bin/apktool.jar" || true
                fi
                python -m pip install --upgrade pip setuptools wheel
                corepack enable || true
                termux-setup-storage
            """.trimIndent(),
            "coding_assistant" to """
                export DEBIAN_FRONTEND=noninteractive
                export APT_LISTCHANGES_FRONTEND=none
                mkdir -p ~/.termux
                grep -q '^allow-external-apps=true' ~/.termux/termux.properties 2>/dev/null || echo 'allow-external-apps=true' >> ~/.termux/termux.properties
                termux-reload-settings 2>/dev/null || true
                termux-setup-storage
                apt -o Dpkg::Options::=--force-confold update -y
                apt -o Dpkg::Options::=--force-confold upgrade -y
                apt -o Dpkg::Options::=--force-confold install -y git openssh ripgrep nano vim tree file jq curl wget python python-pip nodejs-lts unzip zip openjdk-21 android-tools
                apt -o Dpkg::Options::=--force-confold install -y aapt aapt2 apksigner jadx zipalign || true
                apt -o Dpkg::Options::=--force-confold install -y smali baksmali dexdump || true
                if ! command -v apktool >/dev/null 2>&1; then
                  wget -O "${'$'}PREFIX/bin/apktool.jar" "https://github.com/iBotPeaches/Apktool/releases/download/v3.0.1/apktool_3.0.1.jar" || true
                  printf '%s\n' '#!/data/data/com.termux/files/usr/bin/sh' 'exec /data/data/com.termux/files/usr/bin/java -jar /data/data/com.termux/files/usr/bin/apktool.jar "${'$'}@"' > "${'$'}PREFIX/bin/apktool"
                  chmod 700 "${'$'}PREFIX/bin/apktool" "${'$'}PREFIX/bin/apktool.jar" || true
                fi
                python -m pip install --upgrade pip setuptools wheel
                echo '=== Linodx Coding Assistant 工具链安装完成 ==='
                echo '核心: unzip apktool java apksigner'
                echo '增强: jadx aapt aapt2 zipalign rg baksmali dexdump'
                echo '开发: git python node'
                for cmd in unzip apktool java apksigner jadx aapt aapt2 zipalign rg baksmali dexdump git python node; do
                  if command -v ${'$'}cmd >/dev/null 2>&1; then
                    printf '  ✓ %s\n' "${'$'}cmd"
                  else
                    printf '  ✗ %s (未安装)\n' "${'$'}cmd"
                  fi
                done
            """.trimIndent(),
            "linux" to """
                export DEBIAN_FRONTEND=noninteractive
                export APT_LISTCHANGES_FRONTEND=none
                apt -o Dpkg::Options::=--force-confold update -y
                apt -o Dpkg::Options::=--force-confold upgrade -y
                apt -o Dpkg::Options::=--force-confold install -y proot-distro git openssh curl wget nano vim ripgrep
                proot-distro install debian || true
                printf '\nDebian rootfs ready. Use: proot-distro login debian\n'
                termux-setup-storage
            """.trimIndent(),
        )
    }

    private companion object {
        val BASE_TERMUX_TOOLS = listOf(
            "git",
            "python",
            "node",
            "npm",
            "rg",
        )
        val REQUIRED_TERMUX_TOOLS = listOf(
            "git",
            "python",
            "node",
            "npm",
            "npx",
            "clang",
            "cmake",
            "ninja",
            "java",
            "javac",
            "jar",
            "gradle",
            "kotlin",
            "rg",
        )
        val APK_REQUIRED_TOOLS = listOf(
            "unzip",
            "apktool",
        )
        val APK_UNPACK_REQUIRED_TOOLS = listOf(
            "unzip",
            "apktool",
        )
        val APK_RUNTIME_REQUIRED_TOOLS = listOf(
            "unzip",
            "apktool",
            "java",
            "apksigner",
            "zipalign",
        )
        val APK_REBUILD_REQUIRED_TOOLS = listOf(
            "apktool",
            "java",
            "apksigner",
            "zipalign",
        )
        val APK_OPTIONAL_TOOLS = listOf(
            "unzip",
            "apktool",
            "aapt2",
            "aapt",
            "jadx",
            "file",
            "java",
            "rg",
            "zipalign",
            "apksigner",
            "baksmali",
            "dexdump",
        )
        /** 编程助手运行所需的全部核心工具 */
        val CODING_ASSISTANT_REQUIRED_TOOLS = listOf(
            "unzip",
            "apktool",
            "java",
            "apksigner",
            "jadx",
            "aapt",
            "aapt2",
            "zipalign",
            "rg",
            "git",
            "curl",
            "wget",
            "file",
            "jq",
            "tree",
        )
    }
}
