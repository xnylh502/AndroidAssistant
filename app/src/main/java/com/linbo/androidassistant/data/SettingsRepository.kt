package com.linbo.androidassistant.data

import android.content.Context
import com.linbo.androidassistant.BuildConfig
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.linbo.androidassistant.model.AccessMode
import com.linbo.androidassistant.model.AssistantSettings
import com.linbo.androidassistant.model.DEFAULT_SYSTEM_PROMPT_TEXT
import com.linbo.androidassistant.model.DeepSeekDefaults
import com.linbo.androidassistant.model.GeminiDefaults
import com.linbo.androidassistant.model.MiniMaxDefaults
import com.linbo.androidassistant.model.ModelCatalog
import com.linbo.androidassistant.model.ModelProvider
import com.linbo.androidassistant.model.SettingsDraft
import com.linbo.androidassistant.model.YunwuDefaults
import com.linbo.androidassistant.model.ZhipuDefaults
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "assistant_settings")

class SettingsRepository(
    private val context: Context,
) {
    private object Keys {
        val baseUrl = stringPreferencesKey("base_url")
        val apiKey = stringPreferencesKey("api_key")
        val defaultModel = stringPreferencesKey("default_model")
        val knownModels = stringPreferencesKey("known_models")
        val systemPrompt = stringPreferencesKey("system_prompt")
        val modelPersonality = stringPreferencesKey("model_personality")
        val customInstructions = stringPreferencesKey("custom_instructions")
        val accessMode = stringPreferencesKey("access_mode")
        val workspaceUri = stringPreferencesKey("workspace_uri")
        val workspaceName = stringPreferencesKey("workspace_name")
        val temperature = doublePreferencesKey("temperature")
        val shellPath = stringPreferencesKey("shell_path")
        val themeMode = stringPreferencesKey("theme_mode")
        val accentColor = stringPreferencesKey("accent_color")
        val backgroundColor = stringPreferencesKey("background_color")
        val foregroundColor = stringPreferencesKey("foreground_color")
        val contrastLevel = intPreferencesKey("contrast_level")
        val translucentSidebar = booleanPreferencesKey("translucent_sidebar")
        val defaultOpenTarget = stringPreferencesKey("default_open_target")
        val integratedShell = stringPreferencesKey("integrated_shell")
    }

    val settingsFlow: Flow<AssistantSettings> = context.settingsDataStore.data.map { preferences ->
        preferences.toSettings()
    }

    suspend fun saveDraft(draft: SettingsDraft, previous: AssistantSettings) {
        saveSettings(draft.toSettings(previous))
    }

    suspend fun saveSettings(settings: AssistantSettings) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.baseUrl] = settings.baseUrl
            preferences[Keys.apiKey] = settings.apiKey
            preferences[Keys.defaultModel] = settings.defaultModel
            preferences[Keys.knownModels] = settings.knownModels.joinToString(",")
            preferences[Keys.systemPrompt] = settings.systemPrompt
            preferences[Keys.modelPersonality] = settings.modelPersonality
            preferences[Keys.customInstructions] = settings.customInstructions
            preferences[Keys.accessMode] = settings.accessMode.name
            preferences[Keys.temperature] = settings.temperature
            preferences[Keys.shellPath] = settings.shellPath
            preferences[Keys.themeMode] = settings.themeMode
            preferences[Keys.accentColor] = settings.accentColor
            preferences[Keys.backgroundColor] = settings.backgroundColor
            preferences[Keys.foregroundColor] = settings.foregroundColor
            preferences[Keys.contrastLevel] = settings.contrastLevel
            preferences[Keys.translucentSidebar] = settings.translucentSidebar
            preferences[Keys.defaultOpenTarget] = settings.defaultOpenTarget
            preferences[Keys.integratedShell] = settings.integratedShell

            if (settings.workspaceUri.isNullOrBlank()) {
                preferences.remove(Keys.workspaceUri)
            } else {
                preferences[Keys.workspaceUri] = settings.workspaceUri
            }

            if (settings.workspaceName.isNullOrBlank()) {
                preferences.remove(Keys.workspaceName)
            } else {
                preferences[Keys.workspaceName] = settings.workspaceName
            }
        }
    }

    suspend fun setWorkspace(uri: String?, name: String?) {
        context.settingsDataStore.edit { preferences ->
            if (uri.isNullOrBlank()) {
                preferences.remove(Keys.workspaceUri)
            } else {
                preferences[Keys.workspaceUri] = uri
            }

            if (name.isNullOrBlank()) {
                preferences.remove(Keys.workspaceName)
            } else {
                preferences[Keys.workspaceName] = name
            }
        }
    }

    suspend fun setDefaultModel(model: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.defaultModel] = model
        }
    }

    suspend fun setAccessMode(mode: AccessMode) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.accessMode] = mode.name
        }
    }

    private fun Preferences.toSettings(): AssistantSettings {
        val defaults = AssistantSettings()
        val storedApiKey = this[Keys.apiKey] ?: defaults.apiKey
        val defaultModelValue = this[Keys.defaultModel] ?: defaults.defaultModel
        val provider = ModelCatalog.providerFor(defaultModelValue)
        val safeKnownModels = if (provider != ModelProvider.CUSTOM) {
            ModelCatalog.models
        } else {
            this[Keys.knownModels]
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?.distinct()
                .orEmpty()
                .ifEmpty { defaults.knownModels }
        }
        val safeDefaultModel = if (defaultModelValue !in safeKnownModels && provider != ModelProvider.CUSTOM) {
            defaults.defaultModel
        } else {
            defaultModelValue
        }
        val effectiveProvider = ModelCatalog.providerFor(safeDefaultModel)
        val baseUrlValue = when (effectiveProvider) {
            ModelProvider.YUNWU -> YunwuDefaults.baseUrl
            ModelProvider.GEMINI -> GeminiDefaults.baseUrl
            ModelProvider.DEEPSEEK -> DeepSeekDefaults.baseUrl
            ModelProvider.MINIMAX -> MiniMaxDefaults.baseUrl
            ModelProvider.ZHIPU -> ZhipuDefaults.baseUrl
            ModelProvider.CUSTOM -> this[Keys.baseUrl] ?: defaults.baseUrl
        }
        val apiKeyValue = when (effectiveProvider) {
            ModelProvider.YUNWU -> BuildConfig.DEFAULT_YUNWU_API_KEY.ifBlank { storedApiKey }
            ModelProvider.GEMINI -> BuildConfig.DEFAULT_GEMINI_API_KEY.ifBlank { storedApiKey }
            ModelProvider.DEEPSEEK -> BuildConfig.DEFAULT_DEEPSEEK_API_KEY.ifBlank { storedApiKey }
            ModelProvider.MINIMAX -> BuildConfig.DEFAULT_MINIMAX_API_KEY.ifBlank { storedApiKey }
            ModelProvider.ZHIPU -> BuildConfig.DEFAULT_ZHIPU_API_KEY.ifBlank { storedApiKey }
            ModelProvider.CUSTOM -> storedApiKey
        }

        return AssistantSettings(
            baseUrl = baseUrlValue,
            apiKey = apiKeyValue,
            defaultModel = safeDefaultModel,
            knownModels = safeKnownModels,
            systemPrompt = normalizeSystemPrompt(this[Keys.systemPrompt], defaults.systemPrompt),
            modelPersonality = this[Keys.modelPersonality] ?: defaults.modelPersonality,
            customInstructions = this[Keys.customInstructions] ?: defaults.customInstructions,
            accessMode = this[Keys.accessMode]
                ?.let { value -> runCatching { AccessMode.valueOf(value) }.getOrNull() }
                ?: defaults.accessMode,
            workspaceUri = this[Keys.workspaceUri],
            workspaceName = this[Keys.workspaceName],
            temperature = this[Keys.temperature] ?: defaults.temperature,
            shellPath = this[Keys.shellPath] ?: defaults.shellPath,
            themeMode = this[Keys.themeMode] ?: defaults.themeMode,
            accentColor = this[Keys.accentColor] ?: defaults.accentColor,
            backgroundColor = this[Keys.backgroundColor] ?: defaults.backgroundColor,
            foregroundColor = this[Keys.foregroundColor] ?: defaults.foregroundColor,
            contrastLevel = this[Keys.contrastLevel] ?: defaults.contrastLevel,
            translucentSidebar = this[Keys.translucentSidebar] ?: defaults.translucentSidebar,
            defaultOpenTarget = this[Keys.defaultOpenTarget] ?: defaults.defaultOpenTarget,
            integratedShell = this[Keys.integratedShell] ?: defaults.integratedShell,
        )
    }

    private fun normalizeSystemPrompt(storedPrompt: String?, defaultPrompt: String): String {
        if (storedPrompt.isNullOrBlank()) {
            return defaultPrompt
        }
        val trimmed = storedPrompt.trim()
        val looksLikeOldDefault = listOf(
            "You are a mobile coding agent running inside an Android assistant app",
            "You are an expert mobile coding agent",
            "You are an Android coding agent",
            "Work like a careful coding assistant",
            "Agent workflow for every task",
            "Core principles:",
        ).any { marker -> trimmed.contains(marker) }
        val missingCurrentTermuxRule = !trimmed.contains("setup_termux_coding_environment") ||
            !trimmed.contains("do not keep reopening Termux")
        val missingCurrentApkPipeline = trimmed.contains("APK 分析与解包") &&
            (!trimmed.contains("inspect_apk_project") || !trimmed.contains("rebuild_sign_apk"))

        return if ((looksLikeOldDefault && (trimmed != DEFAULT_SYSTEM_PROMPT_TEXT.trim() || missingCurrentTermuxRule)) ||
            missingCurrentApkPipeline
        ) {
            defaultPrompt
        } else {
            trimmed
        }
    }
}
