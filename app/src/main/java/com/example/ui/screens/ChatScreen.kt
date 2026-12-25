package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CachedAttachment
import com.example.data.local.AiBackend
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChimeraSettings
import com.example.ui.ChatTurnState
import com.example.ui.SyncUiState
import com.example.ui.components.ChimeraOrbAvatar
import com.example.ui.components.EvidenceDigestChip
import com.example.ui.components.FormattedAgentContent
import com.example.ui.components.LocalImageThumbnail
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalChimeraColors
import com.example.ui.theme.XvfMonoFontFamily

private data class SlashCommandHint(
    val command: String,
    val template: String,
    val description: String
)

private val SLASH_COMMANDS = listOf(
    SlashCommandHint("/plan", "/plan ", "Generate Gemini checklist"),
    SlashCommandHint("/audit", "/audit ", "Security & reliability audit"),
    SlashCommandHint("/remember", "/remember key = ", "Save fact to Vault Memory"),
    SlashCommandHint("/artifact", "/artifact report.md", "Save last reply to Vault"),
    SlashCommandHint("/sync", "/sync", "Pull remote Chimera state"),
    SlashCommandHint("/reset", "/reset", "Clear chat & steps"),
    SlashCommandHint("/help", "/help", "List console commands")
)

@Composable
fun ChatScreen(
    messages: List<ChatMessageEntity>,
    chatState: ChatTurnState,
    settings: ChimeraSettings,
    syncState: SyncUiState,
    pendingAttachment: CachedAttachment?,
    transientNotice: String?,
    onAttachImage: (Uri) -> Unit,
    onRemoveAttachment: () -> Unit,
    onSaveArtifact: (ChatMessageEntity) -> Unit,
    onDismissNotice: () -> Unit,
    onSendPrompt: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onResetChat: () -> Unit,
    onDismissError: () -> Unit,
    onPullSync: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val extended = LocalChimeraColors.current
    val isRunning = chatState is ChatTurnState.Running

    // Zero-permission Android Photo Picker per Google Play Policy
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAttachImage(uri)
        }
    }

    val matchingSlashCommands = remember(inputText) {
        val trimmed = inputText.trimStart()
        if (!trimmed.startsWith("/") || trimmed.contains(' ')) {
            emptyList()
        } else {
            val query = trimmed.lowercase()
            SLASH_COMMANDS.filter { it.command.startsWith(query) }
        }
    }

    LaunchedEffect(messages.size, (chatState as? ChatTurnState.Running)?.streamedText?.length) {
        val totalItems = messages.size + if (isRunning) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        // Console Top Header
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        ChimeraOrbAvatar(size = 38.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val badgeDot = when (settings.activeBackend) {
                                    AiBackend.GEMINI -> MaterialTheme.colorScheme.primary
                                    AiBackend.CUSTOM_OPENAI -> MaterialTheme.colorScheme.secondary
                                    AiBackend.CHIMERA_SERVER -> extended.statusOk
                                }
                                StatusPill(
                                    label = settings.activeBackend.shortBadge,
                                    dotColor = badgeDot,
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    textColor = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { onOpenSettings() }
                                        .testTag("chat_engine_badge")
                                )
                                if (syncState.sseConnected) {
                                    StatusPill(
                                        label = "SSE",
                                        dotColor = extended.statusOk,
                                        containerColor = extended.statusOkBg
                                    )
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onPullSync,
                            modifier = Modifier.testTag("chat_sync_button")
                        ) {
                            if (syncState.isPulling) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Sync,
                                    contentDescription = stringResource(R.string.chat_sync_cd),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = onResetChat,
                            modifier = Modifier.testTag("chat_reset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = stringResource(R.string.chat_reset_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(extended.hairlineBorder)
                )
            }
        }

        // Transient Notice Banner
        AnimatedVisibility(visible = !transientNotice.isNullOrBlank()) {
            Surface(
                color = extended.statusOkBg,
                border = BorderStroke(1.dp, extended.statusOk.copy(alpha = 0.35f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = transientNotice.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = XvfMonoFontFamily),
                        color = extended.statusOk,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismissNotice) {
                        Text("OK", color = extended.statusOk)
                    }
                }
            }
        }

        // Message Stream or Empty State
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            if (messages.isEmpty() && !isRunning) {
                EmptyChatState(
                    onPickSuggestion = { prompt -> onSendPrompt(prompt) },
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 640.dp)
                )
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 680.dp)
                        .testTag("chat_message_list")
                ) {
                    items(messages, key = { it.id }) { msg ->
                        ChatMessageCard(
                            message = msg,
                            onSaveArtifact = { onSaveArtifact(msg) }
                        )
                    }
                    if (chatState is ChatTurnState.Running) {
                        item(key = "streaming_turn") {
                            StreamingTurnCard(
                                activeStep = chatState.activeStep,
                                streamedText = chatState.streamedText
                            )
                        }
                    }
                }
            }
        }

        // Transparent Error Banner
        AnimatedVisibility(visible = chatState is ChatTurnState.Error) {
            val err = chatState as? ChatTurnState.Error
            if (err != null) {
                Surface(
                    color = extended.statusErrBg,
                    border = BorderStroke(1.dp, extended.statusErr.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("chat_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = err.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = extended.statusErr,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                onDismissError()
                                onSendPrompt(err.lastPrompt)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Retry",
                                modifier = Modifier.size(16.dp),
                                tint = extended.statusErr
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Retry", color = extended.statusErr)
                        }
                    }
                }
            }
        }

        // Slash Command Autocomplete Bar
        AnimatedVisibility(visible = matchingSlashCommands.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .testTag("slash_command_bar")
            ) {
                items(matchingSlashCommands, key = { it.command }) { hint ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable {
                                if (hint.template == hint.command) {
                                    inputText = ""
                                    onSendPrompt(hint.command)
                                } else {
                                    inputText = hint.template
                                }
                            }
                            .testTag("slash_cmd_${hint.command.removePrefix("/")}")
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(
                                text = hint.command,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = XvfMonoFontFamily),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = hint.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Pending Vision Attachment Preview
        AnimatedVisibility(visible = pendingAttachment != null) {
            pendingAttachment?.let { att ->
                val imgBitmap = remember(att.filePath) { att.bitmap.asImageBitmap() }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .testTag("chat_attachment_preview")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            bitmap = imgBitmap,
                            contentDescription = "Attached image preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Gemini Vision Attachment",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${att.bitmap.width}×${att.bitmap.height} · Ready for multimodal analysis",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = XvfMonoFontFamily),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = onRemoveAttachment,
                            modifier = Modifier.testTag("chat_remove_attachment_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.chat_remove_attach_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Floating OLED Composer
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(extended.hairlineBorder)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isRunning,
                        modifier = Modifier.testTag("chat_attach_image_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Image,
                            contentDescription = stringResource(R.string.chat_attach_cd),
                            tint = if (pendingAttachment != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.chat_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        maxLines = 5,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                            unfocusedBorderColor = extended.hairlineBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_prompt_input")
                    )

                    val canSend = (inputText.isNotBlank() || pendingAttachment != null) && !isRunning
                    Surface(
                        color = when {
                            isRunning -> extended.statusErrBg
                            canSend -> extended.userBubble
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        },
                        shape = CircleShape,
                        border = if (isRunning) BorderStroke(1.dp, extended.statusErr) else null
                    ) {
                        IconButton(
                            onClick = {
                                if (isRunning) {
                                    onStopGeneration()
                                } else if (inputText.isNotBlank() || pendingAttachment != null) {
                                    val promptToSend = inputText
                                    inputText = ""
                                    onSendPrompt(promptToSend)
                                }
                            },
                            modifier = Modifier.testTag(if (isRunning) "chat_stop_button" else "chat_send_button")
                        ) {
                            Icon(
                                imageVector = if (isRunning) Icons.Filled.Stop else Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(
                                    if (isRunning) R.string.chat_stop_cd else R.string.chat_send_cd
                                ),
                                tint = when {
                                    isRunning -> extended.statusErr
                                    canSend -> Color.White
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyChatState(
    onPickSuggestion: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalChimeraColors.current
    val suggestions = listOf(
        stringResource(R.string.chat_suggestion_1),
        stringResource(R.string.chat_suggestion_2),
        stringResource(R.string.chat_suggestion_3)
    )

    Column(
        modifier = modifier
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                            Color.Transparent
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            ChimeraOrbAvatar(size = 66.dp)
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.chat_empty_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.chat_empty_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(22.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            suggestions.forEachIndexed { idx, prompt ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, extended.hairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPickSuggestion(prompt) }
                        .testTag("chat_suggestion_$idx")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = prompt,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatMessageCard(
    message: ChatMessageEntity,
    onSaveArtifact: () -> Unit
) {
    val extended = LocalChimeraColors.current
    val clipboard = LocalClipboardManager.current
    val isUser = message.role == "user"

    if (isUser) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Surface(
                color = extended.userBubble,
                shape = RoundedCornerShape(
                    topStart = 20.dp,
                    topEnd = 20.dp,
                    bottomStart = 20.dp,
                    bottomEnd = 8.dp
                ),
                modifier = Modifier.widthIn(max = 320.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    if (message.attachmentPath.isNotBlank()) {
                        LocalImageThumbnail(
                            filePath = message.attachmentPath,
                            contentDescription = "Attached screenshot",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White
                    )
                    if (message.domainTag.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "#${message.domainTag}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = XvfMonoFontFamily),
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                }
            }
        }
    } else {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, extended.hairlineBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        ChimeraOrbAvatar(size = 24.dp)
                        Text(
                            text = stringResource(R.string.chat_role_agent),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (message.modelLabel.isNotBlank()) {
                            Text(
                                text = "· ${message.modelLabel}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = XvfMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onSaveArtifact,
                            modifier = Modifier.testTag("chat_save_artifact_${message.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BookmarkAdd,
                                contentDescription = stringResource(R.string.chat_save_artifact_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { clipboard.setText(AnnotatedString(message.content)) }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = stringResource(R.string.chat_copy_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                FormattedAgentContent(
                    text = message.content,
                    modifier = Modifier.fillMaxWidth()
                )

                if (message.evidenceId.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    EvidenceDigestChip(evidenceId = message.evidenceId)
                }
            }
        }
    }
}

@Composable
private fun StreamingTurnCard(
    activeStep: String,
    streamedText: String
) {
    val extended = LocalChimeraColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chat_streaming_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                StatusPill(
                    label = activeStep,
                    dotColor = MaterialTheme.colorScheme.primary,
                    containerColor = extended.accentSubtle
                )
            }
            if (streamedText.isNotBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                FormattedAgentContent(
                    text = streamedText,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.chat_streaming_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
