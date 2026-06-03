package com.linbo.androidassistant.model

import kotlinx.serialization.Serializable
import java.util.UUID

const val DEFAULT_TERMINAL_CWD = "/data/data/com.termux/files/home"
const val DEFAULT_LOCAL_TERMINAL_CWD = "/sdcard"

@Serializable
enum class TerminalBackend {
    LOCAL_PTY,
    TERMUX,
}

val TerminalBackend.label: String
    get() = when (this) {
        TerminalBackend.LOCAL_PTY -> "Android PTY"
        TerminalBackend.TERMUX -> "Termux Runner"
    }

val TerminalBackend.summary: String
    get() = when (this) {
        TerminalBackend.LOCAL_PTY -> "Persistent shell with retained cwd and session state."
        TerminalBackend.TERMUX -> "Runs real Termux tools such as Gradle, Node, Python, rg, and apktool."
    }

fun defaultTerminalCwdForBackend(
    backend: TerminalBackend,
    preferredPath: String? = null,
): String {
    val preferred = preferredPath?.trim().orEmpty()
    return when (backend) {
        TerminalBackend.LOCAL_PTY -> when {
            preferred.isBlank() -> DEFAULT_LOCAL_TERMINAL_CWD
            preferred.startsWith(DEFAULT_TERMINAL_CWD) -> DEFAULT_LOCAL_TERMINAL_CWD
            else -> preferred
        }

        TerminalBackend.TERMUX -> if (preferred.isBlank()) DEFAULT_TERMINAL_CWD else preferred
    }
}

@Serializable
enum class TerminalLineKind {
    COMMAND,
    STDOUT,
    STDERR,
    SYSTEM,
}

@Serializable
data class TerminalOutputLine(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val kind: TerminalLineKind = TerminalLineKind.STDOUT,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class TerminalSession(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "终端 1",
    val backend: TerminalBackend = TerminalBackend.LOCAL_PTY,
    val cwd: String = defaultTerminalCwdForBackend(TerminalBackend.LOCAL_PTY),
    val input: String = "",
    val lines: List<TerminalOutputLine> = emptyList(),
    val linkedWorkspacePath: String? = null,
    val lastCommand: String? = null,
    val running: Boolean = false,
    val activeRunId: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    companion object {
        fun fresh(
            index: Int = 1,
            backend: TerminalBackend = TerminalBackend.LOCAL_PTY,
            cwd: String = defaultTerminalCwdForBackend(backend),
            linkedWorkspacePath: String? = null,
        ): TerminalSession = TerminalSession(
            title = "终端 $index",
            backend = backend,
            cwd = defaultTerminalCwdForBackend(backend, cwd),
            lines = initialTerminalLines(
                backend = backend,
                cwd = defaultTerminalCwdForBackend(backend, cwd),
                linkedWorkspacePath = linkedWorkspacePath,
            ),
            linkedWorkspacePath = linkedWorkspacePath,
        )
    }
}

@Serializable
data class TerminalSnapshot(
    val sessions: List<TerminalSession>,
    val currentSessionId: String,
) {
    companion object {
        fun initial(
            backend: TerminalBackend = TerminalBackend.LOCAL_PTY,
            cwd: String = defaultTerminalCwdForBackend(backend),
            linkedWorkspacePath: String? = null,
        ): TerminalSnapshot {
            val session = TerminalSession.fresh(
                index = 1,
                backend = backend,
                cwd = cwd,
                linkedWorkspacePath = linkedWorkspacePath,
            )
            return TerminalSnapshot(
                sessions = listOf(session),
                currentSessionId = session.id,
            )
        }
    }
}

private fun initialTerminalLines(
    backend: TerminalBackend,
    cwd: String,
    linkedWorkspacePath: String?,
): List<TerminalOutputLine> = buildList {
    add(
        TerminalOutputLine(
            text = if (backend == TerminalBackend.LOCAL_PTY) "Android PTY ready" else "Termux Runner ready",
            kind = TerminalLineKind.SYSTEM,
        ),
    )
    add(TerminalOutputLine(text = "backend: ${backend.label}", kind = TerminalLineKind.SYSTEM))
    add(TerminalOutputLine(text = "cwd: $cwd", kind = TerminalLineKind.SYSTEM))
    linkedWorkspacePath?.takeIf { it.isNotBlank() }?.let { path ->
        add(TerminalOutputLine(text = "workspace: $path", kind = TerminalLineKind.SYSTEM))
    }
    add(TerminalOutputLine(text = "$ pwd", kind = TerminalLineKind.COMMAND))
    add(TerminalOutputLine(text = cwd, kind = TerminalLineKind.STDOUT))
    add(
        TerminalOutputLine(
            text = if (backend == TerminalBackend.LOCAL_PTY) {
                "Try: ls  |  cd /sdcard  |  pwd  |  git status  |  echo hello"
            } else {
                "Try: ls  |  git status  |  rg MainActivity  |  ./gradlew assembleDebug"
            },
            kind = TerminalLineKind.SYSTEM,
        ),
    )
}

enum class ToolHostKind(val title: String) {
    TERMINAL("Android Terminal"),
    WORKSPACE("Workspace"),
    APK("APK"),
    SHIZUKU("Shizuku"),
    ROOT("Root"),
    FRIDA("Frida"),
    XPOSED("Xposed"),
}

data class ToolHostStatus(
    val kind: ToolHostKind,
    val available: Boolean,
    val summary: String,
    val detail: String,
)

object ToolHostCatalog {
    fun build(
        settings: AssistantSettings,
        currentSession: TerminalSession?,
        termuxInstalled: Boolean,
    ): List<ToolHostStatus> {
        val backend = currentSession?.backend ?: TerminalBackend.LOCAL_PTY
        val workspacePath = currentSession?.linkedWorkspacePath
            ?: settings.workspaceUri
            ?: settings.workspaceName
            ?: ""
        val workspaceReady = workspacePath.isNotBlank()
        val apkReady = workspacePath.endsWith(".apk", ignoreCase = true) ||
            settings.workspaceName.orEmpty().contains("APK", ignoreCase = true)

        return listOf(
            ToolHostStatus(
                kind = ToolHostKind.TERMINAL,
                available = backend == TerminalBackend.LOCAL_PTY || termuxInstalled,
                summary = when (backend) {
                    TerminalBackend.LOCAL_PTY -> "当前后端：${backend.label}"
                    TerminalBackend.TERMUX -> if (termuxInstalled) {
                        "当前后端：${backend.label}"
                    } else {
                        "未检测到 Termux"
                    }
                },
                detail = when (backend) {
                    TerminalBackend.LOCAL_PTY -> backend.summary
                    TerminalBackend.TERMUX -> if (termuxInstalled) {
                        backend.summary
                    } else {
                        "安装并授权 Termux 后，这里才会变成真实的工具链终端。"
                    }
                },
            ),
            ToolHostStatus(
                kind = ToolHostKind.WORKSPACE,
                available = workspaceReady,
                summary = if (workspaceReady) "工作区已联动" else "等待连接工作区",
                detail = if (workspaceReady) {
                    currentSession?.linkedWorkspacePath ?: settings.workspaceName.orEmpty()
                } else {
                    "连接文件夹、单文件、APK 或 /sdcard 后，终端 cwd 和代码空间会保持同步。"
                },
            ),
            ToolHostStatus(
                kind = ToolHostKind.APK,
                available = apkReady,
                summary = if (apkReady) "APK 流水线就绪" else "等待 APK 项目",
                detail = if (apkReady) {
                    "当前已经是 APK 工作区，可继续解包、搜索、补丁和重打包。"
                } else {
                    "接入 APK 或已安装应用后，这里会承接解包、patch 和 rebuild 流程。"
                },
            ),
            ToolHostStatus(
                kind = ToolHostKind.SHIZUKU,
                available = false,
                summary = "待接入",
                detail = "后续会把高权限但免 Root 的文件和包管理能力挂到这里。",
            ),
            ToolHostStatus(
                kind = ToolHostKind.ROOT,
                available = false,
                summary = "按需启用",
                detail = "后续会把 su 或 Magisk 授权后的高权限命令统一接到这里。",
            ),
            ToolHostStatus(
                kind = ToolHostKind.FRIDA,
                available = false,
                summary = "按需启用",
                detail = "Frida 动态注入需要 Termux 安装 frida-tools (Root) 或 Zygisk+FridaGadget (无 Root)。使用 install_frida_server 工具部署。",
            ),
            ToolHostStatus(
                kind = ToolHostKind.XPOSED,
                available = false,
                summary = "按需启用",
                detail = "Xposed Hook 需要 LSPosed + Magisk 环境。使用 setup_xposed_module 工具配置。",
            ),
        )
    }
}
