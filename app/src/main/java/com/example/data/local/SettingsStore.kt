package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.chimeraPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "chimera_settings"
)

data class ChimeraSettings(
    val themeMode: ThemeMode = ThemeMode.OLED,
    val activeBackend: AiBackend = AiBackend.GEMINI,
    val executionMode: ExecutionMode = ExecutionMode.STRUCTURED_AGENT,
    val customBaseUrl: String = "https://openrouter.ai/api/v1",
    val customModel: String = "nousresearch/hermes-3-llama-3.1-70b",
    val customApiKey: String = "",
    val chimeraServerUrl: String = "http://127.0.0.1:8787",
    val chimeraAuthToken: String = "",
    val chimeraSseEnabled: Boolean = false,
    val customInstructions: String = ""
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACTIVE_BACKEND = stringPreferencesKey("active_backend")
        val EXECUTION_MODE = stringPreferencesKey("execution_mode")
        val CUSTOM_BASE_URL = stringPreferencesKey("custom_base_url")
        val CUSTOM_MODEL = stringPreferencesKey("custom_model")
        val CUSTOM_API_KEY = stringPreferencesKey("custom_api_key")
        val CHIMERA_SERVER_URL = stringPreferencesKey("chimera_server_url")
        val CHIMERA_AUTH_TOKEN = stringPreferencesKey("chimera_auth_token")
        val CHIMERA_SSE_ENABLED = booleanPreferencesKey("chimera_sse_enabled")
        val CUSTOM_INSTRUCTIONS = stringPreferencesKey("custom_instructions")
    }

    val settingsFlow: Flow<ChimeraSettings> = context.chimeraPrefsDataStore.data.map { prefs ->
        ChimeraSettings(
            themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE]),
            activeBackend = AiBackend.fromKey(prefs[Keys.ACTIVE_BACKEND]),
            executionMode = ExecutionMode.fromKey(prefs[Keys.EXECUTION_MODE]),
            customBaseUrl = prefs[Keys.CUSTOM_BASE_URL] ?: "https://openrouter.ai/api/v1",
            customModel = prefs[Keys.CUSTOM_MODEL] ?: "nousresearch/hermes-3-llama-3.1-70b",
            customApiKey = prefs[Keys.CUSTOM_API_KEY] ?: "",
            chimeraServerUrl = prefs[Keys.CHIMERA_SERVER_URL] ?: "http://127.0.0.1:8787",
            chimeraAuthToken = prefs[Keys.CHIMERA_AUTH_TOKEN] ?: "",
            chimeraSseEnabled = prefs[Keys.CHIMERA_SSE_ENABLED] ?: false,
            customInstructions = prefs[Keys.CUSTOM_INSTRUCTIONS] ?: ""
        )
    }

    suspend fun current(): ChimeraSettings = settingsFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.chimeraPrefsDataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }

    suspend fun setActiveBackend(backend: AiBackend) {
        context.chimeraPrefsDataStore.edit { it[Keys.ACTIVE_BACKEND] = backend.key }
    }

    suspend fun setExecutionMode(mode: ExecutionMode) {
        context.chimeraPrefsDataStore.edit { it[Keys.EXECUTION_MODE] = mode.key }
    }

    suspend fun saveCustomEndpoint(baseUrl: String, model: String, apiKey: String) {
        context.chimeraPrefsDataStore.edit {
            it[Keys.CUSTOM_BASE_URL] = baseUrl.trim()
            it[Keys.CUSTOM_MODEL] = model.trim()
            it[Keys.CUSTOM_API_KEY] = apiKey.trim()
        }
    }

    suspend fun saveChimeraSync(serverUrl: String, authToken: String) {
        context.chimeraPrefsDataStore.edit {
            it[Keys.CHIMERA_SERVER_URL] = serverUrl.trim().trimEnd('/')
            it[Keys.CHIMERA_AUTH_TOKEN] = authToken.trim()
        }
    }

    suspend fun setChimeraSseEnabled(enabled: Boolean) {
        context.chimeraPrefsDataStore.edit { it[Keys.CHIMERA_SSE_ENABLED] = enabled }
    }

    suspend fun saveCustomInstructions(instructions: String) {
        context.chimeraPrefsDataStore.edit {
            it[Keys.CUSTOM_INSTRUCTIONS] = instructions.trim().take(4000)
        }
    }
}
