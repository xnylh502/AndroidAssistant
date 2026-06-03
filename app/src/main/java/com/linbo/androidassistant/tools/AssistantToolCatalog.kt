package com.linbo.androidassistant.tools

import com.linbo.androidassistant.model.AccessMode
import com.linbo.androidassistant.model.ModelCatalog
import com.linbo.androidassistant.model.ModelTier

enum class ToolCategory(val label: String) {
    WORKSPACE("Workspace"),
    SEARCH("Search"),
    ENVIRONMENT("Environment"),
    TASK("Task"),
    SETUP("Setup"),
    EDIT("Edit"),
    COMMAND("Command"),
    DEVICE("Device"),
    DEPLOY("Deploy"),
    APK("APK"),
    ROOT("Root"),
    HOOK("Hook"),
    FRIDA("Frida"),
    NETWORK("Network"),
    REVERSE("Reverse"),
}

data class AssistantToolDescriptor(
    val id: String,
    val title: String,
    val category: ToolCategory,
    val requiresWriteAccess: Boolean = false,
    val description: String,
    val usageHint: String,
)

object AssistantToolCatalog {
    private val descriptors: List<AssistantToolDescriptor> = listOf(
        AssistantToolDescriptor(
            id = "task",
            title = "Task checkpoint",
            category = ToolCategory.TASK,
            description = "Record the current objective, progress state, and next action for the session.",
            usageHint = "Use it before or during multi-step coding tasks so the workbench keeps a clear active task.",
        ),
        AssistantToolDescriptor(
            id = "todo_write",
            title = "Todo list",
            category = ToolCategory.TASK,
            description = "Replace the session todo list with the latest checklist.",
            usageHint = "Send the full latest todo list, not just a delta, whenever the plan changes.",
        ),
        AssistantToolDescriptor(
            id = "list_files",
            title = "List files",
            category = ToolCategory.WORKSPACE,
            description = "Inspect directories and discover the workspace structure.",
            usageHint = "Start unknown projects here before reading or editing files.",
        ),
        AssistantToolDescriptor(
            id = "read_file",
            title = "Read file",
            category = ToolCategory.WORKSPACE,
            description = "Read a single text file from the workspace.",
            usageHint = "Read the nearby context before editing instead of guessing from file names.",
        ),
        AssistantToolDescriptor(
            id = "search_text",
            title = "Search text",
            category = ToolCategory.SEARCH,
            description = "Search symbols, strings, routes, layout IDs, or code patterns across the workspace.",
            usageHint = "Use it to locate entry points and related files before applying changes.",
        ),
        AssistantToolDescriptor(
            id = "inspect_android_environment",
            title = "Inspect Android",
            category = ToolCategory.ENVIRONMENT,
            description = "Check Android version, app permissions, and developer tools available on the device.",
            usageHint = "Run this first when the request depends on storage, install, or device capabilities.",
        ),
        AssistantToolDescriptor(
            id = "inspect_termux_environment",
            title = "Inspect Termux",
            category = ToolCategory.ENVIRONMENT,
            description = "Verify whether Termux, RUN_COMMAND, and common coding tools are available.",
            usageHint = "Run it before git, npm, gradle, python, or shell-heavy coding workflows.",
        ),
        AssistantToolDescriptor(
            id = "inspect_no_root_capabilities",
            title = "Inspect no-root power",
            category = ToolCategory.ENVIRONMENT,
            description = "Summarize what can still be done without root on this phone.",
            usageHint = "Use it when the task touches system boundaries but the device may not be rooted.",
        ),
        AssistantToolDescriptor(
            id = "inspect_root_access",
            title = "Inspect root",
            category = ToolCategory.ROOT,
            description = "Check whether a usable su or Magisk path is available.",
            usageHint = "Always confirm root access before attempting privileged commands.",
        ),
        AssistantToolDescriptor(
            id = "open_environment_setup",
            title = "Open setup page",
            category = ToolCategory.SETUP,
            description = "Open the relevant setup or install surface for required tools.",
            usageHint = "Use it when the user needs to be guided into a specific Android settings or install page.",
        ),
        AssistantToolDescriptor(
            id = "open_no_root_setup",
            title = "Open permission page",
            category = ToolCategory.SETUP,
            description = "Open the exact Android permission screen needed for storage or overlay access.",
            usageHint = "Prefer opening the right screen instead of only describing where it is.",
        ),
        AssistantToolDescriptor(
            id = "get_termux_bootstrap_script",
            title = "Termux bootstrap",
            category = ToolCategory.SETUP,
            description = "Generate a one-shot Termux bootstrap script.",
            usageHint = "Use it when RUN_COMMAND is unavailable and the user needs a copy-paste script.",
        ),
        AssistantToolDescriptor(
            id = "multiedit",
            title = "MultiEdit",
            category = ToolCategory.EDIT,
            requiresWriteAccess = true,
            description = "Apply multiple exact replacements to the same file in one atomic write.",
            usageHint = "Prefer it when several related replacements are needed in the same file.",
        ),
        AssistantToolDescriptor(
            id = "apply_patch",
            title = "Patch file",
            category = ToolCategory.EDIT,
            requiresWriteAccess = true,
            description = "Apply either an exact replacement edit or a structured patch_text block.",
            usageHint = "Use patch_text for bundled add/update/delete work; use old_text/new_text for one precise replacement.",
        ),
        AssistantToolDescriptor(
            id = "write_file",
            title = "Write file",
            category = ToolCategory.EDIT,
            requiresWriteAccess = true,
            description = "Write a whole file or create a brand-new file.",
            usageHint = "Use it for new files or deliberate full rewrites, not routine surgical edits.",
        ),
        AssistantToolDescriptor(
            id = "run_shell",
            title = "Run shell",
            category = ToolCategory.COMMAND,
            requiresWriteAccess = true,
            description = "Run a non-interactive shell command inside the current file workspace.",
            usageHint = "Use it for light inspection, build, grep, git, or verification commands.",
        ),
        AssistantToolDescriptor(
            id = "run_termux_command",
            title = "Run Termux",
            category = ToolCategory.COMMAND,
            requiresWriteAccess = true,
            description = "Run real coding commands through Termux RUN_COMMAND.",
            usageHint = "Prefer it for npm, python, gradle, git, jadx, apktool, or other heavier toolchains.",
        ),
        AssistantToolDescriptor(
            id = "setup_termux_coding_environment",
            title = "Setup Termux",
            category = ToolCategory.SETUP,
            requiresWriteAccess = true,
            description = "Repair or bootstrap the phone-side coding toolchain.",
            usageHint = "Use it when ripgrep, Java, Node, Python, or APK tools are missing.",
        ),
        AssistantToolDescriptor(
            id = "unpack_apk",
            title = "Unpack APK",
            category = ToolCategory.APK,
            requiresWriteAccess = true,
            description = "Run the full APK unpack pipeline using apktool, unzip, and JADX when available.",
            usageHint = "Use it as the entry point for APK analysis instead of ad-hoc command chains.",
        ),
        AssistantToolDescriptor(
            id = "inspect_apk_project",
            title = "Inspect APK project",
            category = ToolCategory.APK,
            description = "Inspect an unpacked APK project structure, entry points, and file counts.",
            usageHint = "Use it before editing to understand where manifests, smali, and resources live.",
        ),
        AssistantToolDescriptor(
            id = "search_apk_project",
            title = "Search APK project",
            category = ToolCategory.APK,
            description = "Search unpacked apktool or JADX output for strings, classes, XML IDs, or switches.",
            usageHint = "Use it before editing XML or smali so modifications target the right file.",
        ),
        AssistantToolDescriptor(
            id = "read_apk_project_file",
            title = "Read APK file",
            category = ToolCategory.APK,
            description = "Read a text file from an unpacked APK project.",
            usageHint = "Always read the current content before patching an unpacked APK file.",
        ),
        AssistantToolDescriptor(
            id = "patch_apk_project_file",
            title = "Patch APK file",
            category = ToolCategory.APK,
            requiresWriteAccess = true,
            description = "Apply a precise text patch to XML, smali, or other unpacked APK project files.",
            usageHint = "Use it after search and read have confirmed the exact file and target block.",
        ),
        AssistantToolDescriptor(
            id = "rebuild_sign_apk",
            title = "Rebuild APK",
            category = ToolCategory.APK,
            requiresWriteAccess = true,
            description = "Rebuild, align, sign, and optionally install a modified APK.",
            usageHint = "Use it as the closing step after unpacked APK edits are complete.",
        ),
        AssistantToolDescriptor(
            id = "configure_root_access",
            title = "Configure root",
            category = ToolCategory.ROOT,
            requiresWriteAccess = true,
            description = "Request and validate root access for the app.",
            usageHint = "Only use it on devices that are already rooted and expected to grant su.",
        ),
        AssistantToolDescriptor(
            id = "run_root_command",
            title = "Run root command",
            category = ToolCategory.ROOT,
            requiresWriteAccess = true,
            description = "Run a non-interactive command through su -c.",
            usageHint = "Keep the command narrow and verify root access first.",
        ),
        /* ─── 增强工具链 ─── */
        AssistantToolDescriptor(
            id = "extract_archive",
            title = "Extract archive",
            category = ToolCategory.WORKSPACE,
            requiresWriteAccess = true,
            description = "Extract ZIP, TAR, GZ, JAR, DEX or any archive file in the workspace.",
            usageHint = "Use it when the user wants to view contents of compressed files or APK internals.",
        ),
        AssistantToolDescriptor(
            id = "browse_apk_contents",
            title = "Browse APK",
            category = ToolCategory.APK,
            description = "List and browse internal structure of an APK or JAR file without extracting.",
            usageHint = "Use it for quick inspection of APK contents, classes, resources and manifest.",
        ),
        AssistantToolDescriptor(
            id = "probe_coding_tools",
            title = "Probe tools",
            category = ToolCategory.ENVIRONMENT,
            description = "Check which coding assistant tools are installed: unzip, apktool, java, apksigner, jadx, aapt, aapt2, zipalign, rg, git.",
            usageHint = "Run at session start to know what tools are available before choosing commands.",
        ),
        AssistantToolDescriptor(
            id = "install_coding_tools",
            title = "Install tools",
            category = ToolCategory.SETUP,
            requiresWriteAccess = true,
            description = "Install missing coding assistant tools via Termux: unzip, apktool, java, apksigner, jadx, aapt, zipalign, rg.",
            usageHint = "Use when probe_coding_tools shows missing essential tools.",
        ),
        AssistantToolDescriptor(
            id = "file_manager_navigate",
            title = "Navigate files",
            category = ToolCategory.WORKSPACE,
            description = "Navigate to a directory and list its contents with file sizes, types, and permissions.",
            usageHint = "Use it for MT-manager style file browsing beyond the connected workspace.",
        ),
        AssistantToolDescriptor(
            id = "run_background_task",
            title = "Background task",
            category = ToolCategory.COMMAND,
            requiresWriteAccess = true,
            description = "Run a long-running command in background through Termux, streaming output to terminal panel.",
            usageHint = "Use for builds, tests, or server starts that take more than a few seconds.",
        ),
        /* ─── 逆向工程工具链 (移植自 JsxposedX) ─── */
        AssistantToolDescriptor(
            id = "scan_device_ui",
            title = "Scan device UI",
            category = ToolCategory.DEVICE,
            description = "Scan the current Android screen through the Linodx Accessibility service and return clickable text, descriptions, classes, and bounds.",
            usageHint = "Use before touch automation so the agent can identify what is currently visible on the phone.",
        ),
        AssistantToolDescriptor(
            id = "tap_device_screen",
            title = "Tap screen",
            category = ToolCategory.DEVICE,
            requiresWriteAccess = true,
            description = "Perform a real tap gesture on the phone screen through the enabled Accessibility service.",
            usageHint = "Use coordinates from scan_device_ui bounds; requires the user to enable Linodx in Android Accessibility settings.",
        ),
        AssistantToolDescriptor(
            id = "swipe_device_screen",
            title = "Swipe screen",
            category = ToolCategory.DEVICE,
            requiresWriteAccess = true,
            description = "Perform a real swipe gesture on the phone screen through the enabled Accessibility service.",
            usageHint = "Use for scrolling lists, opening panels, or navigating mobile UI.",
        ),
        AssistantToolDescriptor(
            id = "input_device_text",
            title = "Input text",
            category = ToolCategory.DEVICE,
            requiresWriteAccess = true,
            description = "Set text into the focused editable field on the current Android screen through Accessibility.",
            usageHint = "Tap or focus an input field first, then call this tool with the text to insert.",
        ),
        AssistantToolDescriptor(
            id = "deploy_frontend_project",
            title = "Deploy frontend",
            category = ToolCategory.DEPLOY,
            requiresWriteAccess = true,
            description = "Serve a frontend folder or HTML/SVG file on the phone through Termux and return a local browser URL.",
            usageHint = "Use when the user wants a web game, SVG animation, or frontend UI immediately previewable in a browser.",
        ),
        AssistantToolDescriptor(
            id = "deploy_apk_project",
            title = "Deploy APK",
            category = ToolCategory.DEPLOY,
            requiresWriteAccess = true,
            description = "Build an Android Gradle project or rebuild/sign an apktool project and return the generated APK path.",
            usageHint = "Use after writing app code or patching an unpacked APK to produce an installable APK.",
        ),
        AssistantToolDescriptor(
            id = "analyze_dex",
            title = "Analyze DEX",
            category = ToolCategory.REVERSE,
            description = "Decompile and analyze DEX bytecode from an APK: list classes, packages, methods, and decompile to smali.",
            usageHint = "Use it to inspect Java/Kotlin class structure, find hook targets, and understand app logic before patching.",
        ),
        AssistantToolDescriptor(
            id = "analyze_native_lib",
            title = "Analyze native lib",
            category = ToolCategory.REVERSE,
            description = "Analyze SO/ELF native libraries: list exported/imported symbols, JNI functions, sections, and architecture info.",
            usageHint = "Use it for reverse engineering native code, finding JNI_OnLoad, and understanding native method registration.",
        ),
        AssistantToolDescriptor(
            id = "inspect_apk_signature",
            title = "Inspect APK signature",
            category = ToolCategory.REVERSE,
            description = "Inspect APK signing info: v1/v2/v3 scheme, signer certificates, digest algorithms, and verify signature integrity.",
            usageHint = "Use it before patching APKs to understand signing requirements and plan signature bypass.",
        ),
        AssistantToolDescriptor(
            id = "frida_inject",
            title = "Frida inject",
            category = ToolCategory.FRIDA,
            requiresWriteAccess = true,
            description = "Inject Frida into a running process for dynamic instrumentation. Supports both root (frida-server) and no-root (Zygisk+FridaGadget) modes.",
            usageHint = "Use it for runtime hooking, bypassing SSL pinning, and dynamic analysis. Requires Termux with frida-tools installed.",
        ),
        AssistantToolDescriptor(
            id = "frida_run_script",
            title = "Frida run script",
            category = ToolCategory.FRIDA,
            requiresWriteAccess = true,
            description = "Run a Frida JavaScript hook script against a target app. Supports Fx syntax sugar API for simplified hooking.",
            usageHint = "Write hook scripts using Jx/Fx API: Fx.use('class').before('method', ...) or native Interceptor.attach.",
        ),
        AssistantToolDescriptor(
            id = "xposed_hook_script",
            title = "Xposed hook script",
            category = ToolCategory.HOOK,
            requiresWriteAccess = true,
            description = "Create and execute an Xposed Hook script using Jx API. Works with LSPosed/Zygisk on rooted devices.",
            usageHint = "Use Jx.use('class').returnConst('method', [], false) for quick bypass, or full before/after callbacks.",
        ),
        AssistantToolDescriptor(
            id = "generate_hook_script",
            title = "Generate hook script",
            category = ToolCategory.HOOK,
            description = "Auto-generate Frida or Xposed hook script templates based on class/method analysis from DEX/smali.",
            usageHint = "Use after analyze_dex to automatically generate hook scripts targeting discovered methods.",
        ),
        AssistantToolDescriptor(
            id = "bypass_ssl_pinning",
            title = "Bypass SSL pinning",
            category = ToolCategory.NETWORK,
            requiresWriteAccess = true,
            description = "Bypass SSL certificate pinning: hook TrustManager, OkHttp CertificatePinner, and common pinning libraries. Supports both Frida and Xposed modes.",
            usageHint = "Use it before network capture to ensure HTTPS traffic can be intercepted.",
        ),
        AssistantToolDescriptor(
            id = "capture_network",
            title = "Capture network",
            category = ToolCategory.NETWORK,
            requiresWriteAccess = true,
            description = "Capture and log app network traffic: HTTP/HTTPS requests and responses. Works via Termux mitmproxy or Frida inline hook.",
            usageHint = "Use bypass_ssl_pinning first, then capture_network to see decrypted HTTPS traffic in real-time.",
        ),
        AssistantToolDescriptor(
            id = "bypass_root_detection",
            title = "Bypass root detection",
            category = ToolCategory.HOOK,
            requiresWriteAccess = true,
            description = "One-click bypass common root detection: su binary check, Magisk detect, SafetyNet, and build tags. JustTrustMePro equivalent.",
            usageHint = "Use it when an app refuses to run on rooted devices or detects Frida/Xposed.",
        ),
        AssistantToolDescriptor(
            id = "bypass_vpn_detection",
            title = "Bypass VPN detection",
            category = ToolCategory.HOOK,
            requiresWriteAccess = true,
            description = "Hook NetworkCapabilities and ConnectivityManager to hide VPN tunnel status from the target app.",
            usageHint = "Use it when apps block functionality when VPN/proxy is detected.",
        ),
        AssistantToolDescriptor(
            id = "hook_crypto",
            title = "Hook crypto",
            category = ToolCategory.REVERSE,
            requiresWriteAccess = true,
            description = "Hook Java cryptographic APIs to log encryption/decryption operations, keys, IVs, and algorithms in real-time.",
            usageHint = "Use it to understand how an app encrypts data, extract encryption keys, or replay API signatures.",
        ),
        AssistantToolDescriptor(
            id = "diff_apk",
            title = "Diff APK",
            category = ToolCategory.APK,
            description = "Compare two APK versions and generate a structural diff: manifest changes, new/removed classes, resource diffs, and smali changes.",
            usageHint = "Use it to understand what changed between app versions, find new security checks, or locate patch targets.",
        ),
        AssistantToolDescriptor(
            id = "install_frida_server",
            title = "Install Frida server",
            category = ToolCategory.FRIDA,
            requiresWriteAccess = true,
            description = "Download and install frida-server to /data/local/tmp on rooted device, or setup FridaGadget via Zygisk for no-root injection.",
            usageHint = "Run this before frida_inject to prepare the Frida runtime. Root mode uses frida-server, no-root uses Zygisk+Gadget.",
        ),
        AssistantToolDescriptor(
            id = "setup_xposed_module",
            title = "Setup Xposed module",
            category = ToolCategory.HOOK,
            requiresWriteAccess = true,
            description = "Configure Linodx as an LSPosed/Xposed module: enable module for target apps, manage script loading order, and test hook effectiveness.",
            usageHint = "Use it to register Linodx as an Xposed module in LSPosed manager for persistent hooks across app restarts.",
        ),
        AssistantToolDescriptor(
            id = "reverse_capability_matrix",
            title = "Reverse capability matrix",
            category = ToolCategory.REVERSE,
            description = "List the migrated JsxposedX and ZygiskFrida capability groups and map each group to the active Linodx tool surface.",
            usageHint = "Use it before reverse workflows so the model knows which APK, DEX, SO, Frida, Xposed, memory, overlay, and project tools are available.",
        ),
        AssistantToolDescriptor(
            id = "inspect_reverse_bundle",
            title = "Inspect reverse bundle",
            category = ToolCategory.REVERSE,
            description = "Inspect a JsxposedX or ZygiskFrida ZIP bundle, summarize feature directories, generated APIs, native assets, scripts, module metadata, and architecture coverage.",
            usageHint = "Use it when the user imports a reverse-engineering ZIP so the agent can decide which modules can be connected safely.",
        ),
        AssistantToolDescriptor(
            id = "generate_zygisk_frida_config",
            title = "Generate ZygiskFrida config",
            category = ToolCategory.FRIDA,
            requiresWriteAccess = true,
            description = "Generate a validated ZygiskFrida config.json for one or more target package names, including gadget path and child-gating options.",
            usageHint = "Use it to prepare a config.json after the target package is known. If output_path is supplied, write the config into the current workspace or an absolute path.",
        ),
    )

    fun available(accessMode: AccessMode, model: String): List<AssistantToolDescriptor> {
        if (!ModelCatalog.supportsToolCalling(model)) {
            return emptyList()
        }
        return descriptors.filter { descriptor ->
            !descriptor.requiresWriteAccess || accessMode.canWrite
        }
    }

    fun buildRuntimePrompt(accessMode: AccessMode, model: String): String {
        val profile = ModelCatalog.profileFor(model)
        val availableTools = available(accessMode, model)
        val tierHint = when (profile.tier) {
            ModelTier.FAST -> "Prefer short read-search-edit loops with tight scope and few tool rounds."
            ModelTier.WORK -> "Good default for normal coding tasks, task tracking, and iterative editing."
            ModelTier.HEAVY -> "Suitable for larger multi-file changes, Termux command chains, and APK workflows."
        }

        return buildString {
            append("Current tool catalog snapshot:\n")
            append("- Access mode: ${accessMode.label}\n")
            append("- Active model: ${profile.displayName}\n")
            append("- Model capabilities: ${profile.capabilitySummary(limit = 5)}\n")
            append("- Tool strategy: $tierHint\n")
            if (!profile.supportsToolCalling) {
                append("- This model cannot call tools in the current run.\n")
            }
            if (!accessMode.canWrite) {
                append("- Write, command, APK rebuild, and root tools are hidden because the session is read-only.\n")
            }

            append("\nAvailable tools:\n")
            availableTools
                .groupBy { it.category }
                .forEach { (category, tools) ->
                    append("[${category.label}]\n")
                    tools.forEach { tool ->
                        append("- ${tool.id}: ${tool.description} ${tool.usageHint}\n")
                    }
                }

            append("\nExecution guidance:\n")
            append("- For non-trivial coding work, start with task and todo_write to keep the session state up to date.\n")
            append("- Use list_files, search_text, and read_file to build context before editing.\n")
            append("- Use multiedit when several exact replacements belong to the same file.\n")
            append("- Use apply_patch with patch_text when you need a bundled edit plan across one or more files.\n")
            append("- Use write_file only for new files or full rewrites.\n")
            append("- For command-heavy work, inspect_termux_environment before run_termux_command.\n")
            append("- For APK flows, unpack_apk -> inspect_apk_project -> search/read -> patch -> rebuild_sign_apk.\n")
        }
    }
}
