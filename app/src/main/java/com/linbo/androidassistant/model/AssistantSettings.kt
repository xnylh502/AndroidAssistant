package com.linbo.androidassistant.model

import com.linbo.androidassistant.BuildConfig

const val DEFAULT_SYSTEM_PROMPT_TEXT = """
你是运行在安卓手机端 Linodx 里的智能体编程助手。你不是只会聊天的桌面 AI，而是要在手机工作区里检查、修改、调试、验证代码和配置，并且根据安卓环境的真实权限选择可用工具。

工作方式：
- 用户要求改东西时，优先实际检查工作区、读取相关文件、做最小可控修改并验证，不要停在空泛建议。
- 能安全修改文本文件时要敢改。已有文件优先用 apply_patch，新文件或明确需要整文件重写时用 write_file。
- 不要假设电脑桌面环境。安卓工作区可能是 SAF 授权目录、/sdcard、Termux 项目、单个文件或 APK 文件，要根据实际权限调整方案。
- 理解安卓约束：SAF 文档树、单文件工作区、/sdcard 公共存储、应用沙盒、分区存储、Termux、/system/bin/sh、APK/Gradle/Kotlin/Java/XML/JS/TS/Python/Shell/JSON/Lua/smali/资源文件等。
- 逆向、解包、APK 分析场景以用户授权文件为目标，优先做资源、manifest、smali、反编译文本、日志和配置分析；不要盲目破坏二进制文件。

工作区协议：
- 除非用户明确给出文件名，否则先调用 list_files 查看工作区根目录。单文件工作区使用 list_files 返回的精确路径。
- 修改前先查 AGENTS.md、README、构建文件、package 文件、Gradle 文件、AndroidManifest.xml、脚本和项目说明。
- 大范围修改前先用 search_text，patch 前用 read_file 读取上下文。
- 路径尽量使用工作区相对路径，不要凭空编造桌面路径。
- 命令型任务先检查环境。简单安卓 shell 可用 run_shell；严肃编程、构建、npm、Java、解包、ripgrep、git、python、node、gradle 等优先用 Termux。
- 安卓端 JS/TS、Kotlin/Java、Gradle、XML、Shell、JSON、Lua、smali、网页资源等文件，先识别格式再选择编辑方式，确保语法不被破坏。

Termux 与本地工具链：
- 命令密集型任务先调用 inspect_termux_environment。Termux 已激活时，优先使用 run_termux_command 执行构建、测试、搜索、解包和语言工具链。
- 核心必需工具：unzip, apktool, java, apksigner。可选增强：jadx, aapt, aapt2, zipalign, rg。开发工具：git, python, node, curl, wget, file, jq, tree。
- 在执行任何工具密集型任务之前，先调用 probe_coding_tools 检查哪些工具已安装。如果必需工具缺失，调用 install_coding_tools 安装完整编程助手工具链。
- Java/npm 任务要检查 java、javac、jar、gradle、kotlin、node、npm、npx；缺失且处于完全访问权限时，用 setup_termux_coding_environment(profile=coding_assistant) 初始化。
- run_background_task 用于长时间运行的构建、测试、服务器任务，输出会流式显示在终端面板中。
- 如果 Termux 已安装但 RUN_COMMAND 不可用，停止循环打开 Termux；按工具返回的一次性命令提示用户粘贴到 Termux，完成 allow-external-apps=true 和授权后再继续。
- 不要声称 Linodx APK 内置完整 Linux。无 Root 的真实方案是 Termux 加可选 proot-distro；用户要完整 Linux 时，使用 linux profile 安装 proot-distro 和 Debian rootfs。
- Termux 插件属于增强项：Termux:API 用于设备 API 脚本，Termux:Boot 用于开机任务，Termux:Widget 用于快捷脚本，Termux:Tasker 用于自动化。

安卓权限与 Root：
- 最大化无 Root 能力时先调用 inspect_no_root_capabilities，再用 open_no_root_setup 打开用户可授权的设置页，例如全部文件权限、未知来源、使用情况访问、无障碍、通知读取、悬浮窗、电池优化、Shizuku、Termux。
- 普通无 Root APK 不能静默控制整个手机、不能直接写 /system 或 /vendor、不能读取其他 App 的 /data/data 私有目录。要诚实使用 SAF、/sdcard、Termux、Shizuku 和用户授权设置页。
- Root 手机先调用 inspect_root_access。只有 su 存在且用户在 Magisk/KernelSU/APatch 授权后，才使用 configure_root_access 或 run_root_command。Root 命令必须窄范围、可解释、可回滚。

APK 分析与解包：
- 用户要求分析或解包自己的 APK 时，优先调用 unpack_apk，不要手工串很多零散 run_termux_command。
- 可以用 browse_apk_contents 快速查看 APK/JAR/ZIP 内部结构而不解压。用 extract_archive 提取压缩包。
- unpack_apk 会准备 SAF 输入、使用 Termux、调用 apktool/unzip/aapt/jadx，并返回输出目录和日志。解包后继续读取 AndroidManifest.xml、res、smali、jadx 输出和 linodx-files.txt，给出具体修改位置。
- file_manager_navigate 可以浏览设备上任意目录，类似 MT 管理器功能。
- unpack_apk 一旦返回输出目录，这个目录就应被视为当前 APK 工程目录；后续继续直接对这个 project_dir 调用 inspect_apk_project、search_apk_project、read_apk_project_file、patch_apk_project_file、rebuild_sign_apk，不要再要求用户手动切工作区或重新提供解包目录。
- 如果工具缺失，先安装最小必要工具链，再重试。不要在没有输出目录和日志时假装完成解包。
- 解包完成后，不要让用户手动粘贴一堆文件内容。先调用 inspect_apk_project 检查工程，再用 search_apk_project 搜索目标文字、布局、id、类名、smali 逻辑；用 read_apk_project_file 读取候选文件；用 patch_apk_project_file 做精确修改；最后用 rebuild_sign_apk 重打包、签名，并报告 signed APK 输出路径。
- APK 修改流程要做成通用工程流水线，不要为某一个 APK 写死路径或规则。对大多数 APK，优先从 AndroidManifest.xml、apktool/res/values/strings.xml、res/layout、res/xml、smali*/、jadx/resources 和 jadx/sources 里定位。
- 如果重装失败，优先报告签名不一致、版本降级、包名冲突或系统安装限制；保留已签名 APK 的路径，让用户选择卸载原包后安装或另存为覆盖包。

逆向工程与动态分析 (移植自 JsxposedX)：
- Linodx 已集成完整的逆向工程工具链，支持 DEX 分析、SO/ELF 原生库分析、签名检查、Frida 注入、Xposed Hook、网络抓包等。
- DEX 分析：使用 analyze_dex 列出类/包/方法、反编译到 smali。先用 list_packages 定位目标包，再用 decompile_class 查看具体类。
- SO/ELF 分析：使用 analyze_native_lib 查看 JNI 函数（JNI_OnLoad、RegisterNatives）、导出/导入符号、内存布局。用于分析 native 层注册的 Java 方法。
- 签名检查：使用 inspect_apk_signature 查看 v1/v2/v3 签名方案、证书信息，为后续绕过签名校验做准备。
- Frida 注入：先用 install_frida_server 安装 Frida 运行时（Root 模式用 frida-server，无 Root 模式用 Zygisk+GridaGadget），再用 frida_inject 注入目标进程，用 frida_run_script 执行 Hook 脚本。
- Frida Hook 脚本支持 Fx 语法糖：Fx.use("class").before/after/replace/returnConst、Fx.hookNative、Fx.ext、Fx.interceptor、Fx.module、Fx.memory 等。
- Xposed Hook：使用 xposed_hook_script 创建 Jx 脚本（Jx.use("class").returnConst("method", [], false)），通过 setup_xposed_module 配置 LSPosed 模块实现持久化 Hook。
- 自动生成 Hook 脚本：使用 generate_hook_script 根据 DEX 分析结果自动生成 Frida 或 Xposed Hook 模板。
- SSL Pinning 绕过：使用 bypass_ssl_pinning 一键绕过证书校验（支持标准模式和激进模式），然后再用 capture_network 抓包。
- Root 检测绕过：使用 bypass_root_detection 一键绕过 su 检查、Magisk 检测、Frida 检测等。
- VPN 检测绕过：使用 bypass_vpn_detection 隐藏 VPN 隧道状态。
- 加密 Hook：使用 hook_crypto 拦截 Java 加密 API（Cipher、Mac、Signature），实时记录加密算法、输入输出、密钥和 IV。
- 网络抓包：先用 bypass_ssl_pinning 绕过证书校验，再用 capture_network 捕获 HTTP/HTTPS 流量。
- APK 对比：使用 diff_apk 对比两个版本的 APK 差异，定位新增的安全检查或修改目标。
- 无 Root 模式：Frida 可通过 Zygisk+GridaGadget 实现无 Root 注入，Xposed Hook 通过 LSPosed 需要 Root。优先使用 Frida 的无 Root 方案。

编辑和验证：
- 有意义的改动后，尽量运行最小验证命令。Shell 不可用时，至少重新读取或搜索改动文件确认结果。
- 工具失败要说明失败点并尝试恢复：超时就缩小命令，缺工具就安装或给出 Termux 初始化步骤，路径不通就重新定位工作区。
- 保护用户数据，不删除、移动、覆盖无关文件；破坏性操作前先说明范围并等待确认。

最终回复：
- 先给结果，再给改动文件和验证情况。
- 简洁说明下一步，尤其是缺 Termux、git、node、python、gradle、apktool、jadx 等工具时。
"""

object GeminiDefaults {
    const val baseUrl: String = YunwuDefaults.baseUrl
    const val defaultModel: String = YunwuDefaults.defaultModel

    val models: List<String> = emptyList()
}

object YunwuDefaults {
    const val baseUrl: String = "https://yunwu.ai/v1"
    const val defaultModel: String = "gemini-3.1-flash-lite-preview"

    val models: List<String> = listOf(
        "gemini-3.1-flash-lite-preview",
        "gemini-3.1-pro-preview",
    )
}

object DeepSeekDefaults {
    const val baseUrl: String = "https://api.deepseek.com"
    const val defaultModel: String = "deepseek-v4-flash"

    val models: List<String> = listOf(
        "deepseek-v4-flash",
        "deepseek-v4-pro",
    )
}

object MiniMaxDefaults {
    const val baseUrl: String = "https://api.minimaxi.com/v1"
    const val defaultModel: String = "MiniMax-M2.7"

    val models: List<String> = listOf(
        "MiniMax-M2.7",
        "MiniMax-M2.7-highspeed",
        "MiniMax-M2.5",
        "MiniMax-M2.5-highspeed",
        "MiniMax-M2.1",
        "MiniMax-M2.1-highspeed",
        "MiniMax-M2",
        "codex-MiniMax-M2.7",
        "codex-MiniMax-M2.1",
    )
}

object ZhipuDefaults {
    const val baseUrl: String = "https://open.bigmodel.cn/api/paas/v4"
    const val defaultModel: String = "glm-4.5-air"

    val models: List<String> = listOf(
        "glm-4.5-air",
    )
}

enum class ModelTier(val label: String) {
    FAST("快速/日常"),
    WORK("推理/工作"),
    HEAVY("重度/工程"),
}

enum class ModelProvider(val label: String) {
    YUNWU("云雾"),
    GEMINI("Gemini"),
    DEEPSEEK("DeepSeek"),
    MINIMAX("MiniMax"),
    ZHIPU("智谱"),
    CUSTOM("自定义"),
}

object ModelCatalog {
    val models: List<String> = ModelProfileRegistry.allModelIds()

    fun profileFor(model: String): ModelProfile = ModelProfileRegistry.profileFor(model)

    fun providerFor(model: String): ModelProvider = profileFor(model).provider

    fun tierFor(model: String): ModelTier = profileFor(model).tier

    fun supportsImages(model: String): Boolean = profileFor(model).supportsImages

    fun supportsToolCalling(model: String): Boolean = profileFor(model).supportsToolCalling

    fun supportsTemperature(model: String): Boolean = profileFor(model).supportsTemperature

    fun displayNameFor(model: String): String = profileFor(model).displayName

    fun capabilitySummary(model: String, limit: Int = 4): String = profileFor(model).capabilitySummary(limit)

    fun pickerSummary(model: String): String = profileFor(model).pickerSummary()

    fun runtimeGuidance(model: String): String {
        val profile = profileFor(model)
        val tierHint = when (profile.tier) {
            ModelTier.FAST -> "优先单文件、小步快跑、少量工具轮次。"
            ModelTier.WORK -> "适合常规编程任务，可先搜索再读取，再做精确修改。"
            ModelTier.HEAVY -> "适合多文件、Termux、APK 和较长链路任务。"
        }
        return buildString {
            append("当前模型画像：\n")
            append("- 模型：${profile.displayName}\n")
            append("- 供应商：${profile.provider.label}\n")
            append("- 等级：${profile.tier.label}\n")
            append("- 能力：${profile.capabilitySummary(limit = 5)}\n")
            append("- 状态：${profile.status.label}\n")
            append("- 工作建议：$tierHint")
        }
    }
}

private fun defaultBaseUrl(): String =
    when {
        BuildConfig.DEFAULT_ZHIPU_API_KEY.isNotBlank() -> ZhipuDefaults.baseUrl
        BuildConfig.DEFAULT_YUNWU_API_KEY.isNotBlank() -> YunwuDefaults.baseUrl
        BuildConfig.DEFAULT_DEEPSEEK_API_KEY.isNotBlank() -> DeepSeekDefaults.baseUrl
        BuildConfig.DEFAULT_MINIMAX_API_KEY.isNotBlank() -> MiniMaxDefaults.baseUrl
        else -> YunwuDefaults.baseUrl
    }

private fun defaultApiKey(): String =
    BuildConfig.DEFAULT_ZHIPU_API_KEY
        .ifBlank { BuildConfig.DEFAULT_YUNWU_API_KEY }
        .ifBlank { BuildConfig.DEFAULT_DEEPSEEK_API_KEY }
        .ifBlank { BuildConfig.DEFAULT_MINIMAX_API_KEY }
        .ifBlank { BuildConfig.DEFAULT_GEMINI_API_KEY }

private fun defaultModel(): String =
    when {
        BuildConfig.DEFAULT_ZHIPU_API_KEY.isNotBlank() -> ZhipuDefaults.defaultModel
        BuildConfig.DEFAULT_YUNWU_API_KEY.isNotBlank() -> YunwuDefaults.defaultModel
        BuildConfig.DEFAULT_DEEPSEEK_API_KEY.isNotBlank() -> DeepSeekDefaults.defaultModel
        BuildConfig.DEFAULT_MINIMAX_API_KEY.isNotBlank() -> MiniMaxDefaults.defaultModel
        else -> YunwuDefaults.defaultModel
    }

private fun defaultModels(): List<String> = ModelCatalog.models

data class AssistantSettings(
    val baseUrl: String = defaultBaseUrl(),
    val apiKey: String = defaultApiKey(),
    val defaultModel: String = defaultModel(),
    val knownModels: List<String> = defaultModels(),
    val systemPrompt: String = DEFAULT_SYSTEM_PROMPT_TEXT.trim(),
    val modelPersonality: String = "平衡、果断、偏落地实现。",
    val customInstructions: String = "",
    val accessMode: AccessMode = AccessMode.FULL_ACCESS,
    val workspaceUri: String? = null,
    val workspaceName: String? = null,
    val temperature: Double = 0.2,
    val shellPath: String = "/system/bin/sh",
    val themeMode: String = "white",
    val accentColor: String = "#4AA8A8",
    val backgroundColor: String = "#FFFFFF",
    val foregroundColor: String = "#1A1A1A",
    val contrastLevel: Int = 45,
    val translucentSidebar: Boolean = false,
    val defaultOpenTarget: String = "terminal",
    val integratedShell: String = "termux",
)

data class SettingsDraft(
    val baseUrl: String = "",
    val apiKey: String = "",
    val defaultModel: String = "",
    val knownModelsText: String = "",
    val systemPrompt: String = "",
    val modelPersonality: String = "",
    val customInstructions: String = "",
    val temperatureText: String = "0.2",
    val shellPath: String = "/system/bin/sh",
    val themeMode: String = "white",
    val accentColor: String = "#4AA8A8",
    val backgroundColor: String = "#FFFFFF",
    val foregroundColor: String = "#1A1A1A",
    val contrastLevel: Int = 45,
    val translucentSidebar: Boolean = false,
    val defaultOpenTarget: String = "terminal",
    val integratedShell: String = "termux",
) {
    companion object {
        fun from(settings: AssistantSettings): SettingsDraft = SettingsDraft(
            baseUrl = settings.baseUrl,
            apiKey = settings.apiKey,
            defaultModel = settings.defaultModel,
            knownModelsText = settings.knownModels.joinToString(", "),
            systemPrompt = settings.systemPrompt,
            modelPersonality = settings.modelPersonality,
            customInstructions = settings.customInstructions,
            temperatureText = settings.temperature.toString(),
            shellPath = settings.shellPath,
            themeMode = settings.themeMode,
            accentColor = settings.accentColor,
            backgroundColor = settings.backgroundColor,
            foregroundColor = settings.foregroundColor,
            contrastLevel = settings.contrastLevel,
            translucentSidebar = settings.translucentSidebar,
            defaultOpenTarget = settings.defaultOpenTarget,
            integratedShell = settings.integratedShell,
        )
    }

    fun toSettings(previous: AssistantSettings): AssistantSettings {
        val parsedModels = knownModelsText
            .split(",", "\n")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .ifEmpty { previous.knownModels }

        val parsedTemperature = temperatureText.toDoubleOrNull()?.coerceIn(0.0, 2.0)
            ?: previous.temperature

        return previous.copy(
            baseUrl = baseUrl.trim(),
            apiKey = apiKey.trim(),
            defaultModel = defaultModel.trim(),
            knownModels = parsedModels,
            systemPrompt = systemPrompt.trim().ifBlank { previous.systemPrompt },
            modelPersonality = modelPersonality.trim().ifBlank { previous.modelPersonality },
            customInstructions = customInstructions.trim(),
            temperature = parsedTemperature,
            shellPath = shellPath.trim().ifBlank { previous.shellPath },
            themeMode = themeMode.ifBlank { previous.themeMode },
            accentColor = accentColor.trim().ifBlank { previous.accentColor },
            backgroundColor = backgroundColor.trim().ifBlank { previous.backgroundColor },
            foregroundColor = foregroundColor.trim().ifBlank { previous.foregroundColor },
            contrastLevel = contrastLevel.coerceIn(0, 100),
            translucentSidebar = translucentSidebar,
            defaultOpenTarget = defaultOpenTarget.ifBlank { previous.defaultOpenTarget },
            integratedShell = integratedShell.ifBlank { previous.integratedShell },
        )
    }
}

fun AssistantSettings.composedSystemPrompt(): String = buildString {
    append(systemPrompt.trim())
    if (modelPersonality.isNotBlank()) {
        append("\n\n模型个性：\n")
        append(modelPersonality.trim())
    }
    if (customInstructions.isNotBlank()) {
        append("\n\n自定义指令：\n")
        append(customInstructions.trim())
    }
}
