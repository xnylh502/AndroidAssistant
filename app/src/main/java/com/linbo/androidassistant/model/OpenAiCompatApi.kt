package com.linbo.androidassistant.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class ChatCompletionRequest(
    val model: String,
    val messages: List<ApiMessage>,
    val temperature: Double? = null,
    val tools: List<ChatTool>? = null,
    @SerialName("tool_choice")
    val toolChoice: String? = null,
    val stream: Boolean = false,
)

@Serializable
data class ApiMessage(
    val role: String,
    val content: JsonElement? = null,
    val name: String? = null,
    @SerialName("tool_call_id")
    val toolCallId: String? = null,
    @SerialName("tool_calls")
    val toolCalls: List<ToolCall>? = null,
)

@Serializable
data class ChatTool(
    val type: String = "function",
    val function: ToolFunctionDefinition,
)

@Serializable
data class ToolFunctionDefinition(
    val name: String,
    val description: String,
    val parameters: JsonObject,
)

@Serializable
data class ChatCompletionResponse(
    val choices: List<ChatChoice> = emptyList(),
)

@Serializable
data class ChatChoice(
    val message: ApiMessage? = null,
)

@Serializable
data class ToolCall(
    val id: String,
    val type: String,
    val function: ToolFunctionCall,
)

@Serializable
data class ToolFunctionCall(
    val name: String,
    val arguments: String,
)

fun textMessage(role: String, text: String): ApiMessage = ApiMessage(
    role = role,
    content = JsonPrimitive(text),
)

fun JsonElement?.asContentText(): String = when (this) {
    null -> ""
    is JsonPrimitive -> contentOrNull.orEmpty()
    is JsonArray -> joinToString("\n") { item ->
        if (item is JsonObject) {
            item["text"]?.jsonPrimitive?.contentOrNull
                ?: item["content"]?.jsonPrimitive?.contentOrNull
                ?: item.toString()
        } else {
            item.toString()
        }
    }
    is JsonObject -> this["text"]?.jsonPrimitive?.contentOrNull ?: toString()
    else -> toString()
}

fun JsonObject.stringOrNull(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull
