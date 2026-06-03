package com.linbo.androidassistant.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.linbo.androidassistant.model.ConversationSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val Context.conversationDataStore by preferencesDataStore(name = "assistant_conversations")

class ConversationRepository(
    private val context: Context,
) {
    private object Keys {
        val snapshot = stringPreferencesKey("snapshot_json")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val snapshotFlow: Flow<ConversationSnapshot?> = context.conversationDataStore.data.map { preferences ->
        val raw = preferences[Keys.snapshot] ?: return@map null
        runCatching {
            json.decodeFromString(ConversationSnapshot.serializer(), raw)
        }.getOrNull()
    }

    suspend fun save(
        sessions: List<ConversationSession>,
        archivedSessions: List<ConversationSession>,
        currentSessionId: String,
    ) {
        val cleanSessions = sessions
            .sortedByDescending { it.updatedAt }
            .take(MAX_SAVED_SESSIONS)
            .ifEmpty { listOf(ConversationSession.fresh()) }
        val cleanArchivedSessions = archivedSessions
            .sortedByDescending { it.updatedAt }
            .take(MAX_SAVED_SESSIONS)
        val safeCurrentSessionId = currentSessionId.takeIf { id -> cleanSessions.any { it.id == id } }
            ?: cleanSessions.first().id
        val snapshot = ConversationSnapshot(
            sessions = cleanSessions,
            archivedSessions = cleanArchivedSessions,
            currentSessionId = safeCurrentSessionId,
        )

        context.conversationDataStore.edit { preferences ->
            preferences[Keys.snapshot] = json.encodeToString(ConversationSnapshot.serializer(), snapshot)
        }
    }

    private companion object {
        const val MAX_SAVED_SESSIONS = 50
    }
}

@Serializable
data class ConversationSnapshot(
    val sessions: List<ConversationSession>,
    val archivedSessions: List<ConversationSession> = emptyList(),
    val currentSessionId: String,
)
