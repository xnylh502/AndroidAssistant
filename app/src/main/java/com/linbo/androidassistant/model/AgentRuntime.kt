package com.linbo.androidassistant.model

import com.linbo.androidassistant.tools.AssistantToolRegistry
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

data class AgentRunResult(
    val toolMessages: List<ConversationMessage>,
    val assistantMessage: ConversationMessage,
)

class AgentRuntime(
    private val client: OpenAiCompatClient,
    private val toolRegistry: AssistantToolRegistry,
) {
    suspend fun run(
        settings: AssistantSettings,
        session: ConversationSession? = null,
        conversation: List<ConversationMessage>,
        onToolStart: suspend (ToolCall) -> Unit = {},
        onToolEvent: suspend (ToolCall, com.linbo.androidassistant.tools.ToolExecutionResult, ConversationMessage) -> Unit = { _, _, _ -> },
    ): AgentRunResult {
        val requestMessages = mutableListOf<ApiMessage>()
        val toolPrompt = toolRegistry.systemPrompt(
            accessMode = settings.accessMode,
            model = settings.defaultModel,
        )
        val runtimePrompt = buildString {
            append(settings.composedSystemPrompt())
            append(settings.accessModePromptSuffix())
            append("\n\n")
            append(ModelCatalog.runtimeGuidance(settings.defaultModel))
            if (toolPrompt.isNotBlank()) {
                append("\n\n")
                append(toolPrompt)
            }
            val sessionPrompt = session.runtimeTaskPrompt()
            if (sessionPrompt.isNotBlank()) {
                append("\n\n")
                append(sessionPrompt)
            }
        }
        requestMessages += textMessage("system", runtimePrompt)

        conversation
            .filter { it.role == MessageRole.USER || it.role == MessageRole.ASSISTANT }
            .takeLast(20)
            .forEach { message ->
                requestMessages += message.toApiMessage(
                    supportsImages = ModelCatalog.supportsImages(settings.defaultModel),
                )
            }

        val toolEvents = mutableListOf<ConversationMessage>()
        val tools = toolRegistry.definitions(
            accessMode = settings.accessMode,
            model = settings.defaultModel,
        )

        repeat(MAX_TOOL_ROUNDS) {
            val assistant = client.createChatCompletion(settings, requestMessages, tools)
            val assistantText = assistant.content.asContentText().trim()
            val toolCalls = assistant.toolCalls.orEmpty()

            if (toolCalls.isEmpty()) {
                return AgentRunResult(
                    toolMessages = toolEvents,
                    assistantMessage = ConversationMessage(
                        role = MessageRole.ASSISTANT,
                        content = assistantText.ifBlank { "Done." },
                    ),
                )
            }

            requestMessages += ApiMessage(
                role = "assistant",
                content = assistant.content,
                toolCalls = toolCalls,
            )

            toolCalls.forEach { toolCall ->
                onToolStart(toolCall)
                val result = toolRegistry.execute(
                    toolCall = toolCall,
                    workspaceUri = settings.workspaceUri,
                    accessMode = settings.accessMode,
                    shellPath = settings.shellPath,
                )

                val toolMessage = ConversationMessage(
                    role = MessageRole.TOOL,
                    label = result.name,
                    content = buildString {
                        append(result.summary)
                        append("\n\n")
                        append(result.output.take(MAX_TOOL_OUTPUT_CHARS))
                        if (result.output.length > MAX_TOOL_OUTPUT_CHARS) {
                            append("\n\n... output truncated")
                        }
                    },
                )
                toolEvents += toolMessage
                onToolEvent(toolCall, result, toolMessage)

                requestMessages += ApiMessage(
                    role = "tool",
                    toolCallId = toolCall.id,
                    content = JsonPrimitive(result.output),
                )
            }
        }

        return AgentRunResult(
            toolMessages = toolEvents,
            assistantMessage = ConversationMessage(
                role = MessageRole.ASSISTANT,
                content = "工具调用轮次已达到上限。请把任务范围缩小一点后重试。",
            ),
        )
    }

    private companion object {
        const val MAX_TOOL_ROUNDS = 20
        const val MAX_TOOL_OUTPUT_CHARS = 8_000
    }
}

private fun AssistantSettings.accessModePromptSuffix(): String =
    if (accessMode != AccessMode.PLANNING) {
        ""
    } else {
        """

规划模式已启用：
- 不要编辑文件，也不要运行破坏性命令。
- 必要时先用只读工具建立对整个工作区的全局理解。
- 输出一份排版清晰的中文审查文档，包含：目标、现状、约束、架构视图、建议方案、任务清单、风险、验证计划，以及需要用户批准的事项。
- 计划要具体到之后可以执行，但在用户批准前停止修改文件。
        """.trimIndent()
    }

private fun ConversationSession?.runtimeTaskPrompt(): String {
    val session = this ?: return ""
    if (session.taskState == null && session.todos.isEmpty()) {
        return ""
    }

    return buildString {
        append("Current session task state:\n")
        session.taskState?.let { task ->
            append("- Goal: ${task.goal}\n")
            append("- Status: ${task.status.name.lowercase()}\n")
            append("- Current step: ${task.currentStep}\n")
            task.nextStep?.takeIf { it.isNotBlank() }?.let { append("- Next step: $it\n") }
            task.summary?.takeIf { it.isNotBlank() }?.let { append("- Summary: $it\n") }
        }
        if (session.todos.isNotEmpty()) {
            append("Current todo list:\n")
            session.todos.forEachIndexed { index, todo ->
                append("${index + 1}. [${todo.status.name.lowercase()}] ${todo.content}")
                todo.note?.takeIf { it.isNotBlank() }?.let { append(" (${it})") }
                append("\n")
            }
        }
        append("Keep task and todo state synchronized when the work changes.\n")
    }.trim()
}

private fun ConversationMessage.toApiMessage(supportsImages: Boolean): ApiMessage {
    val apiRole = if (role == MessageRole.USER) "user" else "assistant"
    if (attachments.isEmpty()) {
        return textMessage(apiRole, content)
    }

    val parts = mutableListOf(
        JsonObject(
            mapOf(
                "type" to JsonPrimitive("text"),
                "text" to JsonPrimitive(content),
            ),
        ),
    )

    attachments.forEach { attachment ->
        when {
            attachment.kind == AttachmentKind.IMAGE && attachment.dataUrl != null && supportsImages -> {
                parts += JsonObject(
                    mapOf(
                        "type" to JsonPrimitive("image_url"),
                        "image_url" to JsonObject(
                            mapOf("url" to JsonPrimitive(attachment.dataUrl)),
                        ),
                    ),
                )
            }

            attachment.kind == AttachmentKind.IMAGE -> {
                parts += JsonObject(
                    mapOf(
                        "type" to JsonPrimitive("text"),
                        "text" to JsonPrimitive(
                            "图片附件：${attachment.name}\nMIME：${attachment.mimeType ?: "unknown"}\n当前模型不支持图片识别，因此只保留附件说明。",
                        ),
                    ),
                )
            }

            !attachment.textPreview.isNullOrBlank() -> {
                parts += JsonObject(
                    mapOf(
                        "type" to JsonPrimitive("text"),
                        "text" to JsonPrimitive(
                            "附件文件：${attachment.name}\nMIME：${attachment.mimeType ?: "unknown"}\n\n```text\n${attachment.textPreview}\n```",
                        ),
                    ),
                )
            }

            else -> {
                parts += JsonObject(
                    mapOf(
                        "type" to JsonPrimitive("text"),
                        "text" to JsonPrimitive(
                            "附件：${attachment.name}\nMIME：${attachment.mimeType ?: "unknown"}\nURI：${attachment.uri}\n这个附件没有内联内容；如需修改，请先把它设为文件工作区或使用文件工具读取。",
                        ),
                    ),
                )
            }
        }
    }

    return ApiMessage(
        role = apiRole,
        content = JsonArray(parts),
    )
}
