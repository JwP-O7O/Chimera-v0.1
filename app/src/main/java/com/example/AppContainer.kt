package com.example

import android.content.Context
import com.example.data.ChimeraRepository
import com.example.data.local.ChimeraDatabase
import com.example.data.local.SettingsStore
import com.example.data.remote.ChimeraServerClient
import com.example.data.remote.GeminiAiClient
import com.example.data.remote.OpenAiCompatibleClient

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database: ChimeraDatabase by lazy { ChimeraDatabase.build(appContext) }
    private val settingsStore: SettingsStore by lazy { SettingsStore(appContext) }
    private val geminiAiClient: GeminiAiClient by lazy { GeminiAiClient() }
    private val openAiClient: OpenAiCompatibleClient by lazy { OpenAiCompatibleClient() }
    private val chimeraServerClient: ChimeraServerClient by lazy { ChimeraServerClient() }

    val repository: ChimeraRepository by lazy {
        ChimeraRepository(
            appContext = appContext,
            dao = database.chimeraDao(),
            settingsStore = settingsStore,
            geminiClient = geminiAiClient,
            openAiClient = openAiClient,
            chimeraServerClient = chimeraServerClient
        )
    }
}
