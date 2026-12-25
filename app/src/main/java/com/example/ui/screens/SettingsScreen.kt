package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AiBackend
import com.example.data.local.ChimeraSettings
import com.example.data.local.ExecutionMode
import com.example.data.local.ThemeMode
import com.example.ui.SyncUiState
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalChimeraColors
import com.example.ui.theme.XvfMonoFontFamily

@Composable
fun SettingsScreen(
    settings: ChimeraSettings,
    syncState: SyncUiState,
    onSelectBackend: (AiBackend) -> Unit,
    onSelectExecutionMode: (ExecutionMode) -> Unit,
    onSaveCustomEndpoint: (String, String, String) -> Unit,
    onSaveChimeraSync: (String, String) -> Unit,
    onToggleSse: (Boolean) -> Unit,
    onTestHealth: () -> Unit,
    onPullNow: () -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onSaveInstructions: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalChimeraColors.current

    var customBaseUrl by rememberSaveable { mutableStateOf(settings.customBaseUrl) }
    var customModel by rememberSaveable { mutableStateOf(settings.customModel) }
    var customApiKey by rememberSaveable { mutableStateOf(settings.customApiKey) }
    var chimeraUrl by rememberSaveable { mutableStateOf(settings.chimeraServerUrl) }
    var chimeraToken by rememberSaveable { mutableStateOf(settings.chimeraAuthToken) }
    var instructions by rememberSaveable { mutableStateOf(settings.customInstructions) }

    LaunchedEffect(settings) {
        if (customBaseUrl.isBlank()) customBaseUrl = settings.customBaseUrl
        if (customModel.isBlank()) customModel = settings.customModel
        if (chimeraUrl.isBlank()) chimeraUrl = settings.chimeraServerUrl
        if (instructions.isBlank() && settings.customInstructions.isNotBlank()) {
            instructions = settings.customInstructions
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = stringResource(R.string.settings_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(extended.hairlineBorder)
        )

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .testTag("settings_list")
        ) {
            if (!syncState.statusMessage.isNullOrBlank() || !syncState.errorMessage.isNullOrBlank()) {
                item(key = "sync_banner") {
                    val isErr = !syncState.errorMessage.isNullOrBlank()
                    Surface(
                        color = if (isErr) extended.statusErrBg else extended.statusOkBg,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            (if (isErr) extended.statusErr else extended.statusOk).copy(alpha = 0.4f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = syncState.errorMessage ?: syncState.statusMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = XvfMonoFontFamily),
                            color = if (isErr) extended.statusErr else extended.statusOk,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // 1. Execution Engine Selector
            item(key = "engine_section") {
                SettingsCard(
                    title = stringResource(R.string.settings_section_engine),
                    icon = Icons.Outlined.AutoAwesome
                ) {
                    EngineRadioRow(
                        title = stringResource(R.string.settings_engine_gemini),
                        subtitle = stringResource(R.string.settings_engine_gemini_desc),
                        selected = settings.activeBackend == AiBackend.GEMINI,
                        onClick = { onSelectBackend(AiBackend.GEMINI) },
                        testTag = "engine_gemini"
                    )
                    EngineRadioRow(
                        title = stringResource(R.string.settings_engine_custom),
                        subtitle = stringResource(R.string.settings_engine_custom_desc),
                        selected = settings.activeBackend == AiBackend.CUSTOM_OPENAI,
                        onClick = { onSelectBackend(AiBackend.CUSTOM_OPENAI) },
                        testTag = "engine_custom"
                    )
                    EngineRadioRow(
                        title = stringResource(R.string.settings_engine_chimera),
                        subtitle = stringResource(R.string.settings_engine_chimera_desc),
                        selected = settings.activeBackend == AiBackend.CHIMERA_SERVER,
                        onClick = { onSelectBackend(AiBackend.CHIMERA_SERVER) },
                        testTag = "engine_chimera"
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.settings_section_mode),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        ExecutionMode.entries.forEach { mode ->
                            val selected = settings.executionMode == mode
                            Surface(
                                color = if (selected) extended.accentSubtle else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else extended.hairlineBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onSelectExecutionMode(mode) }
                                    .testTag("mode_${mode.key}")
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(
                                            if (mode == ExecutionMode.SOLO_FAST) {
                                                R.string.settings_mode_solo_desc
                                            } else {
                                                R.string.settings_mode_agent_desc
                                            }
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Custom OpenAI-Compatible Endpoint
            item(key = "custom_endpoint_section") {
                SettingsCard(
                    title = stringResource(R.string.settings_section_custom),
                    icon = Icons.Outlined.Hub
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PresetChip("OpenRouter") {
                            customBaseUrl = "https://openrouter.ai/api/v1"
                            customModel = "nousresearch/hermes-3-llama-3.1-70b"
                        }
                        PresetChip("Ollama") {
                            customBaseUrl = "http://127.0.0.1:11434/v1"
                            customModel = "qwen2.5-coder:1.5b"
                        }
                        PresetChip("OpenAI") {
                            customBaseUrl = "https://api.openai.com/v1"
                            customModel = "gpt-4o-mini"
                        }
                    }

                    ConsoleTextField(
                        value = customBaseUrl,
                        onValueChange = { customBaseUrl = it },
                        label = stringResource(R.string.settings_custom_base_url),
                        testTag = "settings_custom_url"
                    )
                    ConsoleTextField(
                        value = customModel,
                        onValueChange = { customModel = it },
                        label = stringResource(R.string.settings_custom_model),
                        testTag = "settings_custom_model"
                    )
                    ConsoleTextField(
                        value = customApiKey,
                        onValueChange = { customApiKey = it },
                        label = stringResource(R.string.settings_custom_api_key),
                        isSecret = true,
                        testTag = "settings_custom_key"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = {
                                onSaveCustomEndpoint(customBaseUrl, customModel, customApiKey)
                            },
                            modifier = Modifier.testTag("settings_save_custom")
                        ) {
                            Text(stringResource(R.string.settings_save))
                        }
                    }
                }
            }

            // 3. Chimera Server Sync
            item(key = "chimera_sync_section") {
                SettingsCard(
                    title = stringResource(R.string.settings_section_sync),
                    icon = Icons.Outlined.CloudSync
                ) {
                    syncState.health?.let { health ->
                        StatusPill(
                            label = "NODE ${health.provider}/${health.model} · ${"%.1f".format(health.rssMb)}MB",
                            dotColor = if (health.ok) extended.statusOk else extended.statusErr,
                            containerColor = if (health.ok) extended.statusOkBg else extended.statusErrBg
                        )
                    }

                    ConsoleTextField(
                        value = chimeraUrl,
                        onValueChange = { chimeraUrl = it },
                        label = stringResource(R.string.settings_sync_url),
                        testTag = "settings_chimera_url"
                    )
                    ConsoleTextField(
                        value = chimeraToken,
                        onValueChange = { chimeraToken = it },
                        label = stringResource(R.string.settings_sync_token),
                        isSecret = true,
                        testTag = "settings_chimera_token"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onSaveChimeraSync(chimeraUrl, chimeraToken)
                                onTestHealth()
                            },
                            enabled = !syncState.isTesting,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_test_health")
                        ) {
                            if (syncState.isTesting) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(stringResource(R.string.settings_sync_test))
                        }
                        FilledTonalButton(
                            onClick = {
                                onSaveChimeraSync(chimeraUrl, chimeraToken)
                                onPullNow()
                            },
                            enabled = !syncState.isPulling,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_pull_now")
                        ) {
                            if (syncState.isPulling) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(stringResource(R.string.settings_sync_pull))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_sync_sse_toggle),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.settings_sync_sse_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.chimeraSseEnabled,
                            onCheckedChange = { enabled ->
                                onSaveChimeraSync(chimeraUrl, chimeraToken)
                                onToggleSse(enabled)
                            },
                            modifier = Modifier.testTag("settings_sse_switch")
                        )
                    }
                }
            }

            // 4. Appearance & Custom Instructions
            item(key = "appearance_section") {
                SettingsCard(
                    title = stringResource(R.string.settings_section_appearance),
                    icon = Icons.Outlined.Palette
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            val selected = settings.themeMode == mode
                            Surface(
                                color = if (selected) extended.accentSubtle else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else extended.hairlineBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onSelectTheme(mode) }
                                    .testTag("theme_${mode.key}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(vertical = 13.dp, horizontal = 8.dp)
                                ) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    OutlinedTextField(
                        value = instructions,
                        onValueChange = { instructions = it },
                        label = { Text(stringResource(R.string.settings_instructions_label)) },
                        placeholder = { Text(stringResource(R.string.settings_instructions_hint)) },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            unfocusedBorderColor = extended.hairlineBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_instructions_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = { onSaveInstructions(instructions) },
                            modifier = Modifier.testTag("settings_save_instructions")
                        ) {
                            Text(stringResource(R.string.settings_save))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    val extended = LocalChimeraColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, extended.hairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
        }
    }
}

@Composable
private fun EngineRadioRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val extended = LocalChimeraColors.current
    Surface(
        color = if (selected) extended.accentSubtle else MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else extended.hairlineBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = onClick)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PresetChip(label: String, onClick: () -> Unit) {
    val extended = LocalChimeraColors.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, extended.hairlineBorder),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun ConsoleTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isSecret: Boolean = false,
    testTag: String
) {
    val extended = LocalChimeraColors.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (isSecret) {
            PasswordVisualTransformation()
        } else {
            androidx.compose.ui.text.input.VisualTransformation.None
        },
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = XvfMonoFontFamily),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            unfocusedBorderColor = extended.hairlineBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
}
