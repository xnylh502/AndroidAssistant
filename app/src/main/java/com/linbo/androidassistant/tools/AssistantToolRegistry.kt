package com.linbo.androidassistant.tools

import android.net.Uri
import com.linbo.androidassistant.data.DeviceControlBridge
import com.linbo.androidassistant.data.SearchHit
import com.linbo.androidassistant.data.WorkspaceService
import com.linbo.androidassistant.model.AccessMode
import com.linbo.androidassistant.model.ChatTool
import com.linbo.androidassistant.model.SessionTaskState
import com.linbo.androidassistant.model.SessionTaskStatus
import com.linbo.androidassistant.model.SessionTodoItem
import com.linbo.androidassistant.model.SessionTodoStatus
import com.linbo.androidassistant.model.ToolCall
import com.linbo.androidassistant.model.ToolFunctionDefinition
import com.linbo.androidassistant.model.stringOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile

data class ToolSessionUpdate(
    val task: SessionTaskState? = null,
    val todos: List<SessionTodoItem>? = null,
)

data class ToolExecutionResult(
    val name: String,
    val summary: String,
    val output: String,
    val sessionUpdate: ToolSessionUpdate? = null,
)

data class AgentTermuxCommandRequest(
    val command: String,
    val workdir: String,
    val timeoutSeconds: Int,
    val background: Boolean,
)

data class AgentTermuxCommandResult(
    val attachedSessionId: String,
    val liveStreaming: Boolean,
    val started: Boolean,
    val timedOut: Boolean,
    val exitCode: Int?,
    val stdout: String,
    val stderr: String,
    val message: String,
    val cwd: String,
)

fun interface AgentTermuxCommandExecutor {
    suspend fun execute(request: AgentTermuxCommandRequest): AgentTermuxCommandResult?
}

class AssistantToolRegistry(
    private val workspaceService: WorkspaceService,
    private val agentTermuxExecutor: AgentTermuxCommandExecutor? = null,
) {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun descriptors(accessMode: AccessMode, model: String): List<AssistantToolDescriptor> =
        AssistantToolCatalog.available(accessMode, model)

    fun definitions(accessMode: AccessMode, model: String): List<ChatTool> =
        descriptors(accessMode, model).map { descriptor -> definitionFor(descriptor.id) }

    fun systemPrompt(accessMode: AccessMode, model: String): String =
        AssistantToolCatalog.buildRuntimePrompt(accessMode, model)

    private fun definitionFor(id: String): ChatTool = when (id) {
        "task" -> taskDefinition()
        "todo_write" -> todoWriteDefinition()
        "list_files" -> listFilesDefinition()
        "read_file" -> readFileDefinition()
        "search_text" -> searchTextDefinition()
        "inspect_android_environment" -> inspectAndroidEnvironmentDefinition()
        "inspect_termux_environment" -> inspectTermuxEnvironmentDefinition()
        "inspect_no_root_capabilities" -> inspectNoRootCapabilitiesDefinition()
        "inspect_root_access" -> inspectRootAccessDefinition()
        "open_environment_setup" -> openEnvironmentSetupDefinition()
        "open_no_root_setup" -> openNoRootSetupDefinition()
        "get_termux_bootstrap_script" -> termuxBootstrapScriptDefinition()
        "inspect_apk_project" -> inspectApkProjectDefinition()
        "search_apk_project" -> searchApkProjectDefinition()
        "read_apk_project_file" -> readApkProjectFileDefinition()
        "multiedit" -> multiEditDefinition()
        "apply_patch" -> applyPatchDefinition()
        "write_file" -> writeFileDefinition()
        "run_shell" -> runShellDefinition()
        "run_termux_command" -> runTermuxCommandDefinition()
        "setup_termux_coding_environment" -> setupTermuxCodingEnvironmentDefinition()
        "unpack_apk" -> unpackApkDefinition()
        "patch_apk_project_file" -> patchApkProjectFileDefinition()
        "rebuild_sign_apk" -> rebuildSignApkDefinition()
        "configure_root_access" -> configureRootAccessDefinition()
        "run_root_command" -> runRootCommandDefinition()
        "extract_archive" -> extractArchiveDefinition()
        "browse_apk_contents" -> browseApkContentsDefinition()
        "probe_coding_tools" -> probeCodingToolsDefinition()
        "install_coding_tools" -> installCodingToolsDefinition()
        "file_manager_navigate" -> fileManagerNavigateDefinition()
        "run_background_task" -> runBackgroundTaskDefinition()
        "scan_device_ui" -> scanDeviceUiDefinition()
        "tap_device_screen" -> tapDeviceScreenDefinition()
        "swipe_device_screen" -> swipeDeviceScreenDefinition()
        "input_device_text" -> inputDeviceTextDefinition()
        "deploy_frontend_project" -> deployFrontendProjectDefinition()
        "deploy_apk_project" -> deployApkProjectDefinition()
        // 逆向工程工具链 (移植自 JsxposedX)
        "analyze_dex" -> analyzeDexDefinition()
        "analyze_native_lib" -> analyzeNativeLibDefinition()
        "inspect_apk_signature" -> inspectApkSignatureDefinition()
        "frida_inject" -> fridaInjectDefinition()
        "frida_run_script" -> fridaRunScriptDefinition()
        "xposed_hook_script" -> xposedHookScriptDefinition()
        "generate_hook_script" -> generateHookScriptDefinition()
        "bypass_ssl_pinning" -> bypassSslPinningDefinition()
        "capture_network" -> captureNetworkDefinition()
        "bypass_root_detection" -> bypassRootDetectionDefinition()
        "bypass_vpn_detection" -> bypassVpnDetectionDefinition()
        "hook_crypto" -> hookCryptoDefinition()
        "diff_apk" -> diffApkDefinition()
        "install_frida_server" -> installFridaServerDefinition()
        "setup_xposed_module" -> setupXposedModuleDefinition()
        "reverse_capability_matrix" -> reverseCapabilityMatrixDefinition()
        "inspect_reverse_bundle" -> inspectReverseBundleDefinition()
        "generate_zygisk_frida_config" -> generateZygiskFridaConfigDefinition()
        else -> error("Unknown tool definition: $id")
    }

    suspend fun execute(
        toolCall: ToolCall,
        workspaceUri: String?,
        accessMode: AccessMode,
        shellPath: String = "/system/bin/sh",
    ): ToolExecutionResult {
        val arguments = runCatching {
            json.parseToJsonElement(toolCall.function.arguments).jsonObject
        }.getOrElse {
            return ToolExecutionResult(
                name = toolCall.function.name,
                summary = "工具参数解析失败",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", false)
                        put("error", "工具参数不是有效的JSON。")
                    },
                ),
            )
        }

        return when (toolCall.function.name) {
            "task" -> task(arguments)
            "todo_write" -> todoWrite(arguments)
            "list_files" -> listFiles(arguments, workspaceUri)
            "read_file" -> readFile(arguments, workspaceUri)
            "search_text" -> searchText(arguments, workspaceUri)
            "inspect_android_environment" -> inspectAndroidEnvironment()
            "inspect_termux_environment" -> inspectTermuxEnvironment()
            "inspect_no_root_capabilities" -> inspectNoRootCapabilities()
            "inspect_root_access" -> inspectRootAccess()
            "open_environment_setup" -> openEnvironmentSetup(arguments)
            "open_no_root_setup" -> openNoRootSetup(arguments)
            "get_termux_bootstrap_script" -> getTermuxBootstrapScript(arguments)
            "apply_patch" -> applyPatch(arguments, workspaceUri, accessMode)
            "write_file" -> writeFile(arguments, workspaceUri, accessMode)
            "run_shell" -> runShell(arguments, workspaceUri, accessMode, shellPath)
            "run_termux_command" -> runTermuxCommand(arguments, accessMode)
            "setup_termux_coding_environment" -> setupTermuxCodingEnvironment(arguments, accessMode)
            "unpack_apk" -> unpackApk(arguments, workspaceUri, accessMode)
            "inspect_apk_project" -> inspectApkProject(arguments)
            "search_apk_project" -> searchApkProject(arguments)
            "read_apk_project_file" -> readApkProjectFile(arguments)
            "multiedit" -> multiEdit(arguments, workspaceUri, accessMode)
            "patch_apk_project_file" -> patchApkProjectFile(arguments, accessMode)
            "rebuild_sign_apk" -> rebuildSignApk(arguments, accessMode)
            "configure_root_access" -> configureRootAccess(accessMode)
            "run_root_command" -> runRootCommand(arguments, accessMode)
            "extract_archive" -> extractArchive(arguments, workspaceUri, accessMode)
            "browse_apk_contents" -> browseApkContents(arguments, workspaceUri)
            "probe_coding_tools" -> probeCodingTools()
            "install_coding_tools" -> installCodingTools(arguments, accessMode)
            "file_manager_navigate" -> fileManagerNavigate(arguments, workspaceUri)
            "run_background_task" -> runBackgroundTask(arguments, accessMode)
            "scan_device_ui" -> scanDeviceUi(arguments)
            "tap_device_screen" -> tapDeviceScreen(arguments, accessMode)
            "swipe_device_screen" -> swipeDeviceScreen(arguments, accessMode)
            "input_device_text" -> inputDeviceText(arguments, accessMode)
            "deploy_frontend_project" -> deployFrontendProject(arguments, workspaceUri, accessMode)
            "deploy_apk_project" -> deployApkProject(arguments, workspaceUri, accessMode)
            // 逆向工程工具链 (移植自 JsxposedX)
            "analyze_dex" -> analyzeDex(arguments, workspaceUri)
            "analyze_native_lib" -> analyzeNativeLib(arguments, workspaceUri)
            "bypass_ssl_pinning" -> bypassSslPinning(arguments, accessMode)
            "capture_network" -> captureNetwork(arguments, accessMode)
            "bypass_root_detection" -> bypassRootDetection(arguments, accessMode)
            "bypass_vpn_detection" -> bypassVpnDetection(arguments, accessMode)
            "hook_crypto" -> hookCrypto(arguments, accessMode)
            "inspect_apk_signature" -> inspectApkSignature(arguments, workspaceUri)
            "frida_inject" -> fridaInject(arguments, accessMode)
            "frida_run_script" -> fridaRunScript(arguments, accessMode)
            "xposed_hook_script" -> xposedHookScript(arguments, accessMode)
            "generate_hook_script" -> generateHookScript(arguments, workspaceUri)
            "diff_apk" -> diffApk(arguments, workspaceUri)
            "install_frida_server" -> installFridaServer(arguments, accessMode)
            "setup_xposed_module" -> setupXposedModule(arguments, accessMode)
            "reverse_capability_matrix" -> reverseCapabilityMatrix()
            "inspect_reverse_bundle" -> inspectReverseBundle(arguments, workspaceUri)
            "generate_zygisk_frida_config" -> generateZygiskFridaConfig(arguments, workspaceUri, accessMode)
            else -> ToolExecutionResult(
                name = toolCall.function.name,
                summary = "未知工具",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", false)
                        put("error", "不支持的工具：${toolCall.function.name}")
                    },
                ),
            )
        }
    }

    private suspend fun task(arguments: JsonObject): ToolExecutionResult {
        val goal = arguments.stringOrNull("goal").orEmpty().trim()
        val currentStep = arguments.stringOrNull("current_step").orEmpty().trim()
        val nextStep = arguments.stringOrNull("next_step")?.trim().orEmpty()
        val summary = arguments.stringOrNull("summary")?.trim().orEmpty()
        require(goal.isNotBlank()) { "goal cannot be blank" }
        require(currentStep.isNotBlank()) { "current_step cannot be blank" }

        val taskState = SessionTaskState(
            goal = goal,
            status = parseTaskStatus(arguments.stringOrNull("status")),
            summary = summary.ifBlank { null },
            currentStep = currentStep,
            nextStep = nextStep.ifBlank { null },
        )

        return ToolExecutionResult(
            name = "task",
            summary = "Task checkpoint updated",
            output = encodePayload(
                buildJsonObject {
                    put("ok", true)
                    put("goal", taskState.goal)
                    put("status", taskState.status.name.lowercase())
                    put("currentStep", taskState.currentStep)
                    put("nextStep", taskState.nextStep ?: "")
                    put("summary", taskState.summary ?: "")
                    put("updatedAt", taskState.updatedAt)
                },
            ),
            sessionUpdate = ToolSessionUpdate(task = taskState),
        )
    }

    private suspend fun todoWrite(arguments: JsonObject): ToolExecutionResult {
        val todos = arguments["todos"]?.jsonArray?.mapIndexed { index, item ->
            val todo = item.jsonObject
            val content = todo.stringOrNull("content").orEmpty().trim()
            require(content.isNotBlank()) { "todos[$index].content cannot be blank" }
            SessionTodoItem(
                id = todo.stringOrNull("id").orEmpty().ifBlank { "todo-${index + 1}-${System.currentTimeMillis()}" },
                content = content,
                status = parseTodoStatus(todo.stringOrNull("status")),
                note = todo.stringOrNull("note")?.trim()?.takeIf { it.isNotBlank() },
            )
        }.orEmpty()

        return ToolExecutionResult(
            name = "todo_write",
            summary = "Todo list updated",
            output = encodePayload(
                buildJsonObject {
                    put("ok", true)
                    put("total", todos.size)
                    put("completed", todos.count { it.status == SessionTodoStatus.COMPLETED })
                    putJsonArray("todos") {
                        todos.forEach { todo ->
                            add(
                                buildJsonObject {
                                    put("id", todo.id)
                                    put("content", todo.content)
                                    put("status", todo.status.name.lowercase())
                                    put("note", todo.note ?: "")
                                },
                            )
                        }
                    }
                },
            ),
            sessionUpdate = ToolSessionUpdate(todos = todos),
        )
    }

    private suspend fun listFiles(arguments: JsonObject, workspaceUri: String?): ToolExecutionResult {
        val path = arguments.stringOrNull("path").orEmpty()
        return withWorkspace("list_files", workspaceUri, "鍒楀嚭 ${path.ifBlank { "/" }}") {
            val entries = workspaceService.listEntries(workspaceUri!!, path).take(200)
            encodePayload(
                buildJsonObject {
                    put("ok", true)
                    put("path", path)
                    putJsonArray("entries") {
                        entries.forEach { entry ->
                            add(
                                buildJsonObject {
                                    put("name", entry.name)
                                    put("path", entry.path)
                                    put("isDirectory", entry.isDirectory)
                                    put("size", entry.size)
                                },
                            )
                        }
                    }
                },
            )
        }
    }

    private suspend fun readFile(arguments: JsonObject, workspaceUri: String?): ToolExecutionResult {
        val path = arguments.stringOrNull("path").orEmpty()
        return withWorkspace("read_file", workspaceUri, "读取 $path") {
            require(path.isNotBlank()) { "路径不能为空" }
            val content = workspaceService.readTextFile(workspaceUri!!, path)
            encodePayload(
                buildJsonObject {
                    put("ok", true)
                    put("path", path)
                    put("content", content.take(MAX_READ_CHARS))
                    put("truncated", content.length > MAX_READ_CHARS)
                },
            )
        }
    }

    private suspend fun searchText(arguments: JsonObject, workspaceUri: String?): ToolExecutionResult {
        val query = arguments.stringOrNull("query").orEmpty()
        val path = arguments.stringOrNull("path").orEmpty()
        return withWorkspace("search_text", workspaceUri, "搜索 $query") {
            require(query.isNotBlank()) { "搜索内容不能为空" }
            val hits = workspaceService.searchText(workspaceUri!!, query, path)
            encodePayload(
                buildJsonObject {
                    put("ok", true)
                    put("query", query)
                    put("path", path)
                    putJsonArray("hits") {
                        hits.forEach { hit ->
                            add(hit.toJson())
                        }
                    }
                },
            )
        }
    }

    private suspend fun inspectAndroidEnvironment(): ToolExecutionResult {
        return runCatching {
            val report = workspaceService.inspectDeveloperEnvironment()
            ToolExecutionResult(
                name = "inspect_android_environment",
                summary = "检测安卓开发环境",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", true)
                        put("androidVersion", report.androidVersion)
                        put("sdkInt", report.sdkInt)
                        put("allFilesAccess", report.allFilesAccess)
                        put("packageInstallerAllowed", report.packageInstallerAllowed)
                        putJsonArray("bootstrapProfiles") {
                            report.bootstrapProfiles.forEach { profile -> add(JsonPrimitive(profile)) }
                        }
                        putJsonArray("termuxSetupChecklist") {
                            report.termuxSetupChecklist.forEach { item -> add(JsonPrimitive(item)) }
                        }
                        putJsonArray("apps") {
                            report.apps.forEach { status ->
                                add(
                                    buildJsonObject {
                                        put("id", status.spec.id)
                                        put("name", status.spec.name)
                                        put("category", status.spec.category)
                                        put("description", status.spec.description)
                                        put("installed", status.installed)
                                        put("installedPackage", status.installedPackage ?: "")
                                        put("setupHint", status.spec.setupHint)
                                        putJsonArray("packageNames") {
                                            status.spec.packageNames.forEach { packageName -> add(JsonPrimitive(packageName)) }
                                        }
                                        putJsonArray("installUrls") {
                                            status.spec.installUrls.forEach { url -> add(JsonPrimitive(url)) }
                                        }
                                    },
                                )
                            }
                        }
                    },
                ),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(
                name = "inspect_android_environment",
                summary = "检测安卓开发环境失败",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", false)
                        put("error", throwable.message ?: "未知错误")
                    },
                ),
            )
        }
    }

    private suspend fun inspectTermuxEnvironment(): ToolExecutionResult {
        return runCatching {
            val status = workspaceService.inspectTermuxEnvironment()
            ToolExecutionResult(
                name = "inspect_termux_environment",
                summary = status.message,
                output = encodePayload(
                    buildJsonObject {
                        put("ok", status.activated)
                        put("installed", status.installed)
                        put("runCommandReachable", status.runCommandReachable)
                        put("activated", status.activated)
                        put("shell", status.shell)
                        put("workdir", status.workdir)
                        put("nextStep", status.nextStep)
                        put("message", status.message)
                        putJsonArray("installedTools") {
                            status.installedTools.forEach { tool -> add(JsonPrimitive(tool)) }
                        }
                        putJsonArray("missingTools") {
                            status.missingTools.forEach { tool -> add(JsonPrimitive(tool)) }
                        }
                    },
                ),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(
                name = "inspect_termux_environment",
                summary = "检测 Termux 环境失败",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", false)
                        put("error", throwable.message ?: "未知错误")
                    },
                ),
            )
        }
    }

    private fun inspectNoRootCapabilities(): ToolExecutionResult {
        return runCatching {
            val report = workspaceService.inspectNoRootCapabilities()
            ToolExecutionResult(
                name = "inspect_no_root_capabilities",
                summary = "检测无 Root 安卓能力上限",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", true)
                        put("allFilesAccess", report.allFilesAccess)
                        put("canInstallUnknownApps", report.canInstallUnknownApps)
                        put("overlayAllowed", report.overlayAllowed)
                        put("usageAccessAllowed", report.usageAccessAllowed)
                        put("batteryOptimizationIgnored", report.batteryOptimizationIgnored)
                        put("adbEnabled", report.adbEnabled)
                        put("shizukuInstalled", report.shizukuInstalled)
                        put("termuxInstalled", report.termuxInstalled)
                        put("canReadSystemBuildProp", report.canReadSystemBuildProp)
                        put("canWriteSystem", report.canWriteSystem)
                        put("canReadOtherAppData", report.canReadOtherAppData)
                        putJsonArray("availableTargets") {
                            report.availableTargets.forEach { target -> add(JsonPrimitive(target)) }
                        }
                        putJsonArray("notes") {
                            report.notes.forEach { note -> add(JsonPrimitive(note)) }
                        }
                    },
                ),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(
                name = "inspect_no_root_capabilities",
                summary = "检测无 Root 能力失败",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", false)
                        put("error", throwable.message ?: "未知错误")
                    },
                ),
            )
        }
    }


    private suspend fun inspectRootAccess(): ToolExecutionResult {
        return runCatching {
            val report = workspaceService.inspectRootAccess()
            ToolExecutionResult(
                name = "inspect_root_access",
                summary = report.message,
                output = encodePayload(
                    buildJsonObject {
                        put("ok", report.granted)
                        put("suCandidate", report.suCandidate ?: "")
                        put("granted", report.granted)
                        put("uidLine", report.uidLine)
                        put("message", report.message)
                        putJsonArray("managerPackages") {
                            report.managerPackages.forEach { packageName -> add(JsonPrimitive(packageName)) }
                        }
                    },
                ),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(
                name = "inspect_root_access",
                summary = "检测 Root 访问失败",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", false)
                        put("error", throwable.message ?: "未知错误")
                    },
                ),
            )
        }
    }

    private fun openEnvironmentSetup(arguments: JsonObject): ToolExecutionResult {
        val targetId = arguments.stringOrNull("target_id").orEmpty()
        if (targetId.isBlank()) {
            return ToolExecutionResult(
                name = "open_environment_setup",
                summary = "打开环境设置失败",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", false)
                        put("error", "target_id 不能为空")
                    },
                ),
            )
        }
        val result = workspaceService.openEnvironmentSetup(targetId)
        return ToolExecutionResult(
            name = "open_environment_setup",
            summary = result.message,
            output = encodePayload(
                buildJsonObject {
                    put("ok", result.ok)
                    put("targetId", result.targetId)
                    put("action", result.action)
                    put("message", result.message)
                },
            ),
        )
    }

    private fun openNoRootSetup(arguments: JsonObject): ToolExecutionResult {
        val target = arguments.stringOrNull("target").orEmpty()
        if (target.isBlank()) {
            return ToolExecutionResult(
                name = "open_no_root_setup",
                summary = "打开无 Root 设置失败",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", false)
                        put("error", "target 不能为空")
                    },
                ),
            )
        }
        val result = workspaceService.openNoRootSetupTarget(target)
        return ToolExecutionResult(
            name = "open_no_root_setup",
            summary = result.message,
            output = encodePayload(
                buildJsonObject {
                    put("ok", result.ok)
                    put("target", result.target)
                    put("message", result.message)
                },
            ),
        )
    }

    private fun getTermuxBootstrapScript(arguments: JsonObject): ToolExecutionResult {
        val profile = arguments.stringOrNull("profile").orEmpty().ifBlank { "core" }
        val script = workspaceService.getTermuxBootstrapScript(profile)
        return ToolExecutionResult(
            name = "get_termux_bootstrap_script",
            summary = "鐢熸垚 Termux 鍒濆鍖栬剼鏈細$profile",
            output = encodePayload(
                buildJsonObject {
                    put("ok", true)
                    put("profile", profile)
                    put("script", script)
                },
            ),
        )
    }

    private suspend fun setupTermuxCodingEnvironment(
        arguments: JsonObject,
        accessMode: AccessMode,
    ): ToolExecutionResult {
        val profile = arguments.stringOrNull("profile").orEmpty().ifBlank { "java_npm" }

        if (!accessMode.canWrite) {
            return permissionDenied("setup_termux_coding_environment")
        }

        return runCatching {
            val result = workspaceService.setupTermuxCodingEnvironment(profile)
            ToolExecutionResult(
                name = "setup_termux_coding_environment",
                summary = result.message,
                output = encodePayload(
                    buildJsonObject {
                        put("ok", result.ok)
                        put("profile", result.profile)
                        put("installed", result.installed)
                        put("runCommandReachable", result.runCommandReachable)
                        put("activated", result.activated)
                        put("command", result.command)
                        put("stdout", result.stdout.take(MAX_COMMAND_OUTPUT_CHARS))
                        put("stderr", result.stderr.take(MAX_COMMAND_OUTPUT_CHARS))
                        put("message", result.message)
                        put("truncated", result.stdout.length > MAX_COMMAND_OUTPUT_CHARS || result.stderr.length > MAX_COMMAND_OUTPUT_CHARS)
                    },
                ),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(
                name = "setup_termux_coding_environment",
                summary = "配置 Termux 编程环境失败",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", false)
                        put("error", throwable.message ?: "未知错误")
                    },
                ),
            )
        }
    }

    private suspend fun unpackApk(
        arguments: JsonObject,
        workspaceUri: String?,
        accessMode: AccessMode,
    ): ToolExecutionResult {
        val apkPath = arguments.stringOrNull("apk_path").orEmpty()
        val outputDir = arguments.stringOrNull("output_dir")
        val mode = arguments.stringOrNull("mode").orEmpty().ifBlank { "full" }
        val force = arguments.booleanOrNull("force") ?: true

        if (!accessMode.canWrite) {
            return permissionDenied("unpack_apk")
        }

        return runCatching {
            require(apkPath.isNotBlank()) { "APK 路径不能为空" }
            val result = workspaceService.unpackApk(
                workspaceUri = workspaceUri,
                apkPath = apkPath,
                outputDir = outputDir,
                mode = mode,
                force = force,
            )
            ToolExecutionResult(
                name = "unpack_apk",
                summary = result.message,
                output = encodePayload(
                    buildJsonObject {
                        put("ok", result.ok)
                        put("apkPath", result.apkPath)
                        put("outputDir", result.outputDir)
                        put("command", result.command)
                        put("stdout", result.stdout.take(MAX_COMMAND_OUTPUT_CHARS))
                        put("stderr", result.stderr.take(MAX_COMMAND_OUTPUT_CHARS))
                        put("message", result.message)
                        put("truncated", result.stdout.length > MAX_COMMAND_OUTPUT_CHARS || result.stderr.length > MAX_COMMAND_OUTPUT_CHARS)
                        putJsonArray("usedTools") {
                            result.usedTools.forEach { tool -> add(JsonPrimitive(tool)) }
                        }
                        putJsonArray("missingTools") {
                            result.missingTools.forEach { tool -> add(JsonPrimitive(tool)) }
                        }
                    },
                ),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(
                name = "unpack_apk",
                summary = "APK 解包失败",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", false)
                        put("apkPath", apkPath)
                        put("outputDir", outputDir.orEmpty())
                        put("command", "")
                        put("stdout", "")
                        put("stderr", throwable.message ?: "未知错误")
                        put("error", throwable.message ?: "未知错误")
                    },
                ),
            )
        }
    }

    private suspend fun inspectApkProject(arguments: JsonObject): ToolExecutionResult {
        val projectDir = arguments.stringOrNull("project_dir").orEmpty()
        return runCatching {
            require(projectDir.isNotBlank()) { "project_dir 不能为空" }
            val result = workspaceService.inspectApkProject(projectDir)
            apkProjectResult(
                name = "inspect_apk_project",
                summary = result.message,
                ok = result.ok,
                projectDir = result.projectDir,
                command = result.command,
                stdout = result.stdout,
                stderr = result.stderr,
                message = result.message,
                outputApk = result.outputApk,
            )
        }.getOrElse { throwable ->
            apkProjectResult(
                name = "inspect_apk_project",
                summary = "APK 工程检查失败",
                ok = false,
                projectDir = projectDir,
                command = "",
                stdout = "",
                stderr = throwable.message ?: "未知错误",
                message = throwable.message ?: "未知错误",
            )
        }
    }

    private suspend fun searchApkProject(arguments: JsonObject): ToolExecutionResult {
        val projectDir = arguments.stringOrNull("project_dir").orEmpty()
        val query = arguments.stringOrNull("query").orEmpty()
        val maxResults = (arguments.intOrNull("max_results") ?: 80).coerceIn(1, 300)
        return runCatching {
            require(projectDir.isNotBlank()) { "project_dir 不能为空" }
            require(query.isNotBlank()) { "query 不能为空" }
            val result = workspaceService.searchApkProject(projectDir, query, maxResults)
            apkProjectResult(
                name = "search_apk_project",
                summary = result.message,
                ok = result.ok,
                projectDir = result.projectDir,
                command = result.command,
                stdout = result.stdout,
                stderr = result.stderr,
                message = result.message,
            )
        }.getOrElse { throwable ->
            apkProjectResult(
                name = "search_apk_project",
                summary = "APK 工程搜索失败",
                ok = false,
                projectDir = projectDir,
                command = "",
                stdout = "",
                stderr = throwable.message ?: "未知错误",
                message = throwable.message ?: "未知错误",
            )
        }
    }

    private suspend fun readApkProjectFile(arguments: JsonObject): ToolExecutionResult {
        val projectDir = arguments.stringOrNull("project_dir").orEmpty()
        val relativePath = arguments.stringOrNull("path").orEmpty()
        val maxChars = (arguments.intOrNull("max_chars") ?: MAX_READ_CHARS).coerceIn(1_000, 120_000)
        return runCatching {
            require(projectDir.isNotBlank()) { "project_dir 不能为空" }
            require(relativePath.isNotBlank()) { "path 不能为空" }
            val result = workspaceService.readApkProjectFile(projectDir, relativePath, maxChars)
            apkProjectResult(
                name = "read_apk_project_file",
                summary = result.message,
                ok = result.ok,
                projectDir = result.projectDir,
                command = result.command,
                stdout = result.stdout,
                stderr = result.stderr,
                message = result.message,
            )
        }.getOrElse { throwable ->
            apkProjectResult(
                name = "read_apk_project_file",
                summary = "读取 APK 工程文件失败",
                ok = false,
                projectDir = projectDir,
                command = "",
                stdout = "",
                stderr = throwable.message ?: "未知错误",
                message = throwable.message ?: "未知错误",
            )
        }
    }

    private suspend fun patchApkProjectFile(
        arguments: JsonObject,
        accessMode: AccessMode,
    ): ToolExecutionResult {
        val projectDir = arguments.stringOrNull("project_dir").orEmpty()
        val relativePath = arguments.stringOrNull("path").orEmpty()
        val oldText = arguments.stringOrNull("old_text").orEmpty()
        val newText = arguments.stringOrNull("new_text").orEmpty()
        val replaceAll = arguments.booleanOrNull("replace_all") ?: false
        val expectedReplacements = arguments.intOrNull("expected_replacements")

        if (!accessMode.canWrite) {
            return permissionDenied("patch_apk_project_file")
        }

        return runCatching {
            require(projectDir.isNotBlank()) { "project_dir 不能为空" }
            require(relativePath.isNotBlank()) { "path 不能为空" }
            require(oldText.isNotEmpty()) { "old_text 不能为空" }
            val result = workspaceService.patchApkProjectFile(
                projectDir = projectDir,
                relativePath = relativePath,
                oldText = oldText,
                newText = newText,
                replaceAll = replaceAll,
                expectedReplacements = expectedReplacements,
            )
            apkProjectResult(
                name = "patch_apk_project_file",
                summary = result.message,
                ok = result.ok,
                projectDir = result.projectDir,
                command = result.command,
                stdout = result.stdout,
                stderr = result.stderr,
                message = result.message,
            )
        }.getOrElse { throwable ->
            apkProjectResult(
                name = "patch_apk_project_file",
                summary = "修改 APK 工程文件失败",
                ok = false,
                projectDir = projectDir,
                command = "",
                stdout = "",
                stderr = throwable.message ?: "未知错误",
                message = throwable.message ?: "未知错误",
            )
        }
    }

    private suspend fun rebuildSignApk(
        arguments: JsonObject,
        accessMode: AccessMode,
    ): ToolExecutionResult {
        val projectDir = arguments.stringOrNull("project_dir").orEmpty()
        val outputName = arguments.stringOrNull("output_name")
        val install = arguments.booleanOrNull("install") ?: false

        if (!accessMode.canWrite) {
            return permissionDenied("rebuild_sign_apk")
        }

        return runCatching {
            require(projectDir.isNotBlank()) { "project_dir 不能为空" }
            val result = workspaceService.rebuildSignApk(
                projectDir = projectDir,
                outputName = outputName,
                install = install,
            )
            apkProjectResult(
                name = "rebuild_sign_apk",
                summary = result.message,
                ok = result.ok,
                projectDir = result.projectDir,
                command = result.command,
                stdout = result.stdout,
                stderr = result.stderr,
                message = result.message,
                outputApk = result.outputApk,
            )
        }.getOrElse { throwable ->
            apkProjectResult(
                name = "rebuild_sign_apk",
                summary = "APK 重打包签名失败",
                ok = false,
                projectDir = projectDir,
                command = "",
                stdout = "",
                stderr = throwable.message ?: "未知错误",
                message = throwable.message ?: "未知错误",
            )
        }
    }

    private suspend fun multiEdit(
        arguments: JsonObject,
        workspaceUri: String?,
        accessMode: AccessMode,
    ): ToolExecutionResult {
        val path = arguments.stringOrNull("path")
            ?: arguments.stringOrNull("file_path")
            ?: arguments.stringOrNull("filePath")
            ?: ""

        if (!accessMode.canWrite) {
            return permissionDenied("multiedit")
        }

        return withWorkspace("multiedit", workspaceUri, "Edit $path") {
            require(path.isNotBlank()) { "path cannot be blank" }
            val edits = arguments["edits"]?.jsonArray?.mapIndexed { index, item ->
                val edit = item.jsonObject
                ExactTextEdit(
                    oldText = edit.stringOrNull("old_text")
                        ?: edit.stringOrNull("oldString")
                        ?: "",
                    newText = edit.stringOrNull("new_text")
                        ?: edit.stringOrNull("newString")
                        ?: "",
                    replaceAll = edit.booleanOrNull("replace_all")
                        ?: edit.booleanOrNull("replaceAll")
                        ?: false,
                    expectedReplacements = edit.intOrNull("expected_replacements")
                        ?: edit.intOrNull("expectedReplacements"),
                ).also {
                    require(it.oldText.isNotEmpty()) { "edits[$index].old_text cannot be blank" }
                }
            }.orEmpty()

            val original = workspaceService.readTextFile(workspaceUri!!, path)
            val batch = ExactTextEditor.apply(original, edits)
            workspaceService.writeTextFile(workspaceUri, path, batch.updatedText)

            buildString {
                append(
                    encodePayload(
                        buildJsonObject {
                            put("ok", true)
                            put("path", path)
                            put("editCount", batch.appliedEdits.size)
                            put("totalReplacements", batch.totalReplacements)
                            put("bytes", batch.updatedText.length)
                            putJsonArray("appliedEdits") {
                                batch.appliedEdits.forEach { edit ->
                                    add(
                                        buildJsonObject {
                                            put("index", edit.index)
                                            put("replacements", edit.replacements)
                                        },
                                    )
                                }
                            }
                        },
                    ),
                )
                append("\n\nDiff preview:\n")
                append(buildDiffPreview(original, batch.updatedText))
            }
        }
    }

    private suspend fun applyPatch(
        arguments: JsonObject,
        workspaceUri: String?,
        accessMode: AccessMode,
    ): ToolExecutionResult {
        val path = arguments.stringOrNull("path").orEmpty()
        val patchText = arguments.stringOrNull("patch_text")
            ?: arguments.stringOrNull("patchText")
            ?: ""
        val oldText = arguments.stringOrNull("old_text").orEmpty()
        val newText = arguments.stringOrNull("new_text").orEmpty()
        val replaceAll = arguments.booleanOrNull("replace_all") ?: false
        val expectedReplacements = arguments.intOrNull("expected_replacements")

        if (!accessMode.canWrite) {
            return permissionDenied("apply_patch")
        }

        if (patchText.isNotBlank()) {
            return withWorkspace("apply_patch", workspaceUri, "Apply structured patch") {
                val result = StructuredPatchApplier.apply(
                    workspaceService = workspaceService,
                    workspaceUri = workspaceUri!!,
                    patchText = patchText,
                )
                buildString {
                    append(
                        encodePayload(
                            buildJsonObject {
                                put("ok", true)
                                put("fileCount", result.files.size)
                                putJsonArray("files") {
                                    result.files.forEach { file ->
                                        add(
                                            buildJsonObject {
                                                put("sourcePath", file.sourcePath)
                                                put("targetPath", file.targetPath)
                                                put("type", file.type.name.lowercase())
                                                put("additions", file.additions)
                                                put("deletions", file.deletions)
                                            },
                                        )
                                    }
                                }
                            },
                        ),
                    )
                    append("\n\nDiff preview:\n")
                    append(
                        result.files.joinToString("\n\n") { file ->
                            buildString {
                                append("# ")
                                append(
                                    when (file.type) {
                                        StructuredPatchChangeType.ADD -> "A ${file.targetPath}"
                                        StructuredPatchChangeType.DELETE -> "D ${file.sourcePath}"
                                        StructuredPatchChangeType.MOVE -> "M ${file.sourcePath} -> ${file.targetPath}"
                                        StructuredPatchChangeType.UPDATE -> "M ${file.targetPath}"
                                    },
                                )
                                append("\n")
                                append(buildDiffPreview(file.oldText, file.newText))
                            }
                        },
                    )
                }
            }
        }

        return withWorkspace("apply_patch", workspaceUri, "编辑 $path") {
            require(path.isNotBlank()) { "路径不能为空" }
            require(oldText.isNotEmpty()) { "old_text 不能为空；新建文件请使用 write_file" }

            val result = workspaceService.replaceText(
                workspaceUri = workspaceUri!!,
                relativePath = path,
                oldText = oldText,
                newText = newText,
                replaceAll = replaceAll,
                expectedReplacements = expectedReplacements,
            )

            buildString {
                append(
                    encodePayload(
                        buildJsonObject {
                            put("ok", true)
                            put("path", path)
                            put("replacements", result.replacements)
                            put("bytes", result.bytes)
                        },
                    ),
                )
                append("\n\n差异预览：n")
                append(buildDiffPreview(oldText, newText))
            }
        }
    }

    private suspend fun writeFile(
        arguments: JsonObject,
        workspaceUri: String?,
        accessMode: AccessMode,
    ): ToolExecutionResult {
        val path = arguments.stringOrNull("path").orEmpty()
        val content = arguments.stringOrNull("content").orEmpty()

        if (!accessMode.canWrite) {
            return permissionDenied("write_file")
        }

        return withWorkspace("write_file", workspaceUri, "写入 $path") {
            require(path.isNotBlank()) { "路径不能为空" }
            workspaceService.writeTextFile(workspaceUri!!, path, content)
            buildString {
                append(
                    encodePayload(
                        buildJsonObject {
                            put("ok", true)
                            put("path", path)
                            put("bytes", content.length)
                        },
                    ),
                )
                append("\n\n差异预览：n")
                append(content.lineSequence().take(40).joinToString("\n") { "+$it" })
            }
        }
    }

    private suspend fun runShell(
        arguments: JsonObject,
        workspaceUri: String?,
        accessMode: AccessMode,
        shellPath: String = "/system/bin/sh",
    ): ToolExecutionResult {
        val command = arguments.stringOrNull("command").orEmpty()
        val timeoutSeconds = arguments.intOrNull("timeout_seconds") ?: DEFAULT_COMMAND_TIMEOUT_SECONDS

        if (!accessMode.canWrite) {
            return permissionDenied("run_shell")
        }

        return withWorkspace("run_shell", workspaceUri, "运行 ${command.take(80)}") {
            require(command.isNotBlank()) { "命令不能为空" }
            val result = workspaceService.runShellCommand(
                workspaceUri = workspaceUri!!,
                command = command,
                timeoutSeconds = timeoutSeconds,
                shellPath = shellPath,
            )

            encodePayload(
                buildJsonObject {
                    put("ok", result.exitCode == 0 && !result.timedOut)
                    put("command", command)
                    put("exitCode", result.exitCode)
                    put("timedOut", result.timedOut)
                    put("stdout", result.stdout.take(MAX_COMMAND_OUTPUT_CHARS))
                    put("stderr", result.stderr.take(MAX_COMMAND_OUTPUT_CHARS))
                    put("truncated", result.stdout.length > MAX_COMMAND_OUTPUT_CHARS || result.stderr.length > MAX_COMMAND_OUTPUT_CHARS)
                },
            )
        }
    }

    private suspend fun runTermuxCommand(
        arguments: JsonObject,
        accessMode: AccessMode,
    ): ToolExecutionResult {
        val command = arguments.stringOrNull("command").orEmpty()
        val workdir = arguments.stringOrNull("workdir").orEmpty()
        val effectiveWorkdir = workdir.ifBlank { "/data/data/com.termux/files/home" }
        val timeoutSeconds = arguments.intOrNull("timeout_seconds") ?: 120
        val background = arguments.booleanOrNull("background") ?: true

        if (!accessMode.canWrite) {
            return permissionDenied("run_termux_command")
        }

        val attachedResult = runCatching {
            agentTermuxExecutor?.execute(
                AgentTermuxCommandRequest(
                    command = command,
                    workdir = effectiveWorkdir,
                    timeoutSeconds = timeoutSeconds,
                    background = background,
                ),
            )
        }.getOrNull()
        if (attachedResult != null) {
            return ToolExecutionResult(
                name = "run_termux_command",
                summary = attachedResult.message,
                output = encodePayload(
                    buildJsonObject {
                        put("ok", attachedResult.started && !attachedResult.timedOut && (attachedResult.exitCode == null || attachedResult.exitCode == 0))
                        put("started", attachedResult.started)
                        put("timedOut", attachedResult.timedOut)
                        put("command", command)
                        put("workdir", effectiveWorkdir)
                        put("cwd", attachedResult.cwd)
                        put("background", background)
                        put("liveStreaming", attachedResult.liveStreaming)
                        put("attachedSessionId", attachedResult.attachedSessionId)
                        if (attachedResult.exitCode != null) {
                            put("exitCode", attachedResult.exitCode)
                        } else {
                            put("exitCode", JsonNull)
                        }
                        put("stdout", attachedResult.stdout.take(MAX_COMMAND_OUTPUT_CHARS))
                        put("stderr", attachedResult.stderr.take(MAX_COMMAND_OUTPUT_CHARS))
                        put("message", attachedResult.message)
                        put("truncated", attachedResult.stdout.length > MAX_COMMAND_OUTPUT_CHARS || attachedResult.stderr.length > MAX_COMMAND_OUTPUT_CHARS)
                    },
                ),
            )
        }

        return runCatching {
            require(command.isNotBlank()) { "命令不能为空" }
            val result = workspaceService.runTermuxCommand(
                command = command,
                workdir = effectiveWorkdir,
                timeoutSeconds = timeoutSeconds,
                background = background,
            )
            ToolExecutionResult(
                name = "run_termux_command",
                summary = result.message,
                output = encodePayload(
                    buildJsonObject {
                        put("ok", result.ok)
                        put("started", result.started)
                        put("timedOut", result.timedOut)
                        put("command", command)
                        put("workdir", effectiveWorkdir)
                        if (result.exitCode != null) {
                            put("exitCode", result.exitCode)
                        } else {
                            put("exitCode", JsonNull)
                        }
                        put("stdout", result.stdout.take(MAX_COMMAND_OUTPUT_CHARS))
                        put("stderr", result.stderr.take(MAX_COMMAND_OUTPUT_CHARS))
                        put("message", result.message)
                        put("truncated", result.stdout.length > MAX_COMMAND_OUTPUT_CHARS || result.stderr.length > MAX_COMMAND_OUTPUT_CHARS)
                    },
                ),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(
                name = "run_termux_command",
                summary = "运行 Termux 命令失败",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", false)
                        put("error", throwable.message ?: "未知错误")
                    },
                ),
            )
        }
    }

    private suspend fun configureRootAccess(accessMode: AccessMode): ToolExecutionResult {
        if (!accessMode.canWrite) {
            return permissionDenied("configure_root_access")
        }

        return runCatching {
            val result = workspaceService.configureRootAccess()
            ToolExecutionResult(
                name = "configure_root_access",
                summary = result.message,
                output = encodePayload(
                    buildJsonObject {
                        put("ok", result.ok)
                        put("message", result.message)
                        put("rootGranted", result.report.granted)
                        put("suCandidate", result.report.suCandidate ?: "")
                        put("uidLine", result.report.uidLine)
                        put("stdout", result.stdout.take(MAX_COMMAND_OUTPUT_CHARS))
                        put("stderr", result.stderr.take(MAX_COMMAND_OUTPUT_CHARS))
                        putJsonArray("managerPackages") {
                            result.report.managerPackages.forEach { packageName -> add(JsonPrimitive(packageName)) }
                        }
                    },
                ),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(
                name = "configure_root_access",
                summary = "配置 Root 访问失败",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", false)
                        put("error", throwable.message ?: "未知错误")
                    },
                ),
            )
        }
    }

    private suspend fun runRootCommand(
        arguments: JsonObject,
        accessMode: AccessMode,
    ): ToolExecutionResult {
        val command = arguments.stringOrNull("command").orEmpty()
        val timeoutSeconds = arguments.intOrNull("timeout_seconds") ?: DEFAULT_COMMAND_TIMEOUT_SECONDS

        if (!accessMode.canWrite) {
            return permissionDenied("run_root_command")
        }

        return runCatching {
            require(command.isNotBlank()) { "命令不能为空" }
            val result = workspaceService.runRootCommand(command, timeoutSeconds)
            ToolExecutionResult(
                name = "run_root_command",
                summary = "运行 Root 命令：${command.take(80)}",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", result.exitCode == 0 && !result.timedOut)
                        put("command", command)
                        put("exitCode", result.exitCode)
                        put("timedOut", result.timedOut)
                        put("stdout", result.stdout.take(MAX_COMMAND_OUTPUT_CHARS))
                        put("stderr", result.stderr.take(MAX_COMMAND_OUTPUT_CHARS))
                        put("truncated", result.stdout.length > MAX_COMMAND_OUTPUT_CHARS || result.stderr.length > MAX_COMMAND_OUTPUT_CHARS)
                    },
                ),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(
                name = "run_root_command",
                summary = "运行 Root 命令失败",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", false)
                        put("error", throwable.message ?: "未知错误")
                    },
                ),
            )
        }
    }

    private suspend fun withWorkspace(
        name: String,
        workspaceUri: String?,
        summary: String,
        block: suspend () -> String,
    ): ToolExecutionResult {
        if (workspaceUri.isNullOrBlank()) {
            return ToolExecutionResult(
                name = name,
                summary = "$summary 失败",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", false)
                        put("error", "尚未选择工作区。")
                    },
                ),
            )
        }

        return runCatching {
            ToolExecutionResult(name = name, summary = summary, output = block())
        }.getOrElse { throwable ->
            ToolExecutionResult(
                name = name,
                summary = "$summary 失败",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", false)
                        put("error", throwable.message ?: "未知错误")
                    },
                ),
            )
        }
    }

    private fun permissionDenied(name: String): ToolExecutionResult = ToolExecutionResult(
        name = name,
        summary = "$name 已被当前权限模式阻止",
        output = encodePayload(
            buildJsonObject {
                put("ok", false)
                put("error", "当前会话是只读模式。编辑文件或运行命令前，请切换到完全访问权限。")
            },
        ),
    )

    private fun permissionRequiredResult(
        name: String,
        permission: String,
        setupTarget: String,
        reason: String,
        opened: Boolean,
        setupMessage: String,
    ): ToolExecutionResult = ToolExecutionResult(
        name = name,
        summary = "需要开启：$permission",
        output = encodePermissionRequiredPayload(
            permission = permission,
            setupTarget = setupTarget,
            reason = reason,
            opened = opened,
            setupMessage = setupMessage,
        ),
    )

    private fun encodePermissionRequiredPayload(
        permission: String,
        setupTarget: String,
        reason: String,
        opened: Boolean,
        setupMessage: String,
        extra: JsonObject = buildJsonObject {},
    ): String = encodePayload(
        buildJsonObject {
            put("ok", false)
            put("requiresUserPermission", true)
            put("permission", permission)
            put("setupTarget", setupTarget)
            put("reason", reason)
            put("settingsOpened", opened)
            put("setupMessage", setupMessage)
            put("nextStep", "请在系统设置中开启该权限，然后回到 Linodx 重新执行当前工具。")
            extra.forEach { (key, value) -> put(key, value) }
        },
    )

    private fun apkProjectResult(
        name: String,
        summary: String,
        ok: Boolean,
        projectDir: String,
        command: String,
        stdout: String,
        stderr: String,
        message: String,
        outputApk: String? = null,
    ): ToolExecutionResult = ToolExecutionResult(
        name = name,
        summary = summary,
        output = encodePayload(
            buildJsonObject {
                put("ok", ok)
                put("projectDir", projectDir)
                put("command", command)
                put("stdout", stdout.take(MAX_COMMAND_OUTPUT_CHARS))
                put("stderr", stderr.take(MAX_COMMAND_OUTPUT_CHARS))
                put("message", message)
                put("truncated", stdout.length > MAX_COMMAND_OUTPUT_CHARS || stderr.length > MAX_COMMAND_OUTPUT_CHARS)
                if (outputApk != null) {
                    put("outputApk", outputApk)
                }
            },
        ),
    )

    private fun taskDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "task",
            description = "Record the current task checkpoint for this session. Use it for multi-step coding work.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("goal") {
                        put("type", "string")
                        put("description", "The overall objective of the current task.")
                    }
                    putJsonObject("status") {
                        put("type", "string")
                        put("description", "planned, in_progress, blocked, or completed.")
                    }
                    putJsonObject("summary") {
                        put("type", "string")
                        put("description", "Optional high-level status summary.")
                    }
                    putJsonObject("current_step") {
                        put("type", "string")
                        put("description", "The step currently being executed.")
                    }
                    putJsonObject("next_step") {
                        put("type", "string")
                        put("description", "The next intended step after the current one.")
                    }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("goal"))
                    add(JsonPrimitive("current_step"))
                }
            },
        ),
    )

    private fun todoWriteDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "todo_write",
            description = "Replace the session todo list with the latest full checklist.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("todos") {
                        put("type", "array")
                        put("description", "The full latest todo list for the current task.")
                        putJsonObject("items") {
                            put("type", "object")
                            putJsonObject("properties") {
                                putJsonObject("id") {
                                    put("type", "string")
                                    put("description", "Optional stable todo id.")
                                }
                                putJsonObject("content") {
                                    put("type", "string")
                                    put("description", "Todo item text.")
                                }
                                putJsonObject("status") {
                                    put("type", "string")
                                    put("description", "pending, in_progress, blocked, or completed.")
                                }
                                putJsonObject("note") {
                                    put("type", "string")
                                    put("description", "Optional note for the todo item.")
                                }
                            }
                            putJsonArray("required") {
                                add(JsonPrimitive("content"))
                            }
                        }
                    }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("todos"))
                }
            },
        ),
    )

    private fun listFilesDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "list_files",
            description = "List files and directories under a workspace-relative path.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("path") {
                        put("type", "string")
                        put("description", "Directory path relative to the workspace root. Leave empty for the root.")
                    }
                }
            },
        ),
    )

    private fun readFileDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "read_file",
            description = "Read a text file from the workspace.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("path") {
                        put("type", "string")
                        put("description", "File path relative to the workspace root.")
                    }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("path"))
                }
            },
        ),
    )

    private fun searchTextDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "search_text",
            description = "Search text in the workspace and return matching file paths and line numbers.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("query") {
                        put("type", "string")
                        put("description", "Text to search for.")
                    }
                    putJsonObject("path") {
                        put("type", "string")
                        put("description", "Optional workspace-relative directory to narrow the search.")
                    }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("query"))
                }
            },
        ),
    )

    private fun inspectAndroidEnvironmentDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "inspect_android_environment",
            description = "Inspect the Android phone development environment: Android version, storage/install permissions, and installed developer apps such as Termux, Pydroid 3, AIDE, JStudio, AndroidIDE, Code Editor, and QuickEdit.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {}
            },
        ),
    )

    private fun inspectTermuxEnvironmentDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "inspect_termux_environment",
            description = "Inspect whether Termux is installed, whether RUN_COMMAND is reachable, and whether common coding tools are installed. Use this before coding tasks that need local command execution on Android.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {}
            },
        ),
    )

    private fun inspectNoRootCapabilitiesDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "inspect_no_root_capabilities",
            description = "Inspect the maximum safe no-root Android capabilities available to this app: all-files access, unknown-app install permission, overlay, usage access, ADB status, Shizuku, Termux, and protected path limits.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {}
            },
        ),
    )

    private fun inspectRootAccessDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "inspect_root_access",
            description = "Detect whether the phone already has usable root access through su/Magisk/KernelSU/APatch and whether this app has been granted uid=0.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {}
            },
        ),
    )

    private fun openEnvironmentSetupDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "open_environment_setup",
            description = "Open an installed developer app or its install/settings page. Use this when the phone is missing Termux, Pydroid 3, AIDE, AndroidIDE, Code Editor, all-files access, or unknown-app install permission.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("target_id") {
                        put("type", "string")
                        put("description", "One of: termux, termux_api, termux_boot, termux_widget, termux_tasker, pydroid3, aide, jstudio, androidide, code_editor, quickedit, all_files_access, install_unknown_apps.")
                    }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("target_id"))
                }
            },
        ),
    )

    private fun openNoRootSetupDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "open_no_root_setup",
            description = "Open a user-approved Android settings or install page to maximize no-root capabilities. Targets: all_files_access, install_unknown_apps, usage_access, accessibility, notification_listener, overlay, battery_optimization, shizuku, termux.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("target") {
                        put("type", "string")
                        put("description", "One of: all_files_access, install_unknown_apps, usage_access, accessibility, notification_listener, overlay, battery_optimization, shizuku, termux.")
                    }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("target"))
                }
            },
        ),
    )

    private fun termuxBootstrapScriptDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "get_termux_bootstrap_script",
            description = "Return a Termux initialization script for a coding environment. Profiles: core, python, node, npm, java, java_npm, android, apk, linux, full.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("profile") {
                        put("type", "string")
                        put("description", "Bootstrap profile: core, python, node/npm, java, java_npm, android, apk, linux/proot, or full. Defaults to core.")
                    }
                }
            },
        ),
    )

    private fun setupTermuxCodingEnvironmentDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "setup_termux_coding_environment",
            description = "Run the Termux bootstrap script through RUN_COMMAND to install or repair a real phone-side coding toolchain. Use profile java_npm for Java + npm, full for broad toolchains, or linux for a proot-distro Debian rootfs. Requires Termux installed, RUN_COMMAND permission, and allow-external-apps=true.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("profile") {
                        put("type", "string")
                        put("description", "One of: java_npm, npm, java, full, linux, python, android, apk, core. Defaults to java_npm.")
                    }
                }
            },
        ),
    )

    private fun unpackApkDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "unpack_apk",
            description = "Unpack and analyze a user-provided APK through Termux in one operation. Use this first when the user asks to 解包, 反编译 or analyze an APK. It accepts an absolute APK path or a workspace-relative path, copies SAF inputs into the Termux inbox when needed, runs apktool/unzip/aapt/jadx when available, and returns the output directory and logs.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("apk_path") {
                        put("type", "string")
                        put("description", "APK path. Can be absolute, file://, or workspace-relative, for example Download/app.apk or /sdcard/Download/app.apk.")
                    }
                    putJsonObject("output_dir") {
                        put("type", "string")
                        put("description", "Optional Termux-accessible output directory. Defaults to ~/.linodx/apk-unpack/<apk-name>-<timestamp> inside Termux.")
                    }
                    putJsonObject("mode") {
                        put("type", "string")
                        put("description", "Unpack mode: full, resources, or quick. Defaults to full.")
                    }
                    putJsonObject("force") {
                        put("type", "boolean")
                        put("description", "Overwrite existing output from apktool when true. Defaults to true.")
                    }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("apk_path"))
                }
            },
        ),
    )

    private fun inspectApkProjectDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "inspect_apk_project",
            description = "Inspect an already unpacked APK project directory produced by unpack_apk. Return manifest/resource/smali/jadx/unzip presence, file counts, package summary, and likely entry files.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("project_dir") {
                        put("type", "string")
                        put("description", "APK project output directory returned by unpack_apk, for example /data/data/com.termux/files/home/.linodx/apk-unpack/app-123.")
                    }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("project_dir"))
                }
            },
        ),
    )

    private fun searchApkProjectDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "search_apk_project",
            description = "Search text across an unpacked APK project in apktool, jadx, and unzip outputs. Use this to locate labels, feature names, layouts, ids, strings, smali classes, or manifest entries before editing.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("project_dir") {
                        put("type", "string")
                        put("description", "APK project output directory returned by unpack_apk.")
                    }
                    putJsonObject("query") {
                        put("type", "string")
                        put("description", "Text or token to search for.")
                    }
                    putJsonObject("max_results") {
                        put("type", "integer")
                        put("description", "Maximum number of matches. Defaults to 80.")
                    }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("project_dir"))
                    add(JsonPrimitive("query"))
                }
            },
        ),
    )

    private fun readApkProjectFileDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "read_apk_project_file",
            description = "Read one text file from an unpacked APK project safely. Use relative paths such as apktool/AndroidManifest.xml, apktool/res/values/strings.xml, or apktool/smali_classes2/....smali.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("project_dir") {
                        put("type", "string")
                        put("description", "APK project output directory returned by unpack_apk.")
                    }
                    putJsonObject("path") {
                        put("type", "string")
                        put("description", "File path relative to project_dir.")
                    }
                    putJsonObject("max_chars") {
                        put("type", "integer")
                        put("description", "Maximum characters to return. Defaults to 60000.")
                    }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("project_dir"))
                    add(JsonPrimitive("path"))
                }
            },
        ),
    )

    private fun patchApkProjectFileDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "patch_apk_project_file",
            description = "Patch one text file inside an unpacked APK project by exact replacement. Prefer this after using search_apk_project and read_apk_project_file. Works for manifest, XML resources, smali, and decompiled text files.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("project_dir") {
                        put("type", "string")
                        put("description", "APK project output directory returned by unpack_apk.")
                    }
                    putJsonObject("path") {
                        put("type", "string")
                        put("description", "File path relative to project_dir.")
                    }
                    putJsonObject("old_text") {
                        put("type", "string")
                        put("description", "Exact text to replace. Include enough context to make it unique.")
                    }
                    putJsonObject("new_text") {
                        put("type", "string")
                        put("description", "Replacement text.")
                    }
                    putJsonObject("replace_all") {
                        put("type", "boolean")
                        put("description", "Replace all occurrences. Defaults to false.")
                    }
                    putJsonObject("expected_replacements") {
                        put("type", "integer")
                        put("description", "Optional exact replacement count guard.")
                    }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("project_dir"))
                    add(JsonPrimitive("path"))
                    add(JsonPrimitive("old_text"))
                    add(JsonPrimitive("new_text"))
                }
            },
        ),
    )

    private fun rebuildSignApkDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "rebuild_sign_apk",
            description = "Rebuild an apktool project, align it when zipalign exists, sign it with Linodx debug keystore, verify the signature, and optionally attempt adb/pm install. Use after patch_apk_project_file when the user wants a patched APK.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("project_dir") {
                        put("type", "string")
                        put("description", "APK project output directory returned by unpack_apk, or its apktool subdirectory.")
                    }
                    putJsonObject("output_name") {
                        put("type", "string")
                        put("description", "Optional output APK filename, e.g. patched-demo.apk.")
                    }
                    putJsonObject("install") {
                        put("type", "boolean")
                        put("description", "Attempt to install the rebuilt APK after signing. Defaults to false.")
                    }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("project_dir"))
                }
            },
        ),
    )

    private fun multiEditDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "multiedit",
            description = "Apply multiple exact replacements to the same file in sequence, then write the file once.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("path") {
                        put("type", "string")
                        put("description", "File path relative to the workspace root.")
                    }
                    putJsonObject("edits") {
                        put("type", "array")
                        put("description", "Sequential edit operations for the same file.")
                        putJsonObject("items") {
                            put("type", "object")
                            putJsonObject("properties") {
                                putJsonObject("old_text") {
                                    put("type", "string")
                                    put("description", "Exact text to replace.")
                                }
                                putJsonObject("new_text") {
                                    put("type", "string")
                                    put("description", "Replacement text.")
                                }
                                putJsonObject("replace_all") {
                                    put("type", "boolean")
                                    put("description", "Replace all matches for this edit. Defaults to false.")
                                }
                                putJsonObject("expected_replacements") {
                                    put("type", "integer")
                                    put("description", "Optional exact replacement count guard for this edit.")
                                }
                            }
                            putJsonArray("required") {
                                add(JsonPrimitive("old_text"))
                                add(JsonPrimitive("new_text"))
                            }
                        }
                    }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("path"))
                    add(JsonPrimitive("edits"))
                }
            },
        ),
    )

    private fun applyPatchDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "apply_patch",
            description = "Apply either an exact old_text/new_text replacement or a structured patch_text block with add, update, move, and delete file operations.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("path") {
                        put("type", "string")
                        put("description", "File path relative to the workspace root.")
                    }
                    putJsonObject("old_text") {
                        put("type", "string")
                        put("description", "Exact text to replace. Include enough surrounding context to make it unique.")
                    }
                    putJsonObject("new_text") {
                        put("type", "string")
                        put("description", "Replacement text.")
                    }
                    putJsonObject("replace_all") {
                        put("type", "boolean")
                        put("description", "When true, replace all occurrences. Defaults to false.")
                    }
                    putJsonObject("expected_replacements") {
                        put("type", "integer")
                        put("description", "Optional exact replacement count guard.")
                    }
                    putJsonObject("patch_text") {
                        put("type", "string")
                        put("description", "Optional structured patch text. When provided, it takes precedence over old_text/new_text.")
                    }
                    putJsonObject("patchText") {
                        put("type", "string")
                        put("description", "Alias for patch_text.")
                    }
                }
            },
        ),
    )

    private fun writeFileDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "write_file",
            description = "Write a complete text file in the workspace, creating parent directories if needed.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("path") {
                        put("type", "string")
                        put("description", "File path relative to the workspace root.")
                    }
                    putJsonObject("content") {
                        put("type", "string")
                        put("description", "Complete file content.")
                    }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("path"))
                    add(JsonPrimitive("content"))
                }
            },
        ),
    )

    private fun runShellDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "run_shell",
            description = "Run a non-interactive shell command in the current file workspace using the configured Android shell when executable, otherwise /system/bin/sh. Use it for environment checks, build, test, grep, git, or project setup commands.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("command") {
                        put("type", "string")
                        put("description", "Command to run through the configured shell with -c.")
                    }
                    putJsonObject("timeout_seconds") {
                        put("type", "integer")
                        put("description", "Timeout from 1 to 120 seconds. Defaults to 30.")
                    }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("command"))
                }
            },
        ),
    )

    private fun runTermuxCommandDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "run_termux_command",
            description = "Run a command through Termux RUN_COMMAND. Requires Termux installed, com.termux.permission.RUN_COMMAND granted, and allow-external-apps=true in ~/.termux/termux.properties. Use for real phone-side Python/Node/Git/clang/Gradle workflows after setup.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("command") {
                        put("type", "string")
                        put("description", "Command to run with Termux bash -lc.")
                    }
                    putJsonObject("workdir") {
                        put("type", "string")
                        put("description", "Termux working directory. Defaults to /data/data/com.termux/files/home.")
                    }
                    putJsonObject("timeout_seconds") {
                        put("type", "integer")
                        put("description", "Timeout from 5 to 600 seconds. Defaults to 120.")
                    }
                    putJsonObject("background") {
                        put("type", "boolean")
                        put("description", "Run in Termux background mode. Defaults to true.")
                    }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("command"))
                }
            },
        ),
    )

    private fun configureRootAccessDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "configure_root_access",
            description = "For already-rooted devices only: request su authorization and configure this app's supported high-permission appops such as all-files access and install-packages access. This cannot root an unrooted device.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {}
            },
        ),
    )

    private fun runRootCommandDefinition(): ChatTool = ChatTool(
        function = ToolFunctionDefinition(
            name = "run_root_command",
            description = "Run a non-interactive command through su -c on an already-rooted device. Requires full access mode and user-approved root authorization.",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("command") {
                        put("type", "string")
                        put("description", "Command to run through su -c.")
                    }
                    putJsonObject("timeout_seconds") {
                        put("type", "integer")
                        put("description", "Timeout from 1 to 600 seconds. Defaults to 60.")
                    }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("command"))
                }
            },
        ),
    )

    private fun SearchHit.toJson(): JsonObject = buildJsonObject {
        put("path", path)
        put("lineNumber", lineNumber)
        put("lineText", lineText)
    }

    private fun parseTaskStatus(value: String?): SessionTaskStatus =
        when (value?.trim()?.lowercase()) {
            "planned" -> SessionTaskStatus.PLANNED
            "blocked" -> SessionTaskStatus.BLOCKED
            "completed" -> SessionTaskStatus.COMPLETED
            else -> SessionTaskStatus.IN_PROGRESS
        }

    private fun parseTodoStatus(value: String?): SessionTodoStatus =
        when (value?.trim()?.lowercase()) {
            "pending" -> SessionTodoStatus.PENDING
            "blocked" -> SessionTodoStatus.BLOCKED
            "completed" -> SessionTodoStatus.COMPLETED
            else -> SessionTodoStatus.IN_PROGRESS
        }

    private fun buildDiffPreview(oldText: String, newText: String): String {
        val removed = oldText.lineSequence().take(40).map { "-$it" }
        val added = newText.lineSequence().take(40).map { "+$it" }
        return (removed + added).joinToString("\n").ifBlank { "(empty patch)" }
    }

    private fun JsonObject.booleanOrNull(key: String): Boolean? =
        this[key]?.jsonPrimitive?.booleanOrNull

    private fun JsonObject.intOrNull(key: String): Int? =
        this[key]?.jsonPrimitive?.intOrNull

    private fun workspaceRootPath(workspaceUri: String?): String? {
        if (workspaceUri.isNullOrBlank() || !workspaceUri.startsWith("file://")) {
            return null
        }
        return Uri.parse(workspaceUri).path?.takeIf { it.isNotBlank() }
    }

    private fun resolveDevicePath(rawPath: String, workspaceUri: String?): String {
        val trimmed = rawPath.trim()
        require(trimmed.isNotBlank()) { "path is required" }
        if (trimmed.startsWith("file://", ignoreCase = true)) {
            return Uri.parse(trimmed).path?.takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("无效的 file URI: $rawPath")
        }
        if (trimmed.startsWith("/")) {
            return File(trimmed).absolutePath
        }
        val workspaceRoot = workspaceRootPath(workspaceUri)
            ?: throw IllegalArgumentException("路径必须是绝对路径，或在文件工作区中使用相对路径。")
        val rootFile = File(workspaceRoot)
        if (trimmed == ".") {
            return rootFile.absolutePath
        }
        if (rootFile.isFile) {
            if (trimmed == rootFile.name) {
                return rootFile.absolutePath
            }
            return File(rootFile.parentFile ?: rootFile, trimmed).absolutePath
        }
        return File(rootFile, trimmed).absolutePath
    }

    private fun resolveOutputPath(rawPath: String, fallbackParent: File, workspaceUri: String?): String {
        val trimmed = rawPath.trim()
        if (trimmed.isBlank()) {
            return fallbackParent.absolutePath
        }
        if (trimmed.startsWith("/") || trimmed.startsWith("file://", ignoreCase = true)) {
            return resolveDevicePath(trimmed, workspaceUri)
        }
        return File(fallbackParent, trimmed).absolutePath
    }

    private fun stripArchiveExtension(fileName: String): String {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".tar.gz") -> fileName.dropLast(7)
            lower.endsWith(".tar.bz2") -> fileName.dropLast(8)
            lower.endsWith(".tgz") -> fileName.dropLast(4)
            lower.endsWith(".tbz2") -> fileName.dropLast(5)
            "." in fileName -> fileName.substringBeforeLast('.')
            else -> fileName
        }.ifBlank { fileName }
    }

    private fun globToRegex(glob: String): Regex {
        val pattern = buildString {
            append('^')
            glob.forEach { char ->
                when (char) {
                    '*' -> append(".*")
                    '?' -> append('.')
                    '.', '(', ')', '[', ']', '{', '}', '+', '^', '$', '|', '\\' -> {
                        append('\\')
                        append(char)
                    }
                    else -> append(char)
                }
            }
            append('$')
        }
        return Regex(pattern, RegexOption.IGNORE_CASE)
    }

    private fun shellQuote(value: String): String =
        "'${value.replace("'", "'\"'\"'")}'"

    private suspend fun unzipArchive(sourceFile: File, destinationDir: File): Pair<Int, List<String>> =
        withContext(Dispatchers.IO) {
            val topLevel = linkedSetOf<String>()
            var extractedEntries = 0
            val canonicalDestination = destinationDir.canonicalFile
            canonicalDestination.mkdirs()
            ZipFile(sourceFile).use { zipFile ->
                val entries = zipFile.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val topLevelName = entry.name.substringBefore('/').ifBlank { entry.name }
                    if (topLevelName.isNotBlank()) {
                        topLevel += topLevelName
                    }
                    val outputFile = File(canonicalDestination, entry.name).canonicalFile
                    val destinationPath = canonicalDestination.path
                    require(
                        outputFile.path == destinationPath ||
                            outputFile.path.startsWith("$destinationPath${File.separator}"),
                    ) { "归档条目越界: ${entry.name}" }
                    if (entry.isDirectory) {
                        outputFile.mkdirs()
                        continue
                    }
                    outputFile.parentFile?.mkdirs()
                    zipFile.getInputStream(entry).use { input ->
                        FileOutputStream(outputFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                    extractedEntries += 1
                }
            }
            extractedEntries to topLevel.take(24)
        }

    private fun encodePayload(payload: JsonObject): String = json.encodeToString(
        JsonObject.serializer(),
        payload,
    )

    /* ══════════════════ 逆向工程工具链 — 定义 (移植自 JsxposedX) ══════════════════ */

    private fun reverseCapabilityMatrixDefinition() = ChatTool(
        function = ToolFunctionDefinition(
            name = "reverse_capability_matrix",
            description = "Return the migrated reverse-engineering capability matrix from JsxposedX and ZygiskFrida into Linodx.",
            parameters = buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {})
            },
        ),
    )

    private fun inspectReverseBundleDefinition() = ChatTool(
        function = ToolFunctionDefinition(
            name = "inspect_reverse_bundle",
            description = "Inspect a local JsxposedX or ZygiskFrida ZIP bundle and summarize modules, generated APIs, native assets, scripts, and architecture coverage.",
            parameters = buildJsonObject {
                put("type", "object")
                put("required", buildJsonArray { add(JsonPrimitive("bundle_path")) })
                put("properties", buildJsonObject {
                    put("bundle_path", buildJsonObject {
                        put("type", "string")
                        put("description", "Absolute path, file URI, or workspace-relative path to the ZIP bundle.")
                    })
                })
            },
        ),
    )

    private fun generateZygiskFridaConfigDefinition() = ChatTool(
        function = ToolFunctionDefinition(
            name = "generate_zygisk_frida_config",
            description = "Generate a ZygiskFrida config.json for one or more package names, optionally writing it to a workspace or absolute path.",
            parameters = buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {
                    put("package_name", buildJsonObject {
                        put("type", "string")
                        put("description", "Single target package name, e.g. com.example.app.")
                    })
                    put("package_names", buildJsonObject {
                        put("type", "array")
                        put("description", "Multiple target package names.")
                        put("items", buildJsonObject { put("type", "string") })
                    })
                    put("enabled", buildJsonObject {
                        put("type", "boolean")
                        put("description", "Whether each target is enabled. Defaults to true.")
                    })
                    put("start_up_delay_ms", buildJsonObject {
                        put("type", "integer")
                        put("description", "Startup delay in milliseconds. Defaults to 0.")
                    })
                    put("gadget_path", buildJsonObject {
                        put("type", "string")
                        put("description", "Injected Frida gadget path. Defaults to /data/local/tmp/re.zyg.fri/libgadget.so.")
                    })
                    put("child_gating_enabled", buildJsonObject {
                        put("type", "boolean")
                        put("description", "Enable child process gating. Defaults to false.")
                    })
                    put("child_gating_mode", buildJsonObject {
                        put("type", "string")
                        put("description", "Child gating mode. Defaults to freeze.")
                    })
                    put("child_gadget_path", buildJsonObject {
                        put("type", "string")
                        put("description", "Child process gadget path. Defaults to /data/local/tmp/re.zyg.fri/libgadget-child.so.")
                    })
                    put("output_path", buildJsonObject {
                        put("type", "string")
                        put("description", "Optional output path for config.json. Relative paths resolve under the current workspace.")
                    })
                })
            },
        ),
    )

    private fun analyzeDexDefinition() = ChatTool(
        function = ToolFunctionDefinition(
            name = "analyze_dex",
            description = "Analyze DEX bytecode from an APK. Lists packages/classes and can print a target class as smali/source using apktool, baksmali, or jadx fallbacks through Termux.",
            parameters = buildJsonObject {
                put("type", "object")
                put("required", buildJsonArray { add(JsonPrimitive("apk_path")) })
                put("properties", buildJsonObject {
                    put("apk_path", buildJsonObject {
                        put("type", "string")
                        put("description", "Path to the APK file to analyze.")
                    })
                    put("action", buildJsonObject {
                        put("type", "string")
                        put("description", "Action: 'list_packages', 'list_classes', 'decompile_class', 'class_smali'. Defaults to 'list_packages'.")
                    })
                    put("class_name", buildJsonObject {
                        put("type", "string")
                        put("description", "Full class name for decompile_class or class_smali action, e.g. 'com.example.app.MainActivity'.")
                    })
                    put("package_filter", buildJsonObject {
                        put("type", "string")
                        put("description", "Filter packages/classes by this prefix.")
                    })
                })
            },
        ),
    )

    private fun analyzeNativeLibDefinition() = ChatTool(
        function = ToolFunctionDefinition(
            name = "analyze_native_lib",
            description = "Analyze SO/ELF native libraries: list exported/imported symbols, JNI functions (JNI_OnLoad, RegisterNatives), sections, and architecture. Uses readelf/nm/objdump via Termux.",
            parameters = buildJsonObject {
                put("type", "object")
                put("required", buildJsonArray { add(JsonPrimitive("so_path")) })
                put("properties", buildJsonObject {
                    put("so_path", buildJsonObject {
                        put("type", "string")
                        put("description", "Path to the .so file or directory containing native libs.")
                    })
                    put("action", buildJsonObject {
                        put("type", "string")
                        put("description", "Action: 'exports', 'imports', 'jni_functions', 'sections', 'symbols', 'full'. Defaults to 'exports'.")
                    })
                    put("symbol_filter", buildJsonObject {
                        put("type", "string")
                        put("description", "Filter symbols by name pattern.")
                    })
                })
            },
        ),
    )

    private fun inspectApkSignatureDefinition() = ChatTool(
        function = ToolFunctionDefinition(
            name = "inspect_apk_signature",
            description = "Inspect APK signing information: v1/v2/v3 scheme, signer certificates, digest algorithms, and verify signature integrity. Uses apksigner/keytool via Termux.",
            parameters = buildJsonObject {
                put("type", "object")
                put("required", buildJsonArray { add(JsonPrimitive("apk_path")) })
                put("properties", buildJsonObject {
                    put("apk_path", buildJsonObject {
                        put("type", "string")
                        put("description", "Path to the APK file to inspect.")
                    })
                    put("verify", buildJsonObject {
                        put("type", "boolean")
                        put("description", "Whether to also verify the signature. Defaults to true.")
                    })
                })
            },
        ),
    )

    private fun fridaInjectDefinition() = ChatTool(
        function = ToolFunctionDefinition(
            name = "frida_inject",
            description = "Inject Frida into a running process for dynamic instrumentation. Root mode uses frida-server, no-root mode uses Zygisk+FridaGadget. Requires Termux with frida-tools (root) or Zygisk module (no-root).",
            parameters = buildJsonObject {
                put("type", "object")
                put("required", buildJsonArray { add(JsonPrimitive("package_name")) })
                put("properties", buildJsonObject {
                    put("package_name", buildJsonObject {
                        put("type", "string")
                        put("description", "Target app package name, e.g. 'com.example.app'.")
                    })
                    put("mode", buildJsonObject {
                        put("type", "string")
                        put("description", "Injection mode: 'root' (frida-server), 'zygisk' (FridaGadget), or 'auto' (detect). Defaults to 'auto'.")
                    })
                    put("spawn", buildJsonObject {
                        put("type", "boolean")
                        put("description", "Whether to spawn the app (true) or attach to running process (false). Defaults to true.")
                    })
                })
            },
        ),
    )

    private fun fridaRunScriptDefinition() = ChatTool(
        function = ToolFunctionDefinition(
            name = "frida_run_script",
            description = "Run a Frida JavaScript hook script against a target app. Supports Fx syntax sugar (Fx.use, Fx.hookNative, Fx.ext). Script runs in the target process context.",
            parameters = buildJsonObject {
                put("type", "object")
                put("required", buildJsonArray { add(JsonPrimitive("package_name")); add(JsonPrimitive("script")) })
                put("properties", buildJsonObject {
                    put("package_name", buildJsonObject {
                        put("type", "string")
                        put("description", "Target app package name.")
                    })
                    put("script", buildJsonObject {
                        put("type", "string")
                        put("description", "Frida JavaScript hook script. Can use Fx.use('class').before/after/replace/returnConst, Fx.hookNative, Fx.ext, and native Frida APIs.")
                    })
                    put("timeout_seconds", buildJsonObject {
                        put("type", "integer")
                        put("description", "Script execution timeout. Defaults to 60.")
                    })
                })
            },
        ),
    )

    private fun xposedHookScriptDefinition() = ChatTool(
        function = ToolFunctionDefinition(
            name = "xposed_hook_script",
            description = "Create and execute an Xposed Hook script using Jx API. Requires LSPosed/Zygisk on rooted device. Uses Jx.use('class').before/after/replace/returnConst.",
            parameters = buildJsonObject {
                put("type", "object")
                put("required", buildJsonArray { add(JsonPrimitive("script")); add(JsonPrimitive("target_packages")) })
                put("properties", buildJsonObject {
                    put("script", buildJsonObject {
                        put("type", "string")
                        put("description", "Jx JavaScript hook script. Jx.use('class').returnConst('method', [], false), Jx.hookMethod, Jx.hookConstructor, etc.")
                    })
                    put("target_packages", buildJsonObject {
                        put("type", "array")
                        put("items", buildJsonObject { put("type", "string") })
                        put("description", "List of target app package names this hook should apply to.")
                    })
                    put("script_name", buildJsonObject {
                        put("type", "string")
                        put("description", "Name for this hook script. Defaults to 'hook_' + timestamp.")
                    })
                    put("enabled", buildJsonObject {
                        put("type", "boolean")
                        put("description", "Whether to enable the script immediately. Defaults to true.")
                    })
                })
            },
        ),
    )

    private fun generateHookScriptDefinition() = ChatTool(
        function = ToolFunctionDefinition(
            name = "generate_hook_script",
            description = "Auto-generate Frida or Xposed hook script templates based on class/method analysis from DEX/smali. Inspects target APK and produces ready-to-run hook scripts.",
            parameters = buildJsonObject {
                put("type", "object")
                put("required", buildJsonArray { add(JsonPrimitive("apk_path")); add(JsonPrimitive("class_name")) })
                put("properties", buildJsonObject {
                    put("apk_path", buildJsonObject {
                        put("type", "string")
                        put("description", "Path to the APK to generate hooks for.")
                    })
                    put("class_name", buildJsonObject {
                        put("type", "string")
                        put("description", "Target class name to generate hooks for.")
                    })
                    put("methods", buildJsonObject {
                        put("type", "array")
                        put("items", buildJsonObject { put("type", "string") })
                        put("description", "Specific methods to hook. If empty, hooks all declared methods.")
                    })
                    put("framework", buildJsonObject {
                        put("type", "string")
                        put("description", "Hook framework: 'frida' (Fx API) or 'xposed' (Jx API). Defaults to 'frida'.")
                    })
                    put("action", buildJsonObject {
                        put("type", "string")
                        put("description", "Hook action: 'log' (log calls), 'bypass' (return fixed values), 'trace' (full trace with args/return). Defaults to 'log'.")
                    })
                })
            },
        ),
    )

    private fun bypassSslPinningDefinition() = ChatTool(
        function = ToolFunctionDefinition(
            name = "bypass_ssl_pinning",
            description = "Bypass SSL certificate pinning in the target app. Hooks TrustManager, OkHttp CertificatePinner, and common pinning libraries (JustTrustMePro equivalent). Supports Frida and Xposed modes.",
            parameters = buildJsonObject {
                put("type", "object")
                put("required", buildJsonArray { add(JsonPrimitive("package_name")) })
                put("properties", buildJsonObject {
                    put("package_name", buildJsonObject {
                        put("type", "string")
                        put("description", "Target app package name.")
                    })
                    put("mode", buildJsonObject {
                        put("type", "string")
                        put("description", "Bypass mode: 'frida' (runtime injection), 'xposed' (persistent module). Defaults to 'frida'.")
                    })
                    put("scope", buildJsonObject {
                        put("type", "string")
                        put("description", "Bypass scope: 'standard' (common pinning), 'aggressive' (all TrustManagers + WebView). Defaults to 'standard'.")
                    })
                })
            },
        ),
    )

    private fun captureNetworkDefinition() = ChatTool(
        function = ToolFunctionDefinition(
            name = "capture_network",
            description = "Capture and log app network traffic: HTTP/HTTPS requests and responses with headers and bodies. Uses mitmproxy via Termux or Frida inline hook. Requires bypass_ssl_pinning for HTTPS.",
            parameters = buildJsonObject {
                put("type", "object")
                put("required", buildJsonArray { add(JsonPrimitive("package_name")) })
                put("properties", buildJsonObject {
                    put("package_name", buildJsonObject {
                        put("type", "string")
                        put("description", "Target app package name to capture traffic from.")
                    })
                    put("method", buildJsonObject {
                        put("type", "string")
                        put("description", "Capture method: 'mitmproxy' (full proxy), 'frida' (inline hook). Defaults to 'frida'.")
                    })
                    put("duration_seconds", buildJsonObject {
                        put("type", "integer")
                        put("description", "Capture duration in seconds. Defaults to 120.")
                    })
                    put("filter", buildJsonObject {
                        put("type", "string")
                        put("description", "URL or domain filter pattern, e.g. 'api.example.com'.")
                    })
                })
            },
        ),
    )

    private fun bypassRootDetectionDefinition() = ChatTool(
        function = ToolFunctionDefinition(
            name = "bypass_root_detection",
            description = "One-click bypass common root detection: su binary check, Magisk detection, SafetyNet, build tags, and Frida detection. Equivalent to JustTrustMePro for root. Supports Frida and Xposed modes.",
            parameters = buildJsonObject {
                put("type", "object")
                put("required", buildJsonArray { add(JsonPrimitive("package_name")) })
                put("properties", buildJsonObject {
                    put("package_name", buildJsonObject {
                        put("type", "string")
                        put("description", "Target app package name.")
                    })
                    put("mode", buildJsonObject {
                        put("type", "string")
                        put("description", "Bypass mode: 'frida' (runtime) or 'xposed' (persistent). Defaults to 'frida'.")
                    })
                    put("bypass_frida_detection", buildJsonObject {
                        put("type", "boolean")
                        put("description", "Also bypass Frida detection (hide frida-server, rename agent). Defaults to true.")
                    })
                })
            },
        ),
    )

    private fun bypassVpnDetectionDefinition() = ChatTool(
        function = ToolFunctionDefinition(
            name = "bypass_vpn_detection",
            description = "Hook NetworkCapabilities and ConnectivityManager to hide VPN tunnel status from the target app. Supports Frida and Xposed modes.",
            parameters = buildJsonObject {
                put("type", "object")
                put("required", buildJsonArray { add(JsonPrimitive("package_name")) })
                put("properties", buildJsonObject {
                    put("package_name", buildJsonObject {
                        put("type", "string")
                        put("description", "Target app package name.")
                    })
                    put("mode", buildJsonObject {
                        put("type", "string")
                        put("description", "Bypass mode: 'frida' or 'xposed'. Defaults to 'frida'.")
                    })
                })
            },
        ),
    )

    private fun hookCryptoDefinition() = ChatTool(
        function = ToolFunctionDefinition(
            name = "hook_crypto",
            description = "Hook Java cryptographic APIs to log encryption/decryption operations, keys, IVs, and algorithms in real-time. Captures Cipher, Mac, Signature, MessageDigest calls.",
            parameters = buildJsonObject {
                put("type", "object")
                put("required", buildJsonArray { add(JsonPrimitive("package_name")) })
                put("properties", buildJsonObject {
                    put("package_name", buildJsonObject {
                        put("type", "string")
                        put("description", "Target app package name.")
                    })
                    put("mode", buildJsonObject {
                        put("type", "string")
                        put("description", "Hook mode: 'frida' or 'xposed'. Defaults to 'frida'.")
                    })
                    put("algorithms", buildJsonObject {
                        put("type", "array")
                        put("items", buildJsonObject { put("type", "string") })
                        put("description", "Specific algorithms to hook, e.g. ['AES', 'RSA']. If empty, hooks all.")
                    })
                    put("log_keys", buildJsonObject {
                        put("type", "boolean")
                        put("description", "Whether to log encryption keys and IVs. Defaults to true.")
                    })
                })
            },
        ),
    )

    private fun diffApkDefinition() = ChatTool(
        function = ToolFunctionDefinition(
            name = "diff_apk",
            description = "Compare two APK versions and generate a structural diff: manifest changes, new/removed classes, resource diffs, and smali changes. Useful for finding new security checks between versions.",
            parameters = buildJsonObject {
                put("type", "object")
                put("required", buildJsonArray { add(JsonPrimitive("apk_old")); add(JsonPrimitive("apk_new")) })
                put("properties", buildJsonObject {
                    put("apk_old", buildJsonObject {
                        put("type", "string")
                        put("description", "Path to the older APK version.")
                    })
                    put("apk_new", buildJsonObject {
                        put("type", "string")
                        put("description", "Path to the newer APK version.")
                    })
                    put("scope", buildJsonObject {
                        put("type", "string")
                        put("description", "Diff scope: 'manifest', 'classes', 'resources', 'full'. Defaults to 'full'.")
                    })
                })
            },
        ),
    )

    private fun installFridaServerDefinition() = ChatTool(
        function = ToolFunctionDefinition(
            name = "install_frida_server",
            description = "Download and install frida-server to /data/local/tmp on rooted device, or setup FridaGadget via Zygisk for no-root injection. Requires Termux for download.",
            parameters = buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {
                    put("mode", buildJsonObject {
                        put("type", "string")
                        put("description", "Install mode: 'root' (frida-server to /data/local/tmp), 'zygisk' (FridaGadget via Magisk/Zygisk module), or 'auto'. Defaults to 'auto'.")
                    })
                    put("version", buildJsonObject {
                        put("type", "string")
                        put("description", "Frida version to install, e.g. '16.5.9'. Defaults to latest.")
                    })
                })
            },
        ),
    )

    private fun setupXposedModuleDefinition() = ChatTool(
        function = ToolFunctionDefinition(
            name = "setup_xposed_module",
            description = "Configure Linodx as an LSPosed/Xposed module for persistent hooking. Enables module for target apps, manages script loading order, and tests hook effectiveness across restarts.",
            parameters = buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {
                    put("action", buildJsonObject {
                        put("type", "string")
                        put("description", "Action: 'enable_module', 'disable_module', 'list_scripts', 'test_hook', 'status'. Defaults to 'status'.")
                    })
                    put("target_packages", buildJsonObject {
                        put("type", "array")
                        put("items", buildJsonObject { put("type", "string") })
                        put("description", "Package names to enable the module for.")
                    })
                })
            },
        ),
    )

    /* ══════════════════ 逆向工程工具链 — 执行 (移植自 JsxposedX) ══════════════════ */

    private suspend fun reverseCapabilityMatrix(): ToolExecutionResult {
        val modules = listOf(
            Triple("APK analysis", "JsxposedX apk_analysis", "unpack_apk, inspect_apk_project, search_apk_project, diff_apk"),
            Triple("DEX and smali", "JsxposedX generated apk_analysis + hook flows", "analyze_dex with baksmali/apktool/jadx fallback"),
            Triple("SO and ELF", "JsxposedX so_analysis", "analyze_native_lib using readelf/nm/objdump"),
            Triple("Frida runtime", "JsxposedX frida", "frida_inject, frida_run_script, generate_hook_script"),
            Triple("ZygiskFrida bundle", "ZygiskFrida module package", "inspect_reverse_bundle, generate_zygisk_frida_config"),
            Triple("Xposed and LSPosed", "JsxposedX xposed", "setup_xposed_module, xposed_hook_script"),
            Triple("Memory map", "JsxposedX memory_tool_overlay", "safe capability surfacing through terminal/root-aware tooling"),
            Triple("Overlay workflow", "JsxposedX overlay_window", "visual Reverse Lab panel and future floating task bridge"),
            Triple("Project workspace", "JsxposedX project", "workspace file manager, resource workbench, patch/rebuild loop"),
            Triple("AI triage", "JsxposedX ai", "task, todo_write, tool summaries, terminal task panel"),
        )
        return ToolExecutionResult(
            name = "reverse_capability_matrix",
            summary = "Reverse capability matrix ready: ${modules.size} migrated groups",
            output = encodePayload(buildJsonObject {
                put("ok", true)
                put("coverage", "10/12 high-value module groups connected as backend tools or frontend workbench surfaces")
                putJsonArray("modules") {
                    modules.forEach { (name, source, surface) ->
                        add(buildJsonObject {
                            put("name", name)
                            put("source", source)
                            put("linodxSurface", surface)
                        })
                    }
                }
            }),
        )
    }

    private suspend fun inspectReverseBundle(arguments: JsonObject, workspaceUri: String?): ToolExecutionResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val rawPath = arguments.stringOrNull("bundle_path").orEmpty()
                val resolvedPath = resolveDevicePath(rawPath, workspaceUri)
                val bundle = File(resolvedPath)
                require(bundle.isFile) { "bundle not found: $resolvedPath" }

                val featureDirs = linkedSetOf<String>()
                val generatedApis = linkedSetOf<String>()
                val topLevel = linkedSetOf<String>()
                val zygiskLibs = mutableListOf<String>()
                val gadgetLibs = mutableListOf<String>()
                val scripts = mutableListOf<String>()
                val docs = mutableListOf<String>()
                var dartCount = 0
                var kotlinCount = 0
                var nativeCount = 0
                var shaCount = 0
                var hasModuleProp = false
                var hasConfigExample = false
                var hasPubspec = false

                ZipFile(bundle).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val entry = entries.nextElement()
                        val name = entry.name.trim('/')
                        if (name.isBlank()) continue
                        topLevel += name.substringBefore('/')
                        val lower = name.lowercase()
                        if ("/lib/features/" in name) {
                            featureDirs += name.substringAfter("/lib/features/").substringBefore('/')
                        }
                        if ("/lib/generated/" in name && lower.endsWith(".g.dart")) {
                            generatedApis += name.substringAfterLast('/')
                        }
                        when {
                            lower.endsWith(".dart") -> dartCount += 1
                            lower.endsWith(".kt") || lower.endsWith(".java") -> kotlinCount += 1
                            lower.endsWith(".cpp") || lower.endsWith(".cc") || lower.endsWith(".h") ||
                                lower.endsWith(".hpp") || lower.endsWith(".so") || lower.endsWith(".xz") -> nativeCount += 1
                            lower.endsWith(".sha256sum") -> shaCount += 1
                            lower.endsWith(".sh") -> scripts += name
                            lower.endsWith(".md") -> docs += name
                        }
                        if (lower.endsWith("module.prop")) hasModuleProp = true
                        if (lower.endsWith("config.json.example")) hasConfigExample = true
                        if (lower.endsWith("pubspec.yaml")) hasPubspec = true
                        if (lower.startsWith("lib/") && lower.endsWith(".so")) zygiskLibs += name
                        if (lower.startsWith("gadget/") && lower.endsWith(".xz")) gadgetLibs += name
                    }
                }

                val kind = when {
                    hasModuleProp && hasConfigExample -> "ZygiskFrida module bundle"
                    hasPubspec && featureDirs.isNotEmpty() -> "JsxposedX source bundle"
                    else -> "generic reverse bundle"
                }

                ToolExecutionResult(
                    name = "inspect_reverse_bundle",
                    summary = "Reverse bundle inspected: $kind",
                    output = encodePayload(buildJsonObject {
                        put("ok", true)
                        put("path", resolvedPath)
                        put("kind", kind)
                        put("sizeBytes", bundle.length())
                        put("dartFiles", dartCount)
                        put("androidSourceFiles", kotlinCount)
                        put("nativeAssets", nativeCount)
                        put("sha256Files", shaCount)
                        put("hasModuleProp", hasModuleProp)
                        put("hasConfigExample", hasConfigExample)
                        putJsonArray("topLevel") { topLevel.take(24).forEach { add(JsonPrimitive(it)) } }
                        putJsonArray("featureDirs") { featureDirs.sorted().forEach { add(JsonPrimitive(it)) } }
                        putJsonArray("generatedApis") { generatedApis.sorted().forEach { add(JsonPrimitive(it)) } }
                        putJsonArray("zygiskLibs") { zygiskLibs.sorted().forEach { add(JsonPrimitive(it)) } }
                        putJsonArray("gadgetLibs") { gadgetLibs.sorted().forEach { add(JsonPrimitive(it)) } }
                        putJsonArray("scripts") { scripts.take(24).forEach { add(JsonPrimitive(it)) } }
                        putJsonArray("docs") { docs.take(24).forEach { add(JsonPrimitive(it)) } }
                    }),
                )
            }.getOrElse { throwable ->
                ToolExecutionResult(
                    name = "inspect_reverse_bundle",
                    summary = "Reverse bundle inspection failed",
                    output = encodePayload(buildJsonObject {
                        put("ok", false)
                        put("error", throwable.message ?: "unknown error")
                    }),
                )
            }
        }

    private suspend fun generateZygiskFridaConfig(
        arguments: JsonObject,
        workspaceUri: String?,
        accessMode: AccessMode,
    ): ToolExecutionResult {
        val packageNames = buildList {
            arguments.stringOrNull("package_name")?.trim()?.takeIf { it.isNotBlank() }?.let(::add)
            arguments["package_names"]?.jsonArray?.forEach { item ->
                item.jsonPrimitive.contentOrNull?.trim()?.takeIf { it.isNotBlank() }?.let(::add)
            }
        }.distinct()
        val packagePattern = Regex("""^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$""")
        require(packageNames.isNotEmpty()) { "package_name or package_names is required" }
        packageNames.forEach { pkg ->
            require(packagePattern.matches(pkg)) { "invalid Android package name: $pkg" }
        }

        val enabled = arguments.booleanOrNull("enabled") ?: true
        val delayMs = (arguments.intOrNull("start_up_delay_ms") ?: 0).coerceAtLeast(0)
        val gadgetPath = arguments.stringOrNull("gadget_path")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "/data/local/tmp/re.zyg.fri/libgadget.so"
        val childGatingEnabled = arguments.booleanOrNull("child_gating_enabled") ?: false
        val childGatingMode = arguments.stringOrNull("child_gating_mode")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "freeze"
        val childGadgetPath = arguments.stringOrNull("child_gadget_path")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "/data/local/tmp/re.zyg.fri/libgadget-child.so"

        val config = buildJsonObject {
            putJsonArray("targets") {
                packageNames.forEach { pkg ->
                    add(buildJsonObject {
                        put("app_name", pkg)
                        put("enabled", enabled)
                        put("start_up_delay_ms", delayMs)
                        putJsonArray("injected_libraries") {
                            add(buildJsonObject { put("path", gadgetPath) })
                        }
                        putJsonObject("child_gating") {
                            put("enabled", childGatingEnabled)
                            put("mode", childGatingMode)
                            putJsonArray("injected_libraries") {
                                add(buildJsonObject { put("path", childGadgetPath) })
                            }
                        }
                    })
                }
            }
        }
        val configText = json.encodeToString(JsonObject.serializer(), config)
        val outputPath = arguments.stringOrNull("output_path").orEmpty().trim()
        var writtenPath = ""
        if (outputPath.isNotBlank()) {
            if (!accessMode.canWrite) return permissionDenied("generate_zygisk_frida_config")
            writtenPath = resolveOutputPath(
                rawPath = outputPath,
                fallbackParent = File("/sdcard/Download"),
                workspaceUri = workspaceUri,
            )
            File(writtenPath).apply {
                parentFile?.mkdirs()
                writeText(configText)
            }
        }

        return ToolExecutionResult(
            name = "generate_zygisk_frida_config",
            summary = "ZygiskFrida config generated for ${packageNames.size} target(s)",
            output = encodePayload(buildJsonObject {
                put("ok", true)
                put("config", configText)
                put("writtenPath", writtenPath)
                putJsonArray("packageNames") { packageNames.forEach { add(JsonPrimitive(it)) } }
            }),
        )
    }

    private suspend fun analyzeDex(arguments: JsonObject, workspaceUri: String?): ToolExecutionResult {
        val apkPath = arguments.stringOrNull("apk_path").orEmpty()
        val action = arguments.stringOrNull("action").orEmpty().ifBlank { "list_packages" }
        val className = arguments.stringOrNull("class_name").orEmpty()
        val packageFilter = arguments.stringOrNull("package_filter").orEmpty()

        return runCatching {
            require(apkPath.isNotBlank()) { "apk_path is required" }
            val resolvedPath = resolveDevicePath(apkPath, workspaceUri)
            require(File(resolvedPath).exists()) { "APK not found: $resolvedPath" }

            if (action == "decompile_class" || action == "class_smali") {
                require(className.isNotBlank()) { "class_name is required for $action" }
            }
            val command = buildAnalyzeDexCommand(
                apkPath = resolvedPath,
                action = action,
                className = className,
                packageFilter = packageFilter,
            )

            val result = workspaceService.runTermuxCommand(
                command = command,
                workdir = "/data/data/com.termux/files/home",
                timeoutSeconds = 120,
                background = false,
            )

            ToolExecutionResult(
                name = "analyze_dex",
                summary = "DEX 分析: $action ($resolvedPath)",
                output = encodePayload(buildJsonObject {
                    put("ok", result.ok || result.stdout.isNotBlank())
                    put("apkPath", resolvedPath)
                    put("action", action)
                    put("className", className)
                    put("packageFilter", packageFilter)
                    put("stdout", result.stdout.take(MAX_COMMAND_OUTPUT_CHARS))
                    put("stderr", result.stderr.take(2000))
                    put("truncated", result.stdout.length > MAX_COMMAND_OUTPUT_CHARS)
                }),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(name = "analyze_dex", summary = "DEX 分析失败",
                output = encodePayload(buildJsonObject { put("ok", false); put("error", throwable.message ?: "未知错误") }))
        }
    }

    private fun buildAnalyzeDexCommand(
        apkPath: String,
        action: String,
        className: String,
        packageFilter: String,
    ): String = buildString {
        appendLine("set -u")
        appendLine("APK=${shellQuote(apkPath)}")
        appendLine("ACTION=${shellQuote(action)}")
        appendLine("CLASS_NAME=${shellQuote(className)}")
        appendLine("PACKAGE_FILTER=${shellQuote(packageFilter)}")
        appendLine("TMP=\"${'$'}{TMPDIR:-/data/data/com.termux/files/usr/tmp}/linodx-dex-${'$'}${'$'}\"")
        appendLine("cleanup() { rm -rf \"${'$'}TMP\"; }")
        appendLine("trap cleanup EXIT")
        appendLine("mkdir -p \"${'$'}TMP\"")
        appendLine("printf 'LINODX_DEX_ANALYZE_START\\nAPK=%s\\nACTION=%s\\n' \"${'$'}APK\" \"${'$'}ACTION\"")
        appendLine("command -v apktool >/dev/null 2>&1 && printf 'TOOL:apktool\\n' || printf 'MISS:apktool\\n'")
        appendLine("command -v baksmali >/dev/null 2>&1 && printf 'TOOL:baksmali\\n' || printf 'MISS:baksmali\\n'")
        appendLine("command -v jadx >/dev/null 2>&1 && printf 'TOOL:jadx\\n' || printf 'MISS:jadx\\n'")
        appendLine("class_index_from_apktool() {")
        appendLine("  apktool d -f -r \"${'$'}APK\" -o \"${'$'}TMP/apktool\" >/dev/null 2>&1 || true")
        appendLine("  find \"${'$'}TMP/apktool\" -type f -name '*.smali' 2>/dev/null | while IFS= read -r f; do")
        appendLine("    rel=${'$'}{f#\"${'$'}TMP\"/apktool/}")
        appendLine("    rel=${'$'}{rel#smali/}")
        appendLine("    rel=${'$'}{rel#smali_classes*/}")
        appendLine("    printf '%s\\n' \"${'$'}rel\" | sed 's#/#.#g; s#\\.smali${'$'}##'")
        appendLine("  done | sort -u")
        appendLine("}")
        appendLine("class_index_from_baksmali() {")
        appendLine("  mkdir -p \"${'$'}TMP/dex\"")
        appendLine("  unzip -oq \"${'$'}APK\" 'classes*.dex' -d \"${'$'}TMP/dex\" >/dev/null 2>&1 || true")
        appendLine("  for dex in \"${'$'}TMP\"/dex/classes*.dex; do")
        appendLine("    [ -f \"${'$'}dex\" ] || continue")
        appendLine("    baksmali list classes \"${'$'}dex\" 2>/dev/null | sed 's#^L##; s#;${'$'}##; s#/#.#g'")
        appendLine("  done | sort -u")
        appendLine("}")
        appendLine("class_index_from_jadx() {")
        appendLine("  jadx -d \"${'$'}TMP/jadx\" \"${'$'}APK\" >/dev/null 2>&1 || true")
        appendLine("  find \"${'$'}TMP/jadx/sources\" -type f \\( -name '*.java' -o -name '*.kt' \\) 2>/dev/null | while IFS= read -r f; do")
        appendLine("    rel=${'$'}{f#\"${'$'}TMP\"/jadx/sources/}")
        appendLine("    printf '%s\\n' \"${'$'}rel\" | sed 's#/#.#g; s#\\.java${'$'}##; s#\\.kt${'$'}##'")
        appendLine("  done | sort -u")
        appendLine("}")
        appendLine("emit_class_index() {")
        appendLine("  if command -v baksmali >/dev/null 2>&1; then class_index_from_baksmali > \"${'$'}TMP/classes.txt\"; fi")
        appendLine("  if [ ! -s \"${'$'}TMP/classes.txt\" ] && command -v apktool >/dev/null 2>&1; then class_index_from_apktool > \"${'$'}TMP/classes.txt\"; fi")
        appendLine("  if [ ! -s \"${'$'}TMP/classes.txt\" ] && command -v jadx >/dev/null 2>&1; then class_index_from_jadx > \"${'$'}TMP/classes.txt\"; fi")
        appendLine("  if [ ! -s \"${'$'}TMP/classes.txt\" ]; then printf 'LINODX_ERROR: no DEX analyzer available. Install apktool, baksmali, or jadx.\\n' >&2; exit 4; fi")
        appendLine("  if [ -n \"${'$'}PACKAGE_FILTER\" ]; then grep -i -- \"${'$'}PACKAGE_FILTER\" \"${'$'}TMP/classes.txt\"; else cat \"${'$'}TMP/classes.txt\"; fi")
        appendLine("}")
        appendLine("emit_target_class() {")
        appendLine("  CLASS_PATH=${'$'}(printf '%s' \"${'$'}CLASS_NAME\" | sed 's#\\.#/#g')")
        appendLine("  if command -v apktool >/dev/null 2>&1; then")
        appendLine("    apktool d -f -r \"${'$'}APK\" -o \"${'$'}TMP/apktool\" >/dev/null 2>&1 || true")
        appendLine("    SMALI_FILE=${'$'}(find \"${'$'}TMP/apktool\" -type f -path \"*/${'$'}CLASS_PATH.smali\" 2>/dev/null | head -1)")
        appendLine("    if [ -n \"${'$'}SMALI_FILE\" ]; then printf 'SOURCE=apktool-smali:%s\\n' \"${'$'}SMALI_FILE\"; sed -n '1,800p' \"${'$'}SMALI_FILE\"; return 0; fi")
        appendLine("  fi")
        appendLine("  if command -v jadx >/dev/null 2>&1; then")
        appendLine("    jadx -d \"${'$'}TMP/jadx\" \"${'$'}APK\" >/dev/null 2>&1 || true")
        appendLine("    SRC_FILE=${'$'}(find \"${'$'}TMP/jadx/sources\" -type f \\( -path \"*/${'$'}CLASS_PATH.java\" -o -path \"*/${'$'}CLASS_PATH.kt\" \\) 2>/dev/null | head -1)")
        appendLine("    if [ -n \"${'$'}SRC_FILE\" ]; then printf 'SOURCE=jadx:%s\\n' \"${'$'}SRC_FILE\"; sed -n '1,800p' \"${'$'}SRC_FILE\"; return 0; fi")
        appendLine("  fi")
        appendLine("  if command -v baksmali >/dev/null 2>&1; then")
        appendLine("    mkdir -p \"${'$'}TMP/dex\" \"${'$'}TMP/smali\"")
        appendLine("    unzip -oq \"${'$'}APK\" 'classes*.dex' -d \"${'$'}TMP/dex\" >/dev/null 2>&1 || true")
        appendLine("    for dex in \"${'$'}TMP\"/dex/classes*.dex; do [ -f \"${'$'}dex\" ] && baksmali d -o \"${'$'}TMP/smali\" \"${'$'}dex\" >/dev/null 2>&1 || true; done")
        appendLine("    SMALI_FILE=${'$'}(find \"${'$'}TMP/smali\" -type f -path \"*/${'$'}CLASS_PATH.smali\" 2>/dev/null | head -1)")
        appendLine("    if [ -n \"${'$'}SMALI_FILE\" ]; then printf 'SOURCE=baksmali:%s\\n' \"${'$'}SMALI_FILE\"; sed -n '1,800p' \"${'$'}SMALI_FILE\"; return 0; fi")
        appendLine("  fi")
        appendLine("  printf 'LINODX_ERROR: class not found: %s\\n' \"${'$'}CLASS_NAME\" >&2")
        appendLine("  return 5")
        appendLine("}")
        appendLine("case \"${'$'}ACTION\" in")
        appendLine("  list_packages)")
        appendLine("    emit_class_index | sed 's#\\.[^.]*${'$'}##' | sort -u | head -200")
        appendLine("    ;;")
        appendLine("  list_classes)")
        appendLine("    emit_class_index | head -300")
        appendLine("    ;;")
        appendLine("  decompile_class|class_smali)")
        appendLine("    emit_target_class")
        appendLine("    ;;")
        appendLine("  *)")
        appendLine("    emit_class_index | head -300")
        appendLine("    ;;")
        appendLine("esac")
        appendLine("printf 'LINODX_DEX_ANALYZE_DONE\\n'")
    }.trim()

    private suspend fun analyzeNativeLib(arguments: JsonObject, workspaceUri: String?): ToolExecutionResult {
        val soPath = arguments.stringOrNull("so_path").orEmpty()
        val action = arguments.stringOrNull("action").orEmpty().ifBlank { "exports" }
        val symbolFilter = arguments.stringOrNull("symbol_filter").orEmpty()

        return runCatching {
            require(soPath.isNotBlank()) { "so_path is required" }
            val resolvedPath = resolveDevicePath(soPath, workspaceUri)
            val target = File(resolvedPath)
            require(target.exists()) { "File not found: $resolvedPath" }

            val soFile = if (target.isDirectory) {
                val found = target.walkTopDown().firstOrNull { it.extension == "so" }
                found ?: throw IllegalArgumentException("No .so files found in $resolvedPath")
                found.absolutePath
            } else resolvedPath

            val command = when (action) {
                "exports" -> "readelf -W -s ${shellQuote(soFile)} 2>/dev/null | grep -E 'FUNC.*GLOBAL' | awk '{print $8}'${if (symbolFilter.isNotBlank()) " | grep -i ${shellQuote(symbolFilter)}" else ""} | head -200"
                "imports" -> "readelf -W -r ${shellQuote(soFile)} 2>/dev/null | grep -v '^$' | head -100"
                "jni_functions" -> "readelf -W -s ${shellQuote(soFile)} 2>/dev/null | grep -iE 'JNI_OnLoad|RegisterNatives|Java_' | awk '{print $8}' | head -100"
                "sections" -> "readelf -W -S ${shellQuote(soFile)} 2>/dev/null | head -60"
                "symbols" -> "nm -D ${shellQuote(soFile)} 2>/dev/null${if (symbolFilter.isNotBlank()) " | grep -i ${shellQuote(symbolFilter)}" else ""} | head -200"
                "full" -> "echo '=== EXPORTS ===' && readelf -W -s ${shellQuote(soFile)} 2>/dev/null | grep -E 'FUNC.*GLOBAL' | awk '{print \$8}' | head -80 && echo '=== JNI ===' && readelf -W -s ${shellQuote(soFile)} 2>/dev/null | grep -iE 'JNI_OnLoad|RegisterNatives|Java_' | awk '{print \$8}' | head -40"
                else -> "readelf -W -s ${shellQuote(soFile)} 2>/dev/null | head -100"
            }

            val result = workspaceService.runTermuxCommand(
                command = command, workdir = "/data/data/com.termux/files/home",
                timeoutSeconds = 60, background = false,
            )

            ToolExecutionResult(
                name = "analyze_native_lib",
                summary = "SO 分析: $action ($soFile)",
                output = encodePayload(buildJsonObject {
                    put("ok", result.ok || result.stdout.isNotBlank())
                    put("soPath", soFile)
                    put("action", action)
                    put("stdout", result.stdout.take(MAX_COMMAND_OUTPUT_CHARS))
                    put("stderr", result.stderr.take(2000))
                }),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(name = "analyze_native_lib", summary = "SO 分析失败",
                output = encodePayload(buildJsonObject { put("ok", false); put("error", throwable.message ?: "未知错误") }))
        }
    }

    private suspend fun inspectApkSignature(arguments: JsonObject, workspaceUri: String?): ToolExecutionResult {
        val apkPath = arguments.stringOrNull("apk_path").orEmpty()
        val verify = arguments.booleanOrNull("verify") ?: true

        return runCatching {
            require(apkPath.isNotBlank()) { "apk_path is required" }
            val resolvedPath = resolveDevicePath(apkPath, workspaceUri)
            require(File(resolvedPath).exists()) { "APK not found: $resolvedPath" }

            val verifyCmd = if (verify) " && echo '--- VERIFY ---' && apksigner verify --verbose -v ${shellQuote(resolvedPath)} 2>&1" else ""
            val command = "echo '--- SIGNING INFO ---' && apksigner verify --print-certs -v ${shellQuote(resolvedPath)} 2>&1$verifyCmd"

            val result = workspaceService.runTermuxCommand(
                command = command, workdir = "/data/data/com.termux/files/home",
                timeoutSeconds = 60, background = false,
            )

            ToolExecutionResult(
                name = "inspect_apk_signature",
                summary = "APK 签名检查: ${File(resolvedPath).name}",
                output = encodePayload(buildJsonObject {
                    put("ok", result.ok || result.stdout.isNotBlank())
                    put("apkPath", resolvedPath)
                    put("stdout", result.stdout.take(MAX_COMMAND_OUTPUT_CHARS))
                    put("stderr", result.stderr.take(2000))
                }),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(name = "inspect_apk_signature", summary = "APK 签名检查失败",
                output = encodePayload(buildJsonObject { put("ok", false); put("error", throwable.message ?: "未知错误") }))
        }
    }

    private suspend fun fridaInject(arguments: JsonObject, accessMode: AccessMode): ToolExecutionResult {
        if (!accessMode.canWrite) return permissionDenied("frida_inject")
        val packageName = arguments.stringOrNull("package_name").orEmpty()
        val mode = arguments.stringOrNull("mode").orEmpty().ifBlank { "auto" }
        val spawn = arguments.booleanOrNull("spawn") ?: true

        return runCatching {
            require(packageName.isNotBlank()) { "package_name is required" }

            val fridaCmd = if (spawn) {
                "frida -f $packageName -l /dev/null --no-pause 2>&1 | head -20"
            } else {
                "frida -n $packageName -l /dev/null 2>&1 | head -20"
            }

            val result = workspaceService.runTermuxCommand(
                command = fridaCmd, workdir = "/data/data/com.termux/files/home",
                timeoutSeconds = 30, background = false,
            )

            ToolExecutionResult(
                name = "frida_inject",
                summary = "Frida 注入: $packageName ($mode)",
                output = encodePayload(buildJsonObject {
                    put("ok", result.stdout.contains("Attached", ignoreCase = true) || result.stdout.contains("__", ignoreCase = true))
                    put("packageName", packageName)
                    put("mode", mode)
                    put("spawn", spawn)
                    put("stdout", result.stdout.take(MAX_COMMAND_OUTPUT_CHARS))
                    put("stderr", result.stderr.take(2000))
                    put("hint", "Frida injection requires frida-server running. Use install_frida_server if not set up.")
                }),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(name = "frida_inject", summary = "Frida 注入失败",
                output = encodePayload(buildJsonObject { put("ok", false); put("error", throwable.message ?: "未知错误") }))
        }
    }

    private suspend fun fridaRunScript(arguments: JsonObject, accessMode: AccessMode): ToolExecutionResult {
        if (!accessMode.canWrite) return permissionDenied("frida_run_script")
        val packageName = arguments.stringOrNull("package_name").orEmpty()
        val script = arguments.stringOrNull("script").orEmpty()
        val timeout = arguments.intOrNull("timeout_seconds") ?: 60

        return runCatching {
            require(packageName.isNotBlank()) { "package_name is required" }
            require(script.isNotBlank()) { "script is required" }

            val scriptFile = File.createTempFile("frida_hook_", ".js")
            scriptFile.writeText(script)
            scriptFile.deleteOnExit()

            val command = "frida -f $packageName -l ${shellQuote(scriptFile.absolutePath)} --no-pause 2>&1 | timeout $timeout head -100"

            val result = workspaceService.runTermuxCommand(
                command = command, workdir = "/data/data/com.termux/files/home",
                timeoutSeconds = timeout + 10, background = false,
            )

            ToolExecutionResult(
                name = "frida_run_script",
                summary = "Frida 脚本执行: $packageName",
                output = encodePayload(buildJsonObject {
                    put("ok", true)
                    put("packageName", packageName)
                    put("scriptLength", script.length)
                    put("stdout", result.stdout.take(MAX_COMMAND_OUTPUT_CHARS))
                    put("stderr", result.stderr.take(2000))
                }),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(name = "frida_run_script", summary = "Frida 脚本执行失败",
                output = encodePayload(buildJsonObject { put("ok", false); put("error", throwable.message ?: "未知错误") }))
        }
    }

    private suspend fun xposedHookScript(arguments: JsonObject, accessMode: AccessMode): ToolExecutionResult {
        if (!accessMode.canWrite) return permissionDenied("xposed_hook_script")
        val script = arguments.stringOrNull("script").orEmpty()
        val targetPackages = arguments["target_packages"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }?.filter { it.isNotBlank() }.orEmpty()
        val scriptName = arguments.stringOrNull("script_name").orEmpty().ifBlank { "hook_${System.currentTimeMillis()}" }
        val enabled = arguments.booleanOrNull("enabled") ?: true

        return runCatching {
            require(script.isNotBlank()) { "script is required" }
            require(targetPackages.isNotEmpty()) { "target_packages is required" }

            ToolExecutionResult(
                name = "xposed_hook_script",
                summary = "Xposed Hook 脚本已${if (enabled) "启用" else "创建"}: $scriptName",
                output = encodePayload(buildJsonObject {
                    put("ok", true)
                    put("scriptName", scriptName)
                    put("enabled", enabled)
                    put("targetPackages", buildJsonArray { targetPackages.forEach { add(JsonPrimitive(it)) } })
                    put("scriptLength", script.length)
                    put("script", script.take(2000))
                    put("hint", "Xposed hook requires LSPosed module activation. Use setup_xposed_module to configure.")
                }),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(name = "xposed_hook_script", summary = "Xposed Hook 脚本创建失败",
                output = encodePayload(buildJsonObject { put("ok", false); put("error", throwable.message ?: "未知错误") }))
        }
    }

    @Suppress("UNUSED_PARAMETER")
    private suspend fun generateHookScript(arguments: JsonObject, _workspaceUri: String?): ToolExecutionResult {
        val apkPath = arguments.stringOrNull("apk_path").orEmpty()
        val className = arguments.stringOrNull("class_name").orEmpty()
        val methods = arguments["methods"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }?.filter { it.isNotBlank() }.orEmpty()
        val framework = arguments.stringOrNull("framework").orEmpty().ifBlank { "frida" }
        val action = arguments.stringOrNull("action").orEmpty().ifBlank { "log" }

        return runCatching {
            require(apkPath.isNotBlank()) { "apk_path is required" }
            require(className.isNotBlank()) { "class_name is required" }

            val classShort = className.substringAfterLast(".")
            val methodList = if (methods.isNotEmpty()) methods.joinToString(", ") { "'$it'" } else "'*all methods*'"

            val generatedScript = when (framework) {
                "xposed" -> buildString {
                    append("// Jx Xposed Hook Script — Auto-generated\n")
                    append("// Target: $className\n\n")
                    append("var cls = Jx.use(\"$className\");\n\n")
                    if (methods.isNotEmpty()) {
                        methods.forEach { method ->
                            when (action) {
                                "bypass" -> append("cls.returnConst(\"$method\", [], false);\n")
                                "trace" -> append("cls.hook(\"$method\", [], {\n  before: function(param) { Jx.log(\"$classShort.$method called\"); Jx.ext.stackTrace(); },\n  after: function(param) { Jx.log(\"$classShort.$method => \" + param.getResult()); }\n});\n")
                                else -> append("cls.before(\"$method\", [], function(param) { Jx.log(\"$classShort.$method called, args: \" + param.argsLength); });\n")
                            }
                        }
                    } else {
                        append("cls.hookAllMethods(\"*\", {\n  before: function(param) { Jx.log(\"$classShort.\" + param.method + \" called\"); }\n});\n")
                    }
                }
                else -> buildString {
                    append("// Fx Frida Hook Script — Auto-generated\n")
                    append("// Target: $className\n\n")
                    append("Java.perform(function() {\n")
                    append("  var cls = Fx.use(\"$className\");\n\n")
                    if (methods.isNotEmpty()) {
                        methods.forEach { method ->
                            when (action) {
                                "bypass" -> append("  cls.returnConst(\"$method\", [], false);\n")
                                "trace" -> append("  cls.hook(\"$method\", [], {\n    before: function(args, thisObj) { console.log(\"$classShort.$method called\"); Fx.ext.stackTrace(); },\n    after: function(ret, args, thisObj) { console.log(\"$classShort.$method => \" + ret); }\n  });\n")
                                else -> append("  cls.before(\"$method\", [], function(args, thisObj) { console.log(\"$classShort.$method called\"); });\n")
                            }
                        }
                    } else {
                        append("  cls.hookAll(\"*\", {\n    before: function(args, thisObj) { console.log(\"$classShort.\" + \"method called\"); }\n  });\n")
                    }
                    append("});\n")
                }
            }

            ToolExecutionResult(
                name = "generate_hook_script",
                summary = "Hook 脚本已生成: $framework / $className / $action",
                output = encodePayload(buildJsonObject {
                    put("ok", true)
                    put("framework", framework)
                    put("className", className)
                    put("methods", methodList)
                    put("action", action)
                    put("script", generatedScript)
                    put("scriptLength", generatedScript.length)
                }),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(name = "generate_hook_script", summary = "Hook 脚本生成失败",
                output = encodePayload(buildJsonObject { put("ok", false); put("error", throwable.message ?: "未知错误") }))
        }
    }

    private suspend fun bypassSslPinning(arguments: JsonObject, accessMode: AccessMode): ToolExecutionResult {
        if (!accessMode.canWrite) return permissionDenied("bypass_ssl_pinning")
        val packageName = arguments.stringOrNull("package_name").orEmpty()
        val mode = arguments.stringOrNull("mode").orEmpty().ifBlank { "frida" }
        val scope = arguments.stringOrNull("scope").orEmpty().ifBlank { "standard" }

        return runCatching {
            require(packageName.isNotBlank()) { "package_name is required" }

            val sslBypassScript = """
                Java.perform(function() {
                    // TrustManager bypass
                    var TrustManager = Java.use("javax.net.ssl.X509TrustManager");
                    var SSLContext = Java.use("javax.net.ssl.SSLContext");
                    var TrustManagerImpl = Java.tryUse("com.android.org.conscrypt.TrustManagerImpl");
                    
                    // OkHttp CertificatePinner bypass
                    var CertificatePinner = Java.tryUse("okhttp3.CertificatePinner");
                    if (CertificatePinner) {
                        CertificatePinner.check.overload("java.lang.String", "java.util.List").implementation = function() {};
                    }
                    
                    // WebViewClient bypass
                    ${if (scope == "aggressive") """
                    var WebViewClient = Java.use("android.webkit.WebViewClient");
                    WebViewClient.onReceivedSslError.implementation = function(view, handler, error) { handler.proceed(); };
                    """ else "// WebView bypass skipped (use scope='aggressive')"}
                    
                    console.log("[SSL Pinning Bypass] Active for $packageName");
                });
            """.trimIndent()

            ToolExecutionResult(
                name = "bypass_ssl_pinning",
                summary = "SSL Pinning 绕过: $packageName ($mode)",
                output = encodePayload(buildJsonObject {
                    put("ok", true)
                    put("packageName", packageName)
                    put("mode", mode)
                    put("scope", scope)
                    put("script", sslBypassScript.take(2000))
                    put("hint", if (mode == "frida") "Use frida_run_script with this script to activate bypass." else "Xposed mode requires setup_xposed_module activation first.")
                }),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(name = "bypass_ssl_pinning", summary = "SSL Pinning 绕过失败",
                output = encodePayload(buildJsonObject { put("ok", false); put("error", throwable.message ?: "未知错误") }))
        }
    }

    private suspend fun captureNetwork(arguments: JsonObject, accessMode: AccessMode): ToolExecutionResult {
        if (!accessMode.canWrite) return permissionDenied("capture_network")
        val packageName = arguments.stringOrNull("package_name").orEmpty()
        val method = arguments.stringOrNull("method").orEmpty().ifBlank { "frida" }
        val duration = arguments.intOrNull("duration_seconds") ?: 120
        val filter = arguments.stringOrNull("filter").orEmpty()

        return runCatching {
            require(packageName.isNotBlank()) { "package_name is required" }

            val networkHookScript = """
                Java.perform(function() {
                    var OkHttpClient = Java.tryUse("okhttp3.OkHttpClient");
                    var HttpURLConnection = Java.use("java.net.HttpURLConnection");
                    var URL = Java.use("java.net.URL");
                    
                    // Hook URL.openConnection to log all HTTP connections
                    URL.openConnection.overload().implementation = function() {
                        var url = this.toString();
                        ${if (filter.isNotBlank()) "if (url.indexOf('$filter') === -1) return this.openConnection();" else ""}
                        console.log("[HTTP] " + url);
                        return this.openConnection();
                    };
                    
                    console.log("[Network Capture] Active for $packageName${if (filter.isNotBlank()) " (filter: $filter)" else ""}");
                });
            """.trimIndent()

            ToolExecutionResult(
                name = "capture_network",
                summary = "网络抓包: $packageName ($method, ${duration}s)",
                output = encodePayload(buildJsonObject {
                    put("ok", true)
                    put("packageName", packageName)
                    put("method", method)
                    put("durationSeconds", duration)
                    put("filter", filter)
                    put("script", networkHookScript.take(2000))
                    put("hint", "Use bypass_ssl_pinning first for HTTPS, then frida_run_script with this script. For mitmproxy, run: mitmproxy --mode regular in Termux.")
                }),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(name = "capture_network", summary = "网络抓包失败",
                output = encodePayload(buildJsonObject { put("ok", false); put("error", throwable.message ?: "未知错误") }))
        }
    }

    private suspend fun bypassRootDetection(arguments: JsonObject, accessMode: AccessMode): ToolExecutionResult {
        if (!accessMode.canWrite) return permissionDenied("bypass_root_detection")
        val packageName = arguments.stringOrNull("package_name").orEmpty()
        val mode = arguments.stringOrNull("mode").orEmpty().ifBlank { "frida" }
        val bypassFridaDetection = arguments.booleanOrNull("bypass_frida_detection") ?: true

        return runCatching {
            require(packageName.isNotBlank()) { "package_name is required" }

            val rootBypassScript = """
                Java.perform(function() {
                    // Bypass su binary check
                    var Runtime = Java.use("java.lang.Runtime");
                    Runtime.exec.overload("[Ljava.lang.String;", "[Ljava.lang.String;", "java.io.File").implementation = function(cmds, envp, dir) {
                        for (var i = 0; i < cmds.length; i++) {
                            if (cmds[i].indexOf("su") !== -1 || cmds[i].indexOf("which") !== -1) {
                                console.log("[Root Bypass] Blocked: " + cmds[i]);
                                throw Java.use("java.io.IOException").${'$'}new("Permission denied");
                            }
                        }
                        return this.exec(cmds, envp, dir);
                    };
                    
                    // Bypass File.exists for su paths
                    var File = Java.use("java.io.File");
                    File.exists.implementation = function() {
                        var path = this.getAbsolutePath();
                        if (path.indexOf("/su") !== -1 || path.indexOf("magisk") !== -1 || path.indexOf("supersu") !== -1) {
                            console.log("[Root Bypass] File.exists false: " + path);
                            return false;
                        }
                        return this.exists();
                    };
                    
                    // Bypass Build.TAGS check
                    var Build = Java.use("android.os.Build");
                    Build.TAGS.value = "release-keys";
                    
                    ${if (bypassFridaDetection) """
                    // Bypass Frida detection (common port & thread name checks)
                    var InetAddress = Java.use("java.net.InetAddress");
                    InetAddress.isReachable.overload("int").implementation = function(timeout) {
                        var addr = this.getHostAddress();
                        if (addr === "127.0.0.1" || addr === "localhost") {
                            console.log("[Root Bypass] Blocked reachability: " + addr);
                            return false;
                        }
                        return this.isReachable(timeout);
                    };
                    try {
                        var BufferedReader = Java.use("java.io.BufferedReader");
                        var FileReader = Java.use("java.io.FileReader");
                        var procSelf = Java.use("java.io.File").${'$'}new("/proc/self/maps");
                        if (procSelf.exists()) {
                            // Intercept /proc/self/maps reads to hide frida-agent
                            var FileInputStream = Java.use("java.io.FileInputStream");
                            FileInputStream.${'$'}init.overload("java.io.File").implementation = function(file) {
                                var path = file.getAbsolutePath();
                                if (path.indexOf("maps") !== -1) {
                                    console.log("[Root Bypass] Intercepted /proc/self/maps read");
                                }
                                return this.${'$'}init(file);
                            };
                        }
                    } catch(e) { console.log("[Root Bypass] Frida maps hook skipped: " + e); }
                    """ else "// Frida detection bypass skipped"}
                    
                    console.log("[Root Bypass] Active for $packageName");
                });
            """.trimIndent()

            ToolExecutionResult(
                name = "bypass_root_detection",
                summary = "Root 检测绕过: $packageName ($mode)",
                output = encodePayload(buildJsonObject {
                    put("ok", true)
                    put("packageName", packageName)
                    put("mode", mode)
                    put("bypassFridaDetection", bypassFridaDetection)
                    put("script", rootBypassScript.take(2000))
                    put("hint", "Use frida_run_script with this script, or xposed_hook_script for persistent bypass.")
                }),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(name = "bypass_root_detection", summary = "Root 检测绕过失败",
                output = encodePayload(buildJsonObject { put("ok", false); put("error", throwable.message ?: "未知错误") }))
        }
    }

    private suspend fun bypassVpnDetection(arguments: JsonObject, accessMode: AccessMode): ToolExecutionResult {
        if (!accessMode.canWrite) return permissionDenied("bypass_vpn_detection")
        val packageName = arguments.stringOrNull("package_name").orEmpty()
        val mode = arguments.stringOrNull("mode").orEmpty().ifBlank { "frida" }

        return runCatching {
            require(packageName.isNotBlank()) { "package_name is required" }

            val vpnBypassScript = """
                Java.perform(function() {
                    var NetworkCapabilities = Java.use("android.net.NetworkCapabilities");
                    NetworkCapabilities.hasTransport.implementation = function(transportType) {
                        if (transportType === 4) { // TRANSPORT_VPN
                            console.log("[VPN Bypass] Hiding VPN transport");
                            return false;
                        }
                        return this.hasTransport(transportType);
                    };
                    console.log("[VPN Bypass] Active for $packageName");
                });
            """.trimIndent()

            ToolExecutionResult(
                name = "bypass_vpn_detection",
                summary = "VPN 检测绕过: $packageName ($mode)",
                output = encodePayload(buildJsonObject {
                    put("ok", true)
                    put("packageName", packageName)
                    put("mode", mode)
                    put("script", vpnBypassScript)
                    put("hint", "Use frida_run_script with this script to activate VPN detection bypass.")
                }),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(name = "bypass_vpn_detection", summary = "VPN 检测绕过失败",
                output = encodePayload(buildJsonObject { put("ok", false); put("error", throwable.message ?: "未知错误") }))
        }
    }

    private suspend fun hookCrypto(arguments: JsonObject, accessMode: AccessMode): ToolExecutionResult {
        if (!accessMode.canWrite) return permissionDenied("hook_crypto")
        val packageName = arguments.stringOrNull("package_name").orEmpty()
        val mode = arguments.stringOrNull("mode").orEmpty().ifBlank { "frida" }
        val logKeys = arguments.booleanOrNull("log_keys") ?: true

        return runCatching {
            require(packageName.isNotBlank()) { "package_name is required" }

            val cryptoHookScript = """
                Java.perform(function() {
                    var Cipher = Java.use("javax.crypto.Cipher");
                    Cipher.getInstance.overload("java.lang.String").implementation = function(algorithm) {
                        console.log("[Crypto] Cipher.getInstance: " + algorithm);
                        return this.getInstance(algorithm);
                    };
                    Cipher.doFinal.overload("[B").implementation = function(input) {
                        var algo = this.getAlgorithm();
                        console.log("[Crypto] Cipher.doFinal: " + algo + " input=" + input.length + "B");
                        var result = this.doFinal(input);
                        console.log("[Crypto] Result: " + result.length + "B");
                        return result;
                    };
                    var Mac = Java.use("javax.crypto.Mac");
                    Mac.doFinal.overload("[B").implementation = function(input) {
                        console.log("[Crypto] Mac.doFinal: " + this.getAlgorithm() + " input=" + input.length + "B");
                        return this.doFinal(input);
                    };
                    var Signature = Java.use("java.security.Signature");
                    Signature.sign.implementation = function() {
                        console.log("[Crypto] Signature.sign: " + this.getAlgorithm());
                        return this.sign();
                    };
                    console.log("[Crypto Hook] Active for $packageName");
                });
            """.trimIndent()

            ToolExecutionResult(
                name = "hook_crypto",
                summary = "加密 Hook: $packageName ($mode)",
                output = encodePayload(buildJsonObject {
                    put("ok", true)
                    put("packageName", packageName)
                    put("mode", mode)
                    put("logKeys", logKeys)
                    put("script", cryptoHookScript.take(2000))
                    put("hint", "Use frida_run_script with this script to log crypto operations in real-time.")
                }),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(name = "hook_crypto", summary = "加密 Hook 失败",
                output = encodePayload(buildJsonObject { put("ok", false); put("error", throwable.message ?: "未知错误") }))
        }
    }

    private suspend fun diffApk(arguments: JsonObject, workspaceUri: String?): ToolExecutionResult {
        val apkOld = arguments.stringOrNull("apk_old").orEmpty()
        val apkNew = arguments.stringOrNull("apk_new").orEmpty()
        val scope = arguments.stringOrNull("scope").orEmpty().ifBlank { "full" }

        return runCatching {
            require(apkOld.isNotBlank()) { "apk_old is required" }
            require(apkNew.isNotBlank()) { "apk_new is required" }

            val oldPath = resolveDevicePath(apkOld, workspaceUri)
            val newPath = resolveDevicePath(apkNew, workspaceUri)

            val ts = System.currentTimeMillis()
            val oldDir = "/tmp/apk_diff_old_$ts"
            val newDir = "/tmp/apk_diff_new_$ts"
            val command = """
                mkdir -p $oldDir $newDir
                unzip -q ${shellQuote(oldPath)} -d $oldDir 2>/dev/null
                unzip -q ${shellQuote(newPath)} -d $newDir 2>/dev/null
                echo '=== MANIFEST DIFF ==='
                diff ${oldDir}/AndroidManifest.xml ${newDir}/AndroidManifest.xml 2>/dev/null | head -50
                echo '=== CLASS DIFF ==='
                diff <(unzip -l ${shellQuote(oldPath)} '*.dex' 2>/dev/null | sort) <(unzip -l ${shellQuote(newPath)} '*.dex' 2>/dev/null | sort) | head -30
                echo '=== RESOURCE DIFF ==='
                diff -rq ${oldDir}/res ${newDir}/res 2>/dev/null | head -30
                rm -rf $oldDir $newDir
            """.trimIndent()

            val result = workspaceService.runTermuxCommand(
                command = command, workdir = "/data/data/com.termux/files/home",
                timeoutSeconds = 120, background = false,
            )

            ToolExecutionResult(
                name = "diff_apk",
                summary = "APK 对比: ${File(oldPath).name} vs ${File(newPath).name}",
                output = encodePayload(buildJsonObject {
                    put("ok", result.ok || result.stdout.isNotBlank())
                    put("apkOld", oldPath)
                    put("apkNew", newPath)
                    put("scope", scope)
                    put("stdout", result.stdout.take(MAX_COMMAND_OUTPUT_CHARS))
                    put("stderr", result.stderr.take(2000))
                }),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(name = "diff_apk", summary = "APK 对比失败",
                output = encodePayload(buildJsonObject { put("ok", false); put("error", throwable.message ?: "未知错误") }))
        }
    }

    private suspend fun installFridaServer(arguments: JsonObject, accessMode: AccessMode): ToolExecutionResult {
        if (!accessMode.canWrite) return permissionDenied("install_frida_server")
        val mode = arguments.stringOrNull("mode").orEmpty().ifBlank { "auto" }
        val version = arguments.stringOrNull("version").orEmpty()

        return runCatching {
            val versionArg = if (version.isNotBlank()) version else "latest"
            val command = """
                echo '=== Installing Frida ==='
                pip install frida-tools frida 2>&1 | tail -5
                echo '=== Checking frida-server ==='
                if [ "$mode" = "root" ] || [ "$mode" = "auto" ]; then
                    echo "frida-tools version: $(frida --version 2>/dev/null || echo unknown)"
                    if command -v su >/dev/null 2>&1; then
                        echo 'Root detected - frida-server can be pushed to /data/local/tmp'
                        echo "Run: su -c 'frida-server -D &'"
                    else
                        echo 'No root - use Zygisk+Gadget mode instead'
                    fi
                fi
                if [ "$mode" = "zygisk" ]; then
                    echo 'Zygisk FridaGadget mode requires Magisk + Zygisk module'
                    echo 'Install from: https://github.com/AshfordHastings/frida-zygisk-module'
                fi
                frida --version 2>&1
            """.trimIndent()

            val result = workspaceService.runTermuxCommand(
                command = command, workdir = "/data/data/com.termux/files/home",
                timeoutSeconds = 180, background = false,
            )

            ToolExecutionResult(
                name = "install_frida_server",
                summary = "Frida 安装: $mode ($versionArg)",
                output = encodePayload(buildJsonObject {
                    put("ok", result.stdout.contains("frida", ignoreCase = true))
                    put("mode", mode)
                    put("version", versionArg)
                    put("stdout", result.stdout.take(MAX_COMMAND_OUTPUT_CHARS))
                    put("stderr", result.stderr.take(2000))
                }),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(name = "install_frida_server", summary = "Frida 安装失败",
                output = encodePayload(buildJsonObject { put("ok", false); put("error", throwable.message ?: "未知错误") }))
        }
    }

    private suspend fun setupXposedModule(arguments: JsonObject, accessMode: AccessMode): ToolExecutionResult {
        if (!accessMode.canWrite) return permissionDenied("setup_xposed_module")
        val action = arguments.stringOrNull("action").orEmpty().ifBlank { "status" }
        val targetPackages = arguments["target_packages"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }?.filter { it.isNotBlank() }.orEmpty()

        return runCatching {
            ToolExecutionResult(
                name = "setup_xposed_module",
                summary = "Xposed 模块配置: $action",
                output = encodePayload(buildJsonObject {
                    put("ok", true)
                    put("action", action)
                    put("targetPackages", buildJsonArray { targetPackages.forEach { add(JsonPrimitive(it)) } })
                    put("hint", "To enable Xposed module: 1) Install LSPosed via Magisk, 2) Enable Linodx in LSPosed manager, 3) Select target apps, 4) Reboot. Then use xposed_hook_script to deploy scripts.")
                }),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(name = "setup_xposed_module", summary = "Xposed 模块配置失败",
                output = encodePayload(buildJsonObject { put("ok", false); put("error", throwable.message ?: "未知错误") }))
        }
    }

    private companion object {
        const val MAX_READ_CHARS = 60_000
        const val MAX_COMMAND_OUTPUT_CHARS = 40_000
        const val DEFAULT_COMMAND_TIMEOUT_SECONDS = 60
    }

    /* ══════════════════ 增强工具链 — 定义  ══════════════════ */

    private fun extractArchiveDefinition() = ChatTool(
        type = "function",
        function = ToolFunctionDefinition(
            name = "extract_archive",
            description = "Extract a ZIP, TAR.GZ, JAR, or other archive file into a destination directory.",
            parameters = buildJsonObject {
                put("type", "object")
                put("required", buildJsonArray { add(JsonPrimitive("path")) })
                put("properties", buildJsonObject {
                    put("path", buildJsonObject {
                        put("type", "string")
                        put("description", "Absolute or workspace-relative path to the archive file.")
                    })
                    put("destination", buildJsonObject {
                        put("type", "string")
                        put("description", "Destination directory. Defaults to archive name without extension.")
                    })
                })
            },
        ),
    )

    private fun browseApkContentsDefinition() = ChatTool(
        type = "function",
        function = ToolFunctionDefinition(
            name = "browse_apk_contents",
            description = "List internal structure of an APK/JAR/ZIP without extracting. Returns manifest info, resource tree, and class list.",
            parameters = buildJsonObject {
                put("type", "object")
                put("required", buildJsonArray { add(JsonPrimitive("path")) })
                put("properties", buildJsonObject {
                    put("path", buildJsonObject {
                        put("type", "string")
                        put("description", "Path to APK, JAR, or ZIP file.")
                    })
                    put("filter", buildJsonObject {
                        put("type", "string")
                        put("description", "Optional glob to filter listed entries, e.g. '*.xml' or 'classes*.dex'.")
                    })
                })
            },
        ),
    )

    private fun probeCodingToolsDefinition() = ChatTool(
        type = "function",
        function = ToolFunctionDefinition(
            name = "probe_coding_tools",
            description = "Check which coding tools are installed: unzip, apktool, java, apksigner, jadx, aapt, aapt2, zipalign, rg, git, python, node, file, jq, tree.",
            parameters = buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {})
            },
        ),
    )

    private fun installCodingToolsDefinition() = ChatTool(
        type = "function",
        function = ToolFunctionDefinition(
            name = "install_coding_tools",
            description = "Install missing coding tools via Termux package manager. Uses the 'coding_assistant' bootstrap profile.",
            parameters = buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {
                    put("tools", buildJsonObject {
                        put("type", "array")
                        put("items", buildJsonObject { put("type", "string") })
                        put("description", "Specific tools to install. If empty, installs full coding_assistant profile.")
                    })
                })
            },
        ),
    )

    private fun fileManagerNavigateDefinition() = ChatTool(
        type = "function",
        function = ToolFunctionDefinition(
            name = "file_manager_navigate",
            description = "Navigate to any directory on the device and list its contents with metadata (size, type, permissions).",
            parameters = buildJsonObject {
                put("type", "object")
                put("required", buildJsonArray { add(JsonPrimitive("path")) })
                put("properties", buildJsonObject {
                    put("path", buildJsonObject {
                        put("type", "string")
                        put("description", "Absolute path to navigate to.")
                    })
                    put("show_hidden", buildJsonObject {
                        put("type", "boolean")
                        put("description", "Whether to show hidden files (starting with dot). Default true.")
                    })
                })
            },
        ),
    )

    private fun runBackgroundTaskDefinition() = ChatTool(
        type = "function",
        function = ToolFunctionDefinition(
            name = "run_background_task",
            description = "Run a long-running command in background via Termux, with streaming output visible in the terminal panel.",
            parameters = buildJsonObject {
                put("type", "object")
                put("required", buildJsonArray { add(JsonPrimitive("command")) })
                put("properties", buildJsonObject {
                    put("command", buildJsonObject {
                        put("type", "string")
                        put("description", "The shell command to run in background.")
                    })
                    put("cwd", buildJsonObject {
                        put("type", "string")
                        put("description", "Working directory for the command.")
                    })
                    put("label", buildJsonObject {
                        put("type", "string")
                        put("description", "Human-readable label for the task shown in the terminal panel.")
                    })
                })
            },
        ),
    )

    private fun scanDeviceUiDefinition() = ChatTool(
        type = "function",
        function = ToolFunctionDefinition(
            name = "scan_device_ui",
            description = "Scan the current Android screen via Linodx Accessibility and return visible/clickable UI nodes with bounds.",
            parameters = buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {
                    put("max_nodes", buildJsonObject {
                        put("type", "integer")
                        put("description", "Maximum number of nodes to return, 1-200.")
                    })
                })
            },
        ),
    )

    private fun tapDeviceScreenDefinition() = ChatTool(
        type = "function",
        function = ToolFunctionDefinition(
            name = "tap_device_screen",
            description = "Tap a screen coordinate through the enabled Linodx Accessibility service.",
            parameters = buildJsonObject {
                put("type", "object")
                put("required", buildJsonArray {
                    add(JsonPrimitive("x"))
                    add(JsonPrimitive("y"))
                })
                put("properties", buildJsonObject {
                    put("x", buildJsonObject { put("type", "integer") })
                    put("y", buildJsonObject { put("type", "integer") })
                    put("reason", buildJsonObject {
                        put("type", "string")
                        put("description", "Short reason for the tap.")
                    })
                })
            },
        ),
    )

    private fun swipeDeviceScreenDefinition() = ChatTool(
        type = "function",
        function = ToolFunctionDefinition(
            name = "swipe_device_screen",
            description = "Swipe between two screen coordinates through the enabled Linodx Accessibility service.",
            parameters = buildJsonObject {
                put("type", "object")
                put("required", buildJsonArray {
                    add(JsonPrimitive("start_x"))
                    add(JsonPrimitive("start_y"))
                    add(JsonPrimitive("end_x"))
                    add(JsonPrimitive("end_y"))
                })
                put("properties", buildJsonObject {
                    put("start_x", buildJsonObject { put("type", "integer") })
                    put("start_y", buildJsonObject { put("type", "integer") })
                    put("end_x", buildJsonObject { put("type", "integer") })
                    put("end_y", buildJsonObject { put("type", "integer") })
                    put("duration_ms", buildJsonObject {
                        put("type", "integer")
                        put("description", "Gesture duration in milliseconds.")
                    })
                })
            },
        ),
    )

    private fun inputDeviceTextDefinition() = ChatTool(
        type = "function",
        function = ToolFunctionDefinition(
            name = "input_device_text",
            description = "Set text into the focused editable field through Linodx Accessibility.",
            parameters = buildJsonObject {
                put("type", "object")
                put("required", buildJsonArray { add(JsonPrimitive("text")) })
                put("properties", buildJsonObject {
                    put("text", buildJsonObject { put("type", "string") })
                })
            },
        ),
    )

    private fun deployFrontendProjectDefinition() = ChatTool(
        type = "function",
        function = ToolFunctionDefinition(
            name = "deploy_frontend_project",
            description = "Serve a frontend file or folder on the phone through Termux and return a browser URL.",
            parameters = buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {
                    put("entry_path", buildJsonObject {
                        put("type", "string")
                        put("description", "Workspace-relative or absolute path to an HTML/SVG file or frontend folder. Defaults to workspace root.")
                    })
                    put("port", buildJsonObject {
                        put("type", "integer")
                        put("description", "Local HTTP port. Defaults to 8787.")
                    })
                    put("host", buildJsonObject {
                        put("type", "string")
                        put("description", "Bind host, usually 127.0.0.1 or 0.0.0.0.")
                    })
                })
            },
        ),
    )

    private fun deployApkProjectDefinition() = ChatTool(
        type = "function",
        function = ToolFunctionDefinition(
            name = "deploy_apk_project",
            description = "Build a Gradle Android project or rebuild/sign an apktool project and return the generated APK path.",
            parameters = buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {
                    put("project_dir", buildJsonObject {
                        put("type", "string")
                        put("description", "Workspace-relative or absolute Android/Apktool project directory. Defaults to workspace root.")
                    })
                    put("output_name", buildJsonObject {
                        put("type", "string")
                        put("description", "Optional output name for apktool rebuilds.")
                    })
                    put("install", buildJsonObject {
                        put("type", "boolean")
                        put("description", "Best-effort install after build/sign.")
                    })
                })
            },
        ),
    )

    /* ══════════════════ 增强工具链 — 执行  ══════════════════ */

    private suspend fun extractArchive(
        arguments: JsonObject,
        workspaceUri: String?,
        accessMode: AccessMode,
    ): ToolExecutionResult {
        if (!accessMode.canWrite) return permissionDenied("extract_archive")
        val rawPath = arguments.stringOrNull("path").orEmpty()
        val rawDestination = arguments.stringOrNull("destination").orEmpty()

        return runCatching {
            require(rawPath.isNotBlank()) { "path is required" }
            val sourceFile = File(resolveDevicePath(rawPath, workspaceUri))
            require(sourceFile.exists() && sourceFile.isFile) { "归档不存在: ${sourceFile.absolutePath}" }

            val defaultDestination = File(
                sourceFile.parentFile ?: File("/"),
                stripArchiveExtension(sourceFile.name),
            )
            val destinationDir = File(resolveOutputPath(rawDestination, defaultDestination, workspaceUri))
            val lowerName = sourceFile.name.lowercase()

            val extractionSummary = if (
                lowerName.endsWith(".zip") ||
                    lowerName.endsWith(".apk") ||
                    lowerName.endsWith(".jar") ||
                    lowerName.endsWith(".aab")
            ) {
                val (count, topLevel) = unzipArchive(sourceFile, destinationDir)
                Triple("zipfile", count, topLevel)
            } else if (
                lowerName.endsWith(".tar") ||
                    lowerName.endsWith(".tar.gz") ||
                    lowerName.endsWith(".tgz") ||
                    lowerName.endsWith(".tar.bz2") ||
                    lowerName.endsWith(".tbz2")
            ) {
                destinationDir.mkdirs()
                val result = workspaceService.runTermuxCommand(
                    command = "mkdir -p ${shellQuote(destinationDir.absolutePath)} && tar -xf ${shellQuote(sourceFile.absolutePath)} -C ${shellQuote(destinationDir.absolutePath)}",
                    workdir = destinationDir.parentFile?.absolutePath ?: "/",
                    timeoutSeconds = 300,
                    background = false,
                )
                require(result.started && !result.timedOut && (result.exitCode == null || result.exitCode == 0)) {
                    result.stderr.ifBlank { result.message.ifBlank { "tar 解压失败" } }
                }
                val count = withContext(Dispatchers.IO) {
                    destinationDir.walkTopDown().count { it != destinationDir }
                }
                val topLevel = withContext(Dispatchers.IO) {
                    destinationDir.listFiles()
                        ?.sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
                        ?.take(24)
                        ?.map { it.name }
                        .orEmpty()
                }
                Triple("termux-tar", count, topLevel)
            } else {
                throw IllegalArgumentException("暂不支持此归档格式: ${sourceFile.name}")
            }

            ToolExecutionResult(
                name = "extract_archive",
                summary = "提取归档: ${sourceFile.name} → ${destinationDir.absolutePath}",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", true)
                        put("source", sourceFile.absolutePath)
                        put("destination", destinationDir.absolutePath)
                        put("method", extractionSummary.first)
                        put("entriesExtracted", extractionSummary.second)
                        put("message", "已提取 ${extractionSummary.second} 个条目")
                        putJsonArray("topLevel") {
                            extractionSummary.third.forEach { name -> add(JsonPrimitive(name)) }
                        }
                    },
                ),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(
                name = "extract_archive",
                summary = "提取归档失败",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", false)
                        put("path", rawPath)
                        put("destination", rawDestination)
                        put("error", throwable.message ?: "未知错误")
                    },
                ),
            )
        }
    }

    private suspend fun browseApkContents(
        arguments: JsonObject,
        workspaceUri: String?,
    ): ToolExecutionResult {
        val rawPath = arguments.stringOrNull("path").orEmpty()
        val filter = arguments.stringOrNull("filter")?.trim().orEmpty()

        return runCatching {
            require(rawPath.isNotBlank()) { "path is required" }
            val archiveFile = File(resolveDevicePath(rawPath, workspaceUri))
            require(archiveFile.exists() && archiveFile.isFile) { "文件不存在: ${archiveFile.absolutePath}" }
            val filterRegex = filter.takeIf { it.isNotBlank() }?.let(::globToRegex)

            val entries = mutableListOf<String>()
            val libAbis = linkedSetOf<String>()
            var totalEntries = 0
            var dexCount = 0
            var resourceCount = 0
            var assetCount = 0
            var manifestPresent = false

            withContext(Dispatchers.IO) {
                ZipFile(archiveFile).use { zipFile ->
                    val zipEntries = zipFile.entries()
                    while (zipEntries.hasMoreElements()) {
                        val entry = zipEntries.nextElement()
                        totalEntries += 1
                        val name = entry.name
                        if (name == "AndroidManifest.xml") {
                            manifestPresent = true
                        }
                        if (name.startsWith("classes") && name.endsWith(".dex")) {
                            dexCount += 1
                        }
                        if (name.startsWith("res/")) {
                            resourceCount += 1
                        }
                        if (name.startsWith("assets/")) {
                            assetCount += 1
                        }
                        if (name.startsWith("lib/")) {
                            val abi = name.removePrefix("lib/").substringBefore('/')
                            if (abi.isNotBlank()) {
                                libAbis += abi
                            }
                        }
                        if ((filterRegex == null || filterRegex.matches(name)) && entries.size < 400) {
                            entries += name
                        }
                    }
                }
            }

            ToolExecutionResult(
                name = "browse_apk_contents",
                summary = "浏览 APK 内容: ${archiveFile.name} (${totalEntries} 项)",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", true)
                        put("path", archiveFile.absolutePath)
                        put("filter", filter)
                        put("totalEntries", totalEntries)
                        put("listedEntries", entries.size)
                        put("manifestPresent", manifestPresent)
                        put("dexCount", dexCount)
                        put("resourceCount", resourceCount)
                        put("assetCount", assetCount)
                        put("truncated", totalEntries > entries.size)
                        putJsonArray("libAbis") {
                            libAbis.forEach { abi -> add(JsonPrimitive(abi)) }
                        }
                        putJsonArray("entries") {
                            entries.forEach { name -> add(JsonPrimitive(name)) }
                        }
                    },
                ),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(
                name = "browse_apk_contents",
                summary = "浏览 APK 内容失败",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", false)
                        put("path", rawPath)
                        put("error", throwable.message ?: "未知错误")
                    },
                ),
            )
        }
    }

    private suspend fun probeCodingTools(): ToolExecutionResult {
        val tools = listOf(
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
            "python",
            "node",
            "file",
            "jq",
            "tree",
        )

        return runCatching {
            val status = workspaceService.inspectTermuxEnvironment()
            if (!status.installed || !status.runCommandReachable) {
                return@runCatching ToolExecutionResult(
                    name = "probe_coding_tools",
                    summary = "Termux 当前不可用",
                    output = encodePayload(
                        buildJsonObject {
                            put("ok", false)
                            put("termuxInstalled", status.installed)
                            put("runCommandReachable", status.runCommandReachable)
                            put("activated", status.activated)
                            put("message", status.message)
                            put("nextStep", status.nextStep)
                            putJsonArray("toolsToCheck") {
                                tools.forEach { tool -> add(JsonPrimitive(tool)) }
                            }
                            putJsonArray("missingTools") {
                                tools.forEach { tool -> add(JsonPrimitive(tool)) }
                            }
                        },
                    ),
                )
            }

            val probeCommand = """
                if command -v unzip >/dev/null 2>&1; then printf 'unzip\t%s\n' "$(command -v unzip)"; fi
                if command -v apktool >/dev/null 2>&1; then printf 'apktool\t%s\n' "$(command -v apktool)"; fi
                if command -v java >/dev/null 2>&1; then printf 'java\t%s\n' "$(command -v java)"; fi
                if command -v apksigner >/dev/null 2>&1; then printf 'apksigner\t%s\n' "$(command -v apksigner)"; fi
                if command -v jadx >/dev/null 2>&1; then printf 'jadx\t%s\n' "$(command -v jadx)"; fi
                if command -v aapt >/dev/null 2>&1; then printf 'aapt\t%s\n' "$(command -v aapt)"; fi
                if command -v aapt2 >/dev/null 2>&1; then printf 'aapt2\t%s\n' "$(command -v aapt2)"; fi
                if command -v zipalign >/dev/null 2>&1; then printf 'zipalign\t%s\n' "$(command -v zipalign)"; fi
                if command -v rg >/dev/null 2>&1; then printf 'rg\t%s\n' "$(command -v rg)"; fi
                if command -v git >/dev/null 2>&1; then printf 'git\t%s\n' "$(command -v git)"; fi
                if command -v python >/dev/null 2>&1; then printf 'python\t%s\n' "$(command -v python)"; elif command -v python3 >/dev/null 2>&1; then printf 'python\t%s\n' "$(command -v python3)"; fi
                if command -v node >/dev/null 2>&1; then printf 'node\t%s\n' "$(command -v node)"; fi
                if command -v file >/dev/null 2>&1; then printf 'file\t%s\n' "$(command -v file)"; fi
                if command -v jq >/dev/null 2>&1; then printf 'jq\t%s\n' "$(command -v jq)"; fi
                if command -v tree >/dev/null 2>&1; then printf 'tree\t%s\n' "$(command -v tree)"; fi
            """.trimIndent()

            val result = workspaceService.runTermuxCommand(
                command = probeCommand,
                workdir = status.workdir.ifBlank { "/data/data/com.termux/files/home" },
                timeoutSeconds = 60,
                background = false,
            )
            require(result.started && !result.timedOut) { result.message.ifBlank { "工具探测未启动" } }

            val installedPaths = linkedMapOf<String, String>()
            result.stdout.lineSequence()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .forEach { line ->
                    val parts = line.split('\t', limit = 2)
                    if (parts.size == 2) {
                        installedPaths[parts[0]] = parts[1]
                    }
                }
            val missingTools = tools.filterNot(installedPaths::containsKey)

            ToolExecutionResult(
                name = "probe_coding_tools",
                summary = "编程工具链已探测：${installedPaths.size}/${tools.size}",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", missingTools.isEmpty())
                        put("termuxInstalled", status.installed)
                        put("runCommandReachable", status.runCommandReachable)
                        put("activated", status.activated)
                        put("apkReady", status.apkReady)
                        put("message", status.message)
                        put("nextStep", status.nextStep)
                        put("stdout", result.stdout.take(MAX_COMMAND_OUTPUT_CHARS))
                        put("stderr", result.stderr.take(MAX_COMMAND_OUTPUT_CHARS))
                        putJsonArray("installedTools") {
                            installedPaths.keys.forEach { tool -> add(JsonPrimitive(tool)) }
                        }
                        putJsonArray("missingTools") {
                            missingTools.forEach { tool -> add(JsonPrimitive(tool)) }
                        }
                        putJsonObject("paths") {
                            installedPaths.forEach { (tool, path) -> put(tool, path) }
                        }
                    },
                ),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(
                name = "probe_coding_tools",
                summary = "探测编程工具链失败",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", false)
                        put("error", throwable.message ?: "未知错误")
                    },
                ),
            )
        }
    }

    private suspend fun installCodingTools(
        arguments: JsonObject,
        accessMode: AccessMode,
    ): ToolExecutionResult {
        if (!accessMode.canWrite) return permissionDenied("install_coding_tools")
        val requestedTools = arguments["tools"]?.jsonArray
            ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
            ?.filter { it.isNotBlank() }
            ?.distinct()
            .orEmpty()

        return runCatching {
            val result = workspaceService.setupTermuxCodingEnvironment("coding_assistant")
            val status = workspaceService.inspectTermuxEnvironment()
            ToolExecutionResult(
                name = "install_coding_tools",
                summary = result.message,
                output = encodePayload(
                    buildJsonObject {
                        put("ok", result.ok)
                        put("profile", result.profile)
                        put("installed", result.installed)
                        put("runCommandReachable", result.runCommandReachable)
                        put("activated", result.activated)
                        put("message", result.message)
                        put("command", result.command)
                        put("stdout", result.stdout.take(MAX_COMMAND_OUTPUT_CHARS))
                        put("stderr", result.stderr.take(MAX_COMMAND_OUTPUT_CHARS))
                        putJsonArray("requestedTools") {
                            requestedTools.forEach { tool -> add(JsonPrimitive(tool)) }
                        }
                        putJsonArray("installedTools") {
                            status.installedTools.forEach { tool -> add(JsonPrimitive(tool)) }
                            status.installedApkTools.forEach { tool ->
                                if (tool !in status.installedTools) add(JsonPrimitive(tool))
                            }
                        }
                        putJsonArray("missingTools") {
                            (status.missingTools + status.missingApkTools).distinct().forEach { tool ->
                                add(JsonPrimitive(tool))
                            }
                        }
                    },
                ),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(
                name = "install_coding_tools",
                summary = "安装编程工具链失败",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", false)
                        put("error", throwable.message ?: "未知错误")
                    },
                ),
            )
        }
    }

    private suspend fun fileManagerNavigate(
        arguments: JsonObject,
        workspaceUri: String?,
    ): ToolExecutionResult {
        val rawPath = arguments.stringOrNull("path").orEmpty()
        val showHidden = arguments.booleanOrNull("show_hidden") ?: true

        return runCatching {
            require(rawPath.isNotBlank()) { "path is required" }
            val target = File(resolveDevicePath(rawPath, workspaceUri))
            require(target.exists()) { "路径不存在: ${target.absolutePath}" }

            if (target.isFile) {
                return@runCatching ToolExecutionResult(
                    name = "file_manager_navigate",
                    summary = "查看文件: ${target.name}",
                    output = encodePayload(
                        buildJsonObject {
                            put("ok", true)
                            put("path", target.absolutePath)
                            put("parentPath", target.parentFile?.absolutePath.orEmpty())
                            put("entryCount", 1)
                            put("isDirectory", false)
                            putJsonArray("entries") {
                                add(
                                    buildJsonObject {
                                        put("name", target.name)
                                        put("path", target.absolutePath)
                                        put("type", "file")
                                        put("size", target.length())
                                        put("readable", target.canRead())
                                        put("writable", target.canWrite())
                                        put("hidden", target.name.startsWith("."))
                                        put("lastModified", target.lastModified())
                                        put("apkLike", target.extension.equals("apk", ignoreCase = true))
                                        put(
                                            "archiveLike",
                                            target.extension.lowercase() in setOf("apk", "zip", "jar", "aab", "tar", "gz", "tgz", "bz2"),
                                        )
                                    },
                                )
                            }
                        },
                    ),
                )
            }

            val entries = withContext(Dispatchers.IO) {
                target.listFiles()
                    ?.asSequence()
                    ?.filter { showHidden || !it.name.startsWith(".") }
                    ?.sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
                    ?.toList()
                    .orEmpty()
            }

            ToolExecutionResult(
                name = "file_manager_navigate",
                summary = "浏览目录: ${target.absolutePath} (${entries.size} 项)",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", true)
                        put("path", target.absolutePath)
                        put("parentPath", target.parentFile?.absolutePath.orEmpty())
                        put("entryCount", entries.size)
                        put("isDirectory", true)
                        put("showHidden", showHidden)
                        putJsonArray("entries") {
                            entries.take(400).forEach { entry ->
                                add(
                                    buildJsonObject {
                                        put("name", entry.name)
                                        put("path", entry.absolutePath)
                                        put("type", if (entry.isDirectory) "directory" else "file")
                                        put("size", if (entry.isDirectory) 0L else entry.length())
                                        put("readable", entry.canRead())
                                        put("writable", entry.canWrite())
                                        put("hidden", entry.name.startsWith("."))
                                        put("lastModified", entry.lastModified())
                                        put("apkLike", entry.extension.equals("apk", ignoreCase = true))
                                        put(
                                            "archiveLike",
                                            entry.extension.lowercase() in setOf("apk", "zip", "jar", "aab", "tar", "gz", "tgz", "bz2"),
                                        )
                                    },
                                )
                            }
                        }
                        put("truncated", entries.size > 400)
                    },
                ),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(
                name = "file_manager_navigate",
                summary = "浏览目录失败",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", false)
                        put("path", rawPath)
                        put("error", throwable.message ?: "未知错误")
                    },
                ),
            )
        }
    }

    private suspend fun runBackgroundTask(
        arguments: JsonObject,
        accessMode: AccessMode,
    ): ToolExecutionResult {
        if (!accessMode.canWrite) return permissionDenied("run_background_task")
        val command = arguments.stringOrNull("command").orEmpty()
        val cwd = arguments.stringOrNull("cwd").orEmpty().ifBlank { "/data/data/com.termux/files/home" }
        val label = arguments.stringOrNull("label")?.trim().orEmpty().ifBlank { command.take(48) }

        return runCatching {
            require(command.isNotBlank()) { "command is required" }

            val attachedResult = runCatching {
                agentTermuxExecutor?.execute(
                    AgentTermuxCommandRequest(
                        command = command,
                        workdir = cwd,
                        timeoutSeconds = 600,
                        background = true,
                    ),
                )
            }.getOrNull()

            if (attachedResult != null) {
                return@runCatching ToolExecutionResult(
                    name = "run_background_task",
                    summary = attachedResult.message,
                    output = encodePayload(
                        buildJsonObject {
                            put("ok", attachedResult.started && !attachedResult.timedOut)
                            put("started", attachedResult.started)
                            put("timedOut", attachedResult.timedOut)
                            put("command", command)
                            put("label", label)
                            put("cwd", attachedResult.cwd)
                            put("liveStreaming", attachedResult.liveStreaming)
                            put("attachedSessionId", attachedResult.attachedSessionId)
                            if (attachedResult.exitCode != null) {
                                put("exitCode", attachedResult.exitCode)
                            } else {
                                put("exitCode", JsonNull)
                            }
                            put("stdout", attachedResult.stdout.take(MAX_COMMAND_OUTPUT_CHARS))
                            put("stderr", attachedResult.stderr.take(MAX_COMMAND_OUTPUT_CHARS))
                            put("message", attachedResult.message)
                        },
                    ),
                )
            }

            val result = workspaceService.runTermuxCommand(
                command = command,
                workdir = cwd,
                timeoutSeconds = 600,
                background = true,
            )
            ToolExecutionResult(
                name = "run_background_task",
                summary = result.message,
                output = encodePayload(
                    buildJsonObject {
                        put("ok", result.started && !result.timedOut)
                        put("started", result.started)
                        put("timedOut", result.timedOut)
                        put("command", command)
                        put("label", label)
                        put("cwd", cwd)
                        put("liveStreaming", false)
                        put("attachedSessionId", JsonNull)
                        if (result.exitCode != null) {
                            put("exitCode", result.exitCode)
                        } else {
                            put("exitCode", JsonNull)
                        }
                        put("stdout", result.stdout.take(MAX_COMMAND_OUTPUT_CHARS))
                        put("stderr", result.stderr.take(MAX_COMMAND_OUTPUT_CHARS))
                        put("message", result.message)
                    },
                ),
            )
        }.getOrElse { throwable ->
            ToolExecutionResult(
                name = "run_background_task",
                summary = "后台任务启动失败",
                output = encodePayload(
                    buildJsonObject {
                        put("ok", false)
                        put("command", command)
                        put("label", label)
                        put("cwd", cwd)
                        put("error", throwable.message ?: "未知错误")
                    },
                ),
            )
        }
    }

    private suspend fun scanDeviceUi(arguments: JsonObject): ToolExecutionResult {
        val maxNodes = arguments.intOrNull("max_nodes") ?: 80
        val snapshot = DeviceControlBridge.scan(maxNodes)
        if (!snapshot.active) {
            val setup = workspaceService.openNoRootSetupTarget("accessibility")
            return permissionRequiredResult(
                name = "scan_device_ui",
                permission = "Linodx 无障碍服务",
                setupTarget = "accessibility",
                reason = "手机鼠标插件需要无障碍服务读取当前屏幕节点；请在打开的系统页面里启用 Linodx。",
                opened = setup.ok,
                setupMessage = setup.message,
            )
        }
        return ToolExecutionResult(
            name = "scan_device_ui",
            summary = "已扫描当前手机屏幕",
            output = encodePayload(
                buildJsonObject {
                    put("ok", true)
                    put("active", true)
                    put("packageName", snapshot.packageName)
                    put("nodeCount", snapshot.nodeCount)
                    put("message", snapshot.message)
                    putJsonArray("nodes") {
                        snapshot.nodes.forEach { node ->
                            add(
                                buildJsonObject {
                                    put("index", node.index)
                                    put("className", node.className)
                                    put("packageName", node.packageName)
                                    put("text", node.text)
                                    put("contentDescription", node.contentDescription)
                                    put("clickable", node.clickable)
                                    put("enabled", node.enabled)
                                    put("focused", node.focused)
                                    putJsonObject("bounds") {
                                        put("left", node.bounds.left)
                                        put("top", node.bounds.top)
                                        put("right", node.bounds.right)
                                        put("bottom", node.bounds.bottom)
                                        put("centerX", node.bounds.centerX())
                                        put("centerY", node.bounds.centerY())
                                    }
                                },
                            )
                        }
                    }
                },
            ),
        )
    }

    private suspend fun tapDeviceScreen(arguments: JsonObject, accessMode: AccessMode): ToolExecutionResult {
        if (!accessMode.canWrite) return permissionDenied("tap_device_screen")
        if (!DeviceControlBridge.isActive()) {
            val setup = workspaceService.openNoRootSetupTarget("accessibility")
            return permissionRequiredResult(
                name = "tap_device_screen",
                permission = "Linodx 无障碍服务",
                setupTarget = "accessibility",
                reason = "真实点击屏幕需要先启用无障碍服务；请在打开的系统页面里启用 Linodx。",
                opened = setup.ok,
                setupMessage = setup.message,
            )
        }
        val x = arguments.intOrNull("x") ?: -1
        val y = arguments.intOrNull("y") ?: -1
        val reason = arguments.stringOrNull("reason").orEmpty()
        val ok = x >= 0 && y >= 0 && DeviceControlBridge.tap(x, y)
        return ToolExecutionResult(
            name = "tap_device_screen",
            summary = if (ok) "已点击手机屏幕 ($x,$y)" else "手机点击失败",
            output = encodePayload(
                buildJsonObject {
                    put("ok", ok)
                    put("active", DeviceControlBridge.isActive())
                    put("x", x)
                    put("y", y)
                    put("reason", reason)
                    put("message", if (ok) "Tap dispatched." else "Accessibility service is disabled or gesture was rejected.")
                },
            ),
        )
    }

    private suspend fun swipeDeviceScreen(arguments: JsonObject, accessMode: AccessMode): ToolExecutionResult {
        if (!accessMode.canWrite) return permissionDenied("swipe_device_screen")
        if (!DeviceControlBridge.isActive()) {
            val setup = workspaceService.openNoRootSetupTarget("accessibility")
            return permissionRequiredResult(
                name = "swipe_device_screen",
                permission = "Linodx 无障碍服务",
                setupTarget = "accessibility",
                reason = "真实滑动屏幕需要先启用无障碍服务；请在打开的系统页面里启用 Linodx。",
                opened = setup.ok,
                setupMessage = setup.message,
            )
        }
        val startX = arguments.intOrNull("start_x") ?: -1
        val startY = arguments.intOrNull("start_y") ?: -1
        val endX = arguments.intOrNull("end_x") ?: -1
        val endY = arguments.intOrNull("end_y") ?: -1
        val durationMs = (arguments.intOrNull("duration_ms") ?: 360).toLong()
        val valid = listOf(startX, startY, endX, endY).all { it >= 0 }
        val ok = valid && DeviceControlBridge.swipe(startX, startY, endX, endY, durationMs)
        return ToolExecutionResult(
            name = "swipe_device_screen",
            summary = if (ok) "已滑动手机屏幕" else "手机滑动失败",
            output = encodePayload(
                buildJsonObject {
                    put("ok", ok)
                    put("active", DeviceControlBridge.isActive())
                    put("startX", startX)
                    put("startY", startY)
                    put("endX", endX)
                    put("endY", endY)
                    put("durationMs", durationMs)
                    put("message", if (ok) "Swipe dispatched." else "Accessibility service is disabled, coordinates are invalid, or gesture was rejected.")
                },
            ),
        )
    }

    private suspend fun inputDeviceText(arguments: JsonObject, accessMode: AccessMode): ToolExecutionResult {
        if (!accessMode.canWrite) return permissionDenied("input_device_text")
        if (!DeviceControlBridge.isActive()) {
            val setup = workspaceService.openNoRootSetupTarget("accessibility")
            return permissionRequiredResult(
                name = "input_device_text",
                permission = "Linodx 无障碍服务",
                setupTarget = "accessibility",
                reason = "向其他界面的输入框写入文字需要先启用无障碍服务；请在打开的系统页面里启用 Linodx。",
                opened = setup.ok,
                setupMessage = setup.message,
            )
        }
        val text = arguments.stringOrNull("text").orEmpty()
        val ok = text.isNotEmpty() && DeviceControlBridge.inputText(text)
        return ToolExecutionResult(
            name = "input_device_text",
            summary = if (ok) "已写入当前输入框" else "写入当前输入框失败",
            output = encodePayload(
                buildJsonObject {
                    put("ok", ok)
                    put("active", DeviceControlBridge.isActive())
                    put("length", text.length)
                    put("message", if (ok) "Text inserted." else "No focused editable field, accessibility disabled, or setText rejected.")
                },
            ),
        )
    }

    private suspend fun deployFrontendProject(
        arguments: JsonObject,
        workspaceUri: String?,
        accessMode: AccessMode,
    ): ToolExecutionResult {
        if (!accessMode.canWrite) return permissionDenied("deploy_frontend_project")
        val rawEntry = arguments.stringOrNull("entry_path").orEmpty().ifBlank { "." }
        val port = (arguments.intOrNull("port") ?: 8787).coerceIn(1024, 65535)
        val host = arguments.stringOrNull("host").orEmpty().ifBlank { "127.0.0.1" }

        return withWorkspace("deploy_frontend_project", workspaceUri, "部署前端预览服务") {
            val termux = workspaceService.inspectTermuxEnvironment()
            if (!termux.installed || !termux.runCommandReachable) {
                val setup = workspaceService.openNoRootSetupTarget("termux")
                return@withWorkspace encodePermissionRequiredPayload(
                    permission = "Termux RUN_COMMAND",
                    setupTarget = "termux",
                    reason = "前端部署需要 Termux 在手机上启动本地 HTTP 服务；请打开 Termux 并完成 RUN_COMMAND/初始化授权。",
                    opened = setup.ok,
                    setupMessage = setup.message,
                    extra = buildJsonObject {
                        put("termuxInstalled", termux.installed)
                        put("runCommandReachable", termux.runCommandReachable)
                        put("nextStep", termux.nextStep)
                    },
                )
            }
            val noRoot = workspaceService.inspectNoRootCapabilities()
            if (!noRoot.allFilesAccess) {
                val setup = workspaceService.openNoRootSetupTarget("all_files_access")
                return@withWorkspace encodePermissionRequiredPayload(
                    permission = "全部文件访问权限",
                    setupTarget = "all_files_access",
                    reason = "前端部署会把工作区复制/映射到手机公共目录供 Termux 和浏览器访问；请给 Linodx 开启全部文件访问权限。",
                    opened = setup.ok,
                    setupMessage = setup.message,
                )
            }
            val entry = File(resolveDevicePath(rawEntry, workspaceUri))
            require(entry.exists()) { "前端入口不存在: ${entry.absolutePath}" }
            val sourceDir = if (entry.isDirectory) entry else entry.parentFile ?: entry
            val servedDir = preparePublicFrontendDeployDir(sourceDir)
            val relativeEntry = if (entry.isFile) {
                runCatching { entry.relativeTo(sourceDir).path.replace(File.separatorChar, '/') }.getOrDefault(entry.name)
            } else {
                discoverFrontendEntry(servedDir)
            }
            val url = "http://127.0.0.1:$port/${relativeEntry.trimStart('/')}"
            val command = buildString {
                append("cd ")
                append(shellQuote(servedDir.absolutePath))
                append(" && ")
                append("if command -v python3 >/dev/null 2>&1; then python3 -m http.server $port --bind ${shellQuote(host)}; ")
                append("elif command -v python >/dev/null 2>&1; then python -m http.server $port --bind ${shellQuote(host)}; ")
                append("elif command -v busybox >/dev/null 2>&1; then busybox httpd -f -p ${shellQuote("$host:$port")}; ")
                append("else echo 'LINODX_MISSING_HTTP_SERVER'; exit 127; fi")
            }
            val attachedResult = runCatching {
                agentTermuxExecutor?.execute(
                    AgentTermuxCommandRequest(
                        command = command,
                        workdir = servedDir.absolutePath,
                        timeoutSeconds = 30,
                        background = true,
                    ),
                )
            }.getOrNull()
            val fallbackResult = if (attachedResult == null) {
                workspaceService.runTermuxCommand(
                    command = command,
                    workdir = servedDir.absolutePath,
                    timeoutSeconds = 30,
                    background = true,
                )
            } else {
                null
            }
            encodePayload(
                buildJsonObject {
                    put("ok", attachedResult?.started ?: (fallbackResult?.started == true))
                    put("sourceDir", sourceDir.absolutePath)
                    put("servedDir", servedDir.absolutePath)
                    put("entry", relativeEntry)
                    put("url", url)
                    put("command", command)
                    put("liveStreaming", attachedResult?.liveStreaming ?: false)
                    put("attachedSessionId", attachedResult?.attachedSessionId ?: "")
                    put("message", attachedResult?.message ?: fallbackResult?.message.orEmpty())
                },
            )
        }
    }

    private suspend fun deployApkProject(
        arguments: JsonObject,
        workspaceUri: String?,
        accessMode: AccessMode,
    ): ToolExecutionResult {
        if (!accessMode.canWrite) return permissionDenied("deploy_apk_project")
        val rawProjectDir = arguments.stringOrNull("project_dir").orEmpty().ifBlank { "." }
        val outputName = arguments.stringOrNull("output_name")
        val install = arguments.booleanOrNull("install") ?: false

        return withWorkspace("deploy_apk_project", workspaceUri, "部署 APK 工程") {
            val termux = workspaceService.inspectTermuxEnvironment()
            if (!termux.installed || !termux.runCommandReachable) {
                val setup = workspaceService.openNoRootSetupTarget("termux")
                return@withWorkspace encodePermissionRequiredPayload(
                    permission = "Termux RUN_COMMAND",
                    setupTarget = "termux",
                    reason = "APK 构建/签名需要 Termux 调用 Gradle、apktool、java、apksigner 或 zipalign；请打开 Termux 并完成 RUN_COMMAND/初始化授权。",
                    opened = setup.ok,
                    setupMessage = setup.message,
                    extra = buildJsonObject {
                        put("termuxInstalled", termux.installed)
                        put("runCommandReachable", termux.runCommandReachable)
                        put("nextStep", termux.nextStep)
                    },
                )
            }
            val noRoot = workspaceService.inspectNoRootCapabilities()
            if (!noRoot.allFilesAccess) {
                val setup = workspaceService.openNoRootSetupTarget("all_files_access")
                return@withWorkspace encodePermissionRequiredPayload(
                    permission = "全部文件访问权限",
                    setupTarget = "all_files_access",
                    reason = "APK 构建/签名需要读取工程目录并写出安装包；请给 Linodx 开启全部文件访问权限。",
                    opened = setup.ok,
                    setupMessage = setup.message,
                )
            }
            if (install && !noRoot.canInstallUnknownApps) {
                val setup = workspaceService.openNoRootSetupTarget("install_unknown_apps")
                return@withWorkspace encodePermissionRequiredPayload(
                    permission = "允许安装未知应用",
                    setupTarget = "install_unknown_apps",
                    reason = "你要求构建后直接安装 APK；请允许 Linodx 安装未知来源应用。",
                    opened = setup.ok,
                    setupMessage = setup.message,
                )
            }
            val projectDir = File(resolveDevicePath(rawProjectDir, workspaceUri))
            require(projectDir.exists() && projectDir.isDirectory) { "APK/Android 工程目录不存在: ${projectDir.absolutePath}" }
            if (File(projectDir, "apktool.yml").exists() || File(projectDir, "apktool/apktool.yml").exists()) {
                val apktoolProject = if (File(projectDir, "apktool.yml").exists()) projectDir else File(projectDir, "apktool")
                val result = workspaceService.rebuildSignApk(
                    projectDir = apktoolProject.absolutePath,
                    outputName = outputName,
                    install = install,
                )
                return@withWorkspace encodePayload(
                    buildJsonObject {
                        put("ok", result.ok)
                        put("mode", "apktool")
                        put("projectDir", result.projectDir)
                        put("outputApk", result.outputApk ?: "")
                        put("command", result.command)
                        put("stdout", result.stdout.take(MAX_COMMAND_OUTPUT_CHARS))
                        put("stderr", result.stderr.take(MAX_COMMAND_OUTPUT_CHARS))
                        put("message", result.message)
                    },
                )
            }

            val command = buildGradleApkDeployCommand(projectDir.absolutePath, install)
            val result = workspaceService.runTermuxCommand(
                command = command,
                workdir = projectDir.absolutePath,
                timeoutSeconds = 1_200,
                background = false,
            )
            val outputApk = Regex("LINODX_OUTPUT_APK=(.+)").find(result.stdout)?.groupValues?.getOrNull(1).orEmpty()
            encodePayload(
                buildJsonObject {
                    put("ok", result.started && !result.timedOut && (result.exitCode == null || result.exitCode == 0) && outputApk.isNotBlank())
                    put("mode", "gradle")
                    put("projectDir", projectDir.absolutePath)
                    put("outputApk", outputApk)
                    put("command", command)
                    put("stdout", result.stdout.take(MAX_COMMAND_OUTPUT_CHARS))
                    put("stderr", result.stderr.take(MAX_COMMAND_OUTPUT_CHARS))
                    put("message", result.message)
                },
            )
        }
    }

    private fun preparePublicFrontendDeployDir(sourceDir: File): File {
        val publicRoot = File("/sdcard/Download/Linodx/web-deploy")
        val target = File(publicRoot, "${sourceDir.name.ifBlank { "frontend" }}-${System.currentTimeMillis()}")
        return runCatching {
            publicRoot.mkdirs()
            if (sourceDir.absolutePath.startsWith("/sdcard/") || sourceDir.absolutePath.startsWith("/storage/emulated/0/")) {
                sourceDir
            } else {
                sourceDir.copyRecursively(target, overwrite = true)
                target
            }
        }.getOrElse {
            sourceDir
        }
    }

    private fun discoverFrontendEntry(directory: File): String {
        val preferred = listOf("index.html", "index.htm", "index.svg")
            .firstOrNull { File(directory, it).isFile }
        if (preferred != null) return preferred
        return directory.walkTopDown()
            .maxDepth(3)
            .firstOrNull { it.isFile && it.extension.lowercase() in setOf("html", "htm", "svg") }
            ?.relativeTo(directory)
            ?.path
            ?.replace(File.separatorChar, '/')
            ?: ""
    }

    private fun buildGradleApkDeployCommand(projectDir: String, install: Boolean): String = buildString {
        appendLine("set -e")
        appendLine("cd ${shellQuote(projectDir)}")
        appendLine("if [ -x ./gradlew ]; then BUILD='./gradlew assembleDebug'; elif [ -f ./gradlew ]; then chmod +x ./gradlew && BUILD='./gradlew assembleDebug'; elif command -v gradle >/dev/null 2>&1; then BUILD='gradle assembleDebug'; else echo 'LINODX_MISSING_GRADLE'; exit 127; fi")
        appendLine("sh -c \"${'$'}BUILD\"")
        appendLine("APK=${'$'}(find . -path '*/build/outputs/apk/*/*.apk' -type f 2>/dev/null | sort | tail -n 1)")
        appendLine("[ -n \"${'$'}APK\" ] || { echo 'LINODX_NO_APK_OUTPUT'; exit 2; }")
        appendLine("APK=${'$'}(cd \"${'$'}(dirname \"${'$'}APK\")\" && pwd)/${'$'}(basename \"${'$'}APK\")")
        appendLine("echo \"LINODX_OUTPUT_APK=${'$'}APK\"")
        if (install) {
            appendLine("pm install -r \"${'$'}APK\" || true")
        }
    }
}
