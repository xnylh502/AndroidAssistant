package com.linbo.androidassistant.model

enum class ModelCapability(val label: String) {
    TOOL_CALLING("工具调用"),
    VISION("视觉"),
    REASONING("推理"),
    CODING("编程"),
    TEMPERATURE("温度"),
    FAST_RESPONSE("低延迟"),
    LONG_CONTEXT("长上下文"),
}

enum class ModelStatus(val label: String) {
    VERIFIED("稳定"),
    EXPERIMENTAL("预览"),
    CUSTOM("自定义"),
}

data class ModelProfile(
    val id: String,
    val provider: ModelProvider,
    val tier: ModelTier,
    val displayName: String,
    val capabilities: List<ModelCapability>,
    val status: ModelStatus,
    val tags: List<String> = emptyList(),
) {
    val supportsImages: Boolean
        get() = ModelCapability.VISION in capabilities

    val supportsToolCalling: Boolean
        get() = ModelCapability.TOOL_CALLING in capabilities

    val supportsTemperature: Boolean
        get() = ModelCapability.TEMPERATURE in capabilities

    fun capabilitySummary(limit: Int = 4): String =
        capabilities.take(limit).joinToString(" · ") { it.label }

    fun pickerSummary(): String = buildString {
        append(provider.label)
        append(" • ")
        append(tier.label)
        val capabilityText = capabilitySummary(limit = 3)
        if (capabilityText.isNotBlank()) {
            append(" • ")
            append(capabilityText)
        }
    }
}

object ModelProfileRegistry {
    private val orderedKnownIds: List<String> =
        (YunwuDefaults.models + GeminiDefaults.models + DeepSeekDefaults.models + MiniMaxDefaults.models + ZhipuDefaults.models)
            .filter { it.isNotBlank() }
            .distinct()

    private val knownProfiles: Map<String, ModelProfile> =
        orderedKnownIds.associateWith { createProfile(it, known = true) }

    fun allModelIds(): List<String> = orderedKnownIds

    fun profileFor(model: String): ModelProfile {
        val trimmed = model.trim()
        if (trimmed.isBlank()) {
            return createProfile("custom", known = false)
        }
        return knownProfiles[trimmed] ?: createProfile(trimmed, known = false)
    }

    private fun createProfile(id: String, known: Boolean): ModelProfile {
        val provider = inferProvider(id)
        val tier = inferTier(id)
        val capabilities = inferCapabilities(id, provider, tier)
        val status = inferStatus(id, known)
        return ModelProfile(
            id = id,
            provider = provider,
            tier = tier,
            displayName = displayNameFor(id),
            capabilities = capabilities,
            status = status,
            tags = inferTags(id, known, status),
        )
    }

    private fun inferProvider(id: String): ModelProvider {
        return when {
            id in YunwuDefaults.models -> ModelProvider.YUNWU
            id in GeminiDefaults.models -> ModelProvider.GEMINI
            id in DeepSeekDefaults.models -> ModelProvider.DEEPSEEK
            id in MiniMaxDefaults.models -> ModelProvider.MINIMAX
            id in ZhipuDefaults.models -> ModelProvider.ZHIPU
            id.startsWith("gemini", ignoreCase = true) -> ModelProvider.GEMINI
            id.startsWith("deepseek", ignoreCase = true) -> ModelProvider.DEEPSEEK
            id.startsWith("minimax", ignoreCase = true) || id.startsWith("codex-minimax", ignoreCase = true) -> ModelProvider.MINIMAX
            id.startsWith("glm-", ignoreCase = true) -> ModelProvider.ZHIPU
            id.startsWith("gpt-", ignoreCase = true) || id.startsWith("claude-", ignoreCase = true) -> ModelProvider.YUNWU
            else -> ModelProvider.CUSTOM
        }
    }

    private fun inferTier(model: String): ModelTier = when {
        model == "codex-MiniMax-M2.7" ||
            model == "MiniMax-M2.7" -> ModelTier.HEAVY

        model == "MiniMax-M2.7-highspeed" ||
            model == "codex-MiniMax-M2.1" ||
            model == "MiniMax-M2.5" ||
            model == "MiniMax-M2.1" -> ModelTier.WORK

        model == "MiniMax-M2.5-highspeed" ||
            model == "MiniMax-M2.1-highspeed" ||
            model == "MiniMax-M2" -> ModelTier.FAST

        model == "glm-5.1" ||
            model == "glm-5" ||
            model == "glm-4.7" -> ModelTier.HEAVY

        model == "glm-4.6" ||
            model == "glm-4.5" -> ModelTier.WORK

        model == "glm-4.5-air" ||
            model == "glm-5-turbo" -> ModelTier.FAST

        model.contains("opus", ignoreCase = true) ||
            model.contains("sonnet", ignoreCase = true) ||
            model.contains("codex", ignoreCase = true) ||
            model.contains("pro", ignoreCase = true) ||
            model == "gpt-5.4" ||
            model == "gpt-5.2-all" ||
            model == "gpt-5.1-all" ||
            model == "deepseek-v4-pro" -> ModelTier.HEAVY

        model.contains("reasoner", ignoreCase = true) ||
            model.contains("thinking", ignoreCase = true) ||
            model.contains("chat", ignoreCase = true) ||
            model == "gpt-5.2" ||
            model == "gpt-5.1" ||
            model.contains("gemini-3", ignoreCase = true) ||
            model == "deepseek-v4-flash" -> ModelTier.WORK

        else -> ModelTier.FAST
    }

    private fun inferCapabilities(
        id: String,
        provider: ModelProvider,
        tier: ModelTier,
    ): List<ModelCapability> {
        val capabilities = linkedSetOf<ModelCapability>()

        if (!id.contains("embedding", ignoreCase = true) &&
            !id.contains("tts", ignoreCase = true) &&
            !id.contains("audio", ignoreCase = true)
        ) {
            capabilities += ModelCapability.TOOL_CALLING
        }

        capabilities += ModelCapability.CODING
        capabilities += ModelCapability.TEMPERATURE

        if (provider == ModelProvider.GEMINI || provider == ModelProvider.YUNWU || id.startsWith("deepseek-v4", ignoreCase = true)) {
            capabilities += ModelCapability.VISION
        }

        if (
            tier != ModelTier.FAST ||
            id.contains("reason", ignoreCase = true) ||
            id.contains("thinking", ignoreCase = true) ||
            id.contains("gemini-3", ignoreCase = true) ||
            id.startsWith("deepseek-v4", ignoreCase = true)
        ) {
            capabilities += ModelCapability.REASONING
        }

        if (
            id.contains("flash", ignoreCase = true) ||
            id.contains("lite", ignoreCase = true) ||
            id.contains("nano", ignoreCase = true) ||
            id.contains("highspeed", ignoreCase = true) ||
            id.contains("air", ignoreCase = true) ||
            id.contains("turbo", ignoreCase = true)
        ) {
            capabilities += ModelCapability.FAST_RESPONSE
        }

        if (provider == ModelProvider.GEMINI || provider == ModelProvider.ZHIPU || id.startsWith("deepseek-v4", ignoreCase = true) || tier != ModelTier.FAST) {
            capabilities += ModelCapability.LONG_CONTEXT
        }

        return capabilities.toList()
    }

    private fun inferStatus(id: String, known: Boolean): ModelStatus {
        if (!known) return ModelStatus.CUSTOM
        return if (
            id.contains("preview", ignoreCase = true) ||
            id.contains("latest", ignoreCase = true) ||
            id.contains("beta", ignoreCase = true)
        ) {
            ModelStatus.EXPERIMENTAL
        } else {
            ModelStatus.VERIFIED
        }
    }

    private fun inferTags(id: String, known: Boolean, status: ModelStatus): List<String> {
        val tags = mutableListOf<String>()
        if (known) tags += "内置"
        if (status == ModelStatus.EXPERIMENTAL) tags += "预览"
        if (id.contains("codex", ignoreCase = true)) tags += "代码优先"
        if (id.contains("thinking", ignoreCase = true) || id.contains("reason", ignoreCase = true)) tags += "深推理"
        if (id.contains("flash", ignoreCase = true) || id.contains("lite", ignoreCase = true) || id.contains("highspeed", ignoreCase = true)) tags += "轻快"
        if (id.startsWith("glm-", ignoreCase = true)) tags += "智谱"
        if (id.startsWith("deepseek-v4", ignoreCase = true)) tags += "V4"
        return tags.distinct()
    }

    private fun displayNameFor(model: String): String = when (model) {
        "gemini-3.1-flash-lite-preview" -> "Gemini 3.1 Flash Lite Preview"
        "gemini-3.1-pro-preview" -> "Gemini 3.1 Pro Preview"
        "claude-3-haiku-20240307" -> "Claude 3 Haiku 20240307"
        "claude-3-5-haiku-20241022" -> "Claude 3.5 Haiku 20241022"
        "claude-haiku-4-5-20251001-thinking" -> "Claude Haiku 4.5 Thinking 20251001"
        "claude-sonnet-4-5-20250929-thinking" -> "Claude Sonnet 4.5 Thinking 20250929"
        "claude-sonnet-4-6" -> "Claude Sonnet 4.6"
        "claude-opus-4-6" -> "Claude Opus 4.6"
        "MiniMax-M2.7" -> "MiniMax M2.7"
        "MiniMax-M2.7-highspeed" -> "MiniMax M2.7 极速版"
        "MiniMax-M2.5" -> "MiniMax M2.5"
        "MiniMax-M2.5-highspeed" -> "MiniMax M2.5 极速版"
        "MiniMax-M2.1" -> "MiniMax M2.1"
        "MiniMax-M2.1-highspeed" -> "MiniMax M2.1 极速版"
        "MiniMax-M2" -> "MiniMax M2"
        "codex-MiniMax-M2.7" -> "Codex MiniMax M2.7"
        "codex-MiniMax-M2.1" -> "Codex MiniMax M2.1"
        "glm-4.5-air" -> "GLM 4.5 Air"
        "glm-4.5" -> "GLM 4.5"
        "glm-4.6" -> "GLM 4.6"
        "glm-4.7" -> "GLM 4.7"
        "glm-5" -> "GLM 5"
        "glm-5-turbo" -> "GLM 5 Turbo"
        "glm-5.1" -> "GLM 5.1"
        "deepseek-v4-flash" -> "DeepSeek V4 Flash"
        "deepseek-v4-pro" -> "DeepSeek V4 Pro"
        else -> model
            .replace('-', ' ')
            .replace('_', ' ')
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { token ->
                token.replaceFirstChar { char ->
                    if (char.isLowerCase()) {
                        char.titlecase()
                    } else {
                        char.toString()
                    }
                }
            }
    }
}
