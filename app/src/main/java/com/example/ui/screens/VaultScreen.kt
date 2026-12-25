package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.ArtifactEntity
import com.example.data.local.EvidenceRecordEntity
import com.example.data.local.MemoryFactEntity
import com.example.ui.components.EvidenceDigestChip
import com.example.ui.components.FormattedAgentContent
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalChimeraColors
import com.example.ui.theme.XvfMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class VaultTab(val key: String) {
    EVIDENCE("evidence"),
    ARTIFACTS("artifacts"),
    MEMORY("memory")
}

@Composable
fun VaultScreen(
    evidence: List<EvidenceRecordEntity>,
    artifacts: List<ArtifactEntity>,
    memoryFacts: List<MemoryFactEntity>,
    onPullRemote: () -> Unit,
    onSaveArtifact: (String, String) -> Unit,
    onDeleteArtifact: (Long) -> Unit,
    onSaveMemory: (String, String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onClearEvidence: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTabKey by rememberSaveable { mutableStateOf(VaultTab.EVIDENCE.key) }
    val activeTab = remember(activeTabKey) {
        VaultTab.entries.firstOrNull { it.key == activeTabKey } ?: VaultTab.EVIDENCE
    }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showArtifactDialog by rememberSaveable { mutableStateOf(false) }
    var showMemoryDialog by rememberSaveable { mutableStateOf(false) }
    val extended = LocalChimeraColors.current

    val filteredEvidence = remember(evidence, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) evidence
        else evidence.filter {
            it.evidenceId.lowercase().contains(q) ||
                it.summary.lowercase().contains(q) ||
                it.payloadPreview.lowercase().contains(q)
        }
    }
    val filteredArtifacts = remember(artifacts, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) artifacts
        else artifacts.filter {
            it.name.lowercase().contains(q) || it.content.lowercase().contains(q)
        }
    }
    val filteredMemory = remember(memoryFacts, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) memoryFacts
        else memoryFacts.filter {
            it.factKey.lowercase().contains(q) ||
                it.factValue.lowercase().contains(q) ||
                it.provenance.lowercase().contains(q)
        }
    }

    if (showArtifactDialog) {
        NewArtifactDialog(
            onDismiss = { showArtifactDialog = false },
            onConfirm = { name, content ->
                showArtifactDialog = false
                onSaveArtifact(name, content)
            }
        )
    }

    if (showMemoryDialog) {
        NewMemoryDialog(
            onDismiss = { showMemoryDialog = false },
            onConfirm = { key, value ->
                showMemoryDialog = false
                onSaveMemory(key, value)
            }
        )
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.vault_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.vault_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onPullRemote,
                        modifier = Modifier.testTag("vault_sync_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Sync,
                            contentDescription = stringResource(R.string.chat_sync_cd),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    when (activeTab) {
                        VaultTab.EVIDENCE -> {
                            IconButton(
                                onClick = onClearEvidence,
                                modifier = Modifier.testTag("vault_clear_evidence")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Clear evidence records",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                        VaultTab.ARTIFACTS -> {
                            FilledTonalButton(
                                onClick = { showArtifactDialog = true },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = extended.accentSubtle,
                                    contentColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag("vault_add_artifact_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.vault_add_artifact))
                            }
                        }
                        VaultTab.MEMORY -> {
                            FilledTonalButton(
                                onClick = { showMemoryDialog = true },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = extended.accentSubtle,
                                    contentColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag("vault_add_memory_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.vault_add_memory))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Segmented Vault Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VaultSegmentPill(
                    label = "${stringResource(R.string.vault_tab_evidence)} (${evidence.size})",
                    selected = activeTab == VaultTab.EVIDENCE,
                    onClick = { activeTabKey = VaultTab.EVIDENCE.key },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("vault_tab_evidence")
                )
                VaultSegmentPill(
                    label = "${stringResource(R.string.vault_tab_artifacts)} (${artifacts.size})",
                    selected = activeTab == VaultTab.ARTIFACTS,
                    onClick = { activeTabKey = VaultTab.ARTIFACTS.key },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("vault_tab_artifacts")
                )
                VaultSegmentPill(
                    label = "${stringResource(R.string.vault_tab_memory)} (${memoryFacts.size})",
                    selected = activeTab == VaultTab.MEMORY,
                    onClick = { activeTabKey = VaultTab.MEMORY.key },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("vault_tab_memory")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.vault_search_placeholder)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = extended.hairlineBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_search_input")
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(extended.hairlineBorder)
        )

        when (activeTab) {
            VaultTab.EVIDENCE -> {
                if (filteredEvidence.isEmpty()) {
                    VaultEmptyState(
                        icon = Icons.Outlined.VerifiedUser,
                        title = stringResource(R.string.vault_empty_evidence_title),
                        subtitle = stringResource(R.string.vault_empty_evidence_subtitle),
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .testTag("vault_evidence_list")
                    ) {
                        items(filteredEvidence, key = { it.evidenceId }) { record ->
                            EvidenceCard(record = record)
                        }
                    }
                }
            }

            VaultTab.ARTIFACTS -> {
                if (filteredArtifacts.isEmpty()) {
                    VaultEmptyState(
                        icon = Icons.Outlined.Article,
                        title = stringResource(R.string.vault_empty_artifacts_title),
                        subtitle = stringResource(R.string.vault_empty_artifacts_subtitle),
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .testTag("vault_artifacts_list")
                    ) {
                        items(filteredArtifacts, key = { it.id }) { artifact ->
                            ArtifactCard(
                                artifact = artifact,
                                onDelete = { onDeleteArtifact(artifact.id) }
                            )
                        }
                    }
                }
            }

            VaultTab.MEMORY -> {
                if (filteredMemory.isEmpty()) {
                    VaultEmptyState(
                        icon = Icons.Outlined.Memory,
                        title = stringResource(R.string.vault_empty_memory_title),
                        subtitle = stringResource(R.string.vault_empty_memory_subtitle),
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .testTag("vault_memory_list")
                    ) {
                        items(filteredMemory, key = { it.id }) { fact ->
                            MemoryFactCard(
                                fact = fact,
                                onDelete = { onDeleteMemory(fact.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultSegmentPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalChimeraColors.current
    Surface(
        color = if (selected) extended.accentSubtle else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else extended.hairlineBorder
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(vertical = 11.dp, horizontal = 6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EvidenceCard(record: EvidenceRecordEntity) {
    var expanded by rememberSaveable(record.evidenceId) { mutableStateOf(false) }
    val extended = LocalChimeraColors.current
    val timeLabel = remember(record.createdAtMs) {
        SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date(record.createdAtMs))
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, extended.hairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                EvidenceDigestChip(evidenceId = record.evidenceId)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${record.category.uppercase()} · $timeLabel",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = XvfMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = record.summary,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            AnimatedVisibility(visible = expanded && record.payloadPreview.isNotBlank()) {
                Surface(
                    color = extended.codeSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, extended.hairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                ) {
                    Text(
                        text = record.payloadPreview,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = XvfMonoFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtifactCard(
    artifact: ArtifactEntity,
    onDelete: () -> Unit
) {
    var expanded by rememberSaveable(artifact.id) { mutableStateOf(false) }
    val extended = LocalChimeraColors.current
    val clipboard = LocalClipboardManager.current

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, extended.hairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Article,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = artifact.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = XvfMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { clipboard.setText(AnnotatedString(artifact.content)) }) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = "Copy artifact",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete artifact",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (artifact.evidenceId.isNotBlank()) {
                EvidenceDigestChip(evidenceId = artifact.evidenceId)
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (expanded) {
                FormattedAgentContent(
                    text = artifact.content,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text(
                    text = artifact.content,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MemoryFactCard(
    fact: MemoryFactEntity,
    onDelete: () -> Unit
) {
    val extended = LocalChimeraColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            1.dp,
            if (fact.quarantined) extended.statusWarn.copy(alpha = 0.6f) else extended.hairlineBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = fact.factKey,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = XvfMonoFontFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                    StatusPill(
                        label = if (fact.quarantined) "QUARANTINED" else fact.provenance.uppercase(),
                        dotColor = if (fact.quarantined) extended.statusWarn else extended.statusOk,
                        containerColor = if (fact.quarantined) extended.statusWarnBg else extended.statusOkBg
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = fact.factValue,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete memory fact",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun VaultEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .widthIn(max = 420.dp)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
            modifier = Modifier.size(44.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun NewArtifactDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var content by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Create Markdown Artifact", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Filename (e.g. audit_notes.md)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Markdown content") },
                    minLines = 4,
                    maxLines = 8,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, content) },
                enabled = content.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun NewMemoryDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var key by rememberSaveable { mutableStateOf("") }
    var value by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Store Verified Fact", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("Key (e.g. target_arch)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text("Verified value") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(key, value) },
                enabled = key.isNotBlank() && value.isNotBlank()
            ) {
                Text("Store")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
