package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ChecklistItemEntity
import com.example.data.local.ChecklistStatus
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalChimeraColors
import com.example.ui.theme.XvfMonoFontFamily

@Composable
fun ChecklistScreen(
    items: List<ChecklistItemEntity>,
    isGeneratingPlan: Boolean,
    planError: String?,
    onAddItem: (String) -> Unit,
    onCycleItem: (ChecklistItemEntity) -> Unit,
    onRunInChat: (ChecklistItemEntity) -> Unit,
    onDeleteItem: (Long) -> Unit,
    onClearCompleted: () -> Unit,
    onGeneratePlan: (String) -> Unit,
    onDismissPlanError: () -> Unit,
    modifier: Modifier = Modifier
) {
    var draftTitle by rememberSaveable { mutableStateOf("") }
    var showAiDialog by rememberSaveable { mutableStateOf(false) }
    var aiGoalInput by rememberSaveable { mutableStateOf("") }
    val extended = LocalChimeraColors.current

    val doneCount = remember(items) { items.count { it.status == ChecklistStatus.DONE.wireValue } }
    val progressTarget = if (items.isEmpty()) 0f else doneCount.toFloat() / items.size.toFloat()
    val animatedProgress by animateFloatAsState(targetValue = progressTarget, label = "checklistProgress")

    if (showAiDialog) {
        AlertDialog(
            onDismissRequest = { showAiDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = stringResource(R.string.checklist_ai_dialog_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                OutlinedTextField(
                    value = aiGoalInput,
                    onValueChange = { aiGoalInput = it },
                    placeholder = { Text(stringResource(R.string.checklist_ai_dialog_hint)) },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("checklist_ai_goal_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val goal = aiGoalInput.trim()
                        if (goal.isNotEmpty()) {
                            showAiDialog = false
                            aiGoalInput = ""
                            onGeneratePlan(goal)
                        }
                    },
                    enabled = aiGoalInput.isNotBlank(),
                    modifier = Modifier.testTag("checklist_ai_confirm_button")
                ) {
                    Text(stringResource(R.string.checklist_ai_dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAiDialog = false }) {
                    Text(stringResource(R.string.checklist_ai_dialog_cancel))
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header & Progress
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.checklist_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.checklist_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                FilledTonalButton(
                    onClick = { showAiDialog = true },
                    enabled = !isGeneratingPlan,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = extended.accentSubtle,
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("checklist_ai_plan_button")
                ) {
                    if (isGeneratingPlan) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.checklist_generate_ai))
                }
            }

            if (items.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$doneCount / ${items.size} completed",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = XvfMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (doneCount > 0) {
                        TextButton(
                            onClick = onClearCompleted,
                            modifier = Modifier.testTag("checklist_clear_done_button")
                        ) {
                            Text(
                                text = stringResource(R.string.checklist_clear_done),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    color = extended.statusOk,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Quick-add input row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draftTitle,
                    onValueChange = { draftTitle = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.checklist_add_placeholder),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                        unfocusedBorderColor = extended.hairlineBorder
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("checklist_add_input")
                )
                Surface(
                    color = if (draftTitle.isNotBlank()) extended.userBubble else MaterialTheme.colorScheme.surfaceVariant,
                    shape = CircleShape
                ) {
                    IconButton(
                        onClick = {
                            if (draftTitle.isNotBlank()) {
                                onAddItem(draftTitle)
                                draftTitle = ""
                            }
                        },
                        modifier = Modifier.testTag("checklist_add_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.checklist_add_cd),
                            tint = if (draftTitle.isNotBlank()) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            AnimatedVisibility(visible = !planError.isNullOrBlank()) {
                Surface(
                    color = extended.statusErrBg,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, extended.statusErr.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = planError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = extended.statusErr,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismissPlanError) {
                            Text("OK", color = extended.statusErr)
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(extended.hairlineBorder)
        )

        if (items.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 420.dp)
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Checklist,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.checklist_empty_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.checklist_empty_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .testTag("checklist_list")
            ) {
                itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                    ChecklistRowCard(
                        index = index + 1,
                        item = item,
                        onCycle = { onCycleItem(item) },
                        onRunInChat = { onRunInChat(item) },
                        onDelete = { onDeleteItem(item.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChecklistRowCard(
    index: Int,
    item: ChecklistItemEntity,
    onCycle: () -> Unit,
    onRunInChat: () -> Unit,
    onDelete: () -> Unit
) {
    val extended = LocalChimeraColors.current
    val status = ChecklistStatus.fromWire(item.status)
    val (statusColor, statusBg, icon) = when (status) {
        ChecklistStatus.DONE -> Triple(extended.statusOk, extended.statusOkBg, Icons.Filled.CheckCircle)
        ChecklistStatus.IN_PROGRESS -> Triple(MaterialTheme.colorScheme.primary, extended.accentSubtle, Icons.Filled.PlayCircle)
        ChecklistStatus.FAILED -> Triple(extended.statusErr, extended.statusErrBg, Icons.Filled.Error)
        ChecklistStatus.SKIPPED -> Triple(extended.statusWarn, extended.statusWarnBg, Icons.Outlined.RemoveCircleOutline)
        ChecklistStatus.PENDING -> Triple(MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceVariant, Icons.Outlined.RadioButtonUnchecked)
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (status == ChecklistStatus.IN_PROGRESS) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            } else {
                extended.hairlineBorder
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("checklist_item_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onCycle,
                modifier = Modifier.testTag("checklist_cycle_${item.id}")
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = stringResource(R.string.checklist_cycle_cd),
                    tint = statusColor,
                    modifier = Modifier.size(24.dp)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "#%02d".format(index),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = XvfMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StatusPill(
                        label = status.label.uppercase(),
                        dotColor = statusColor,
                        containerColor = statusBg
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        textDecoration = if (status == ChecklistStatus.DONE || status == ChecklistStatus.SKIPPED) {
                            TextDecoration.LineThrough
                        } else {
                            TextDecoration.None
                        }
                    ),
                    color = if (status == ChecklistStatus.DONE) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            }

            IconButton(
                onClick = onRunInChat,
                modifier = Modifier.testTag("checklist_run_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = stringResource(R.string.checklist_run_in_chat_cd),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("checklist_delete_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.checklist_delete_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
