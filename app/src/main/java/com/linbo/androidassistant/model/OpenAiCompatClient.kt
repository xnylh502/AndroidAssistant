package com.linbo.androidassistant.model

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class OpenAiCompatClient {
    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    private val client = OkHttpClient.Builder()
        .callTimeout(300, TimeUnit.SECONDS)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(300, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .protocols(listOf(Protocol.HTTP_1_1))
        .build()

    suspend fun createChatCompletion(
        settings: AssistantSettings,
        messages: List<ApiMessage>,
        tools: List<ChatTool>,
    ): ApiMessage = withContext(Dispatchers.IO) {
        val enabledTools = if (ModelCatalog.supportsToolCalling(settings.defaultModel)) {
            tools.ifEmpty { null }
        } else {
            null
        }
        val payload = ChatCompletionRequest(
            model = settings.defaultModel,
            messages = messages,
            temperature = settings.temperature.takeIf {
                ModelCatalog.supportsTemperature(settings.defaultModel)
            },
            tools = enabledTools,
            toolChoice = if (enabledTools.isNullOrEmpty()) null else "auto",
        )

        val body = json.encodeToString(
            serializer = ChatCompletionRequest.serializer(),
            value = payload,
        )

        val requestBuilder = Request.Builder()
            .url(resolveEndpoint(settings.baseUrl))
            .post(body.toRequestBody("application/json".toMediaType()))
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")

        if (settings.apiKey.isNotBlank()) {
            val apiKey = settings.apiKey.trim()
            requestBuilder.header("Authorization", "Bearer $apiKey")
            if (settings.baseUrl.contains("generativelanguage.googleapis.com", ignoreCase = true)) {
                requestBuilder.header("x-goog-api-key", apiKey)
            }
        }

        val request = requestBuilder.build()
        var attempt = 0
        var lastNetworkError: IOException? = null
        var lastHttpError: String? = null

        while (attempt < MAX_ATTEMPTS) {
            try {
                var shouldRetryHttp = false
                client.newCall(request).execute().use { response ->
                    val responseBody = response.body?.string().orEmpty()
                    Log.d(TAG, "Chat completion ${response.code} for ${settings.defaultModel}, attempt ${attempt + 1}")
                    if (!response.isSuccessful) {
                        val message = buildString {
                            append("模型请求失败（${response.code}）")
                            if (responseBody.isNotBlank()) {
                                append(": ")
                                append(responseBody.take(MAX_ERROR_BODY_CHARS))
                            }
                        }
                        lastHttpError = message
                        if (response.code.isRetryableHttpCode() && attempt < MAX_ATTEMPTS - 1) {
                            Log.w(TAG, "Retrying transient model HTTP ${response.code} for ${settings.defaultModel}")
                            shouldRetryHttp = true
                            return@use
                        }
                        error(message)
                    }

                    val decoded = json.decodeFromString(
                        deserializer = ChatCompletionResponse.serializer(),
                        string = responseBody,
                    )

                    return@withContext decoded.choices.firstOrNull()?.message
                        ?: error("模型服务没有返回消息")
                }
                if (shouldRetryHttp) {
                    delay(retryDelayMillis(attempt))
                    attempt += 1
                    continue
                }
            } catch (throwable: IOException) {
                lastNetworkError = throwable
                if (attempt < MAX_ATTEMPTS - 1) {
                    Log.w(TAG, "Retrying model network failure for ${settings.defaultModel}: ${throwable.message}")
                    delay(retryDelayMillis(attempt))
                    attempt += 1
                    continue
                }
                error(
                    "模型网络请求在 $MAX_ATTEMPTS 次尝试后仍失败：" +
                        (throwable.message ?: throwable::class.java.simpleName),
                )
            }
        }

        error(lastHttpError ?: lastNetworkError?.message ?: "模型请求失败")
    }

    private fun resolveEndpoint(baseUrl: String): String {
        val normalized = baseUrl.trim().trimEnd('/')
        return if (normalized.endsWith("/chat/completions")) {
            normalized
        } else {
            "$normalized/chat/completions"
        }
    }

    private fun Int.isRetryableHttpCode(): Boolean =
        this == 408 || this == 409 || this == 425 || this == 429 || this in 500..599

    private fun retryDelayMillis(attempt: Int): Long =
        RETRY_DELAYS_MS.getOrElse(attempt) { RETRY_DELAYS_MS.last() }

    private companion object {
        const val TAG = "AndroidAssistant"
        const val MAX_ATTEMPTS = 5
        const val MAX_ERROR_BODY_CHARS = 500
        val RETRY_DELAYS_MS = listOf(800L, 1_600L, 3_000L, 5_000L, 8_000L)
    }
}
