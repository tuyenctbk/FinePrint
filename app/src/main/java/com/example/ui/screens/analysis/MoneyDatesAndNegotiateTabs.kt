package com.example.ui.screens.analysis

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SavedContract
import com.example.domain.model.CustomPlaybookSnippet
import com.example.domain.model.EntityKind
import com.example.domain.model.ExtractedEntity
import com.example.domain.rules.NegotiationTone
import com.example.domain.rules.PromptEscapeHatchBuilder

@Composable
fun MoneyAndDatesTab(
    entities: List<ExtractedEntity>,
    onAddCalendarReminder: (ExtractedEntity) -> Unit,
    onScheduleLocalAlert: (ExtractedEntity) -> Unit,
    onAddCustomDeadline: () -> Unit = {}
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "custom_deadline_header") {
            OutlinedButton(
                onClick = onAddCustomDeadline,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("analysis_add_custom_deadline_button")
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Custom Renewal / Notice Deadline")
            }
        }
        if (entities.isEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Text(
                        text = "No explicit dollar figures, percentages, or notice deadlines were detected.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(entities) { entity ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entity.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = entity.value,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = entity.kind.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (entity.contextSnippet.isNotBlank()) {
                            Text(
                                text = entity.contextSnippet,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (entity.kind == EntityKind.DEADLINE || entity.kind == EntityKind.NOTICE_WINDOW) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onScheduleLocalAlert(entity) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("set_local_alert_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.NotificationsActive,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Local Alert")
                                }
                                OutlinedButton(
                                    onClick = { onAddCalendarReminder(entity) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("add_calendar_reminder_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarMonth,
                                        contentDescription = stringResource(R.string.cd_add_calendar_reminder),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Export .ICS")
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
fun NegotiateTab(
    contract: SavedContract,
    selectedIds: Set<String>,
    customSnippets: List<CustomPlaybookSnippet> = emptyList(),
    onToggleId: (String) -> Unit,
    onOpenPlaybook: () -> Unit,
    onCreateDraftV2: () -> Unit,
    onCopyDraft: (String) -> Unit,
    onShareDraft: (String) -> Unit
) {
    var selectedTone by rememberSaveable(contract.id) { mutableStateOf(NegotiationTone.COLLABORATIVE) }
    var includeFairRewrites by rememberSaveable(contract.id) { mutableStateOf(false) }
    var insertedSnippetIds by rememberSaveable(contract.id) { mutableStateOf(emptySet<String>()) }
    val actionableFindings = remember(contract.report.findings) {
        contract.report.findings.filter { it.suggestedPushback.isNotBlank() }
    }
    val selectedFindings = remember(actionableFindings, selectedIds) {
        actionableFindings.filter { it.id in selectedIds }
    }
    val orderedSnippets = remember(customSnippets, contract.contractType) {
        customSnippets.sortedByDescending { it.contractType == contract.contractType }
    }
    val insertedSnippets = remember(orderedSnippets, insertedSnippetIds) {
        orderedSnippets.filter { it.id in insertedSnippetIds }
    }
    val draftText = remember(
        contract.title,
        contract.userRole,
        selectedFindings,
        selectedTone,
        includeFairRewrites,
        insertedSnippets
    ) {
        PromptEscapeHatchBuilder.buildNegotiationDraft(
            contractTitle = contract.title,
            userRole = contract.userRole,
            selectedFindings = selectedFindings,
            tone = selectedTone,
            includeFairRewrites = includeFairRewrites,
            insertedSnippets = insertedSnippets
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(text = "Select clauses to push back on", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "FinePrint drafts a calm, professional email you can send before signing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onOpenPlaybook,
                    modifier = Modifier.testTag("negotiate_open_playbook_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open ${contract.contractType.displayName} Playbook")
                }
            }
        }

        items(actionableFindings, key = { it.id }) { finding ->
            val checked = finding.id in selectedIds
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleId(finding.id) }
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(checked = checked, onCheckedChange = { onToggleId(finding.id) })
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = finding.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = finding.suggestedPushback,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (orderedSnippets.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.BookmarkAdded,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text("Insert Saved Playbook Snippets", style = MaterialTheme.typography.labelLarge)
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(orderedSnippets, key = { it.id }) { snippet ->
                                val active = snippet.id in insertedSnippetIds
                                FilterChip(
                                    selected = active,
                                    onClick = {
                                        insertedSnippetIds = if (active) {
                                            insertedSnippetIds - snippet.id
                                        } else {
                                            insertedSnippetIds + snippet.id
                                        }
                                    },
                                    label = { Text(snippet.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.testTag("negotiate_snippet_${snippet.id}")
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Ready-to-Send Message", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(NegotiationTone.entries, key = { it.name }) { tone ->
                            FilterChip(
                                selected = selectedTone == tone,
                                onClick = { selectedTone = tone },
                                label = { Text(tone.label) },
                                modifier = Modifier.testTag("negotiate_tone_${tone.name.lowercase()}")
                            )
                        }
                    }
                    Text(
                        text = "Tone: ${selectedTone.tagline}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Include Fair Rewrites", style = MaterialTheme.typography.labelLarge)
                            Text(
                                text = "Embed proposed replacement wording under each point",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = includeFairRewrites,
                            onCheckedChange = { includeFairRewrites = it },
                            modifier = Modifier.testTag("negotiate_include_rewrites_switch")
                        )
                    }
                    Text(
                        text = draftText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onCopyDraft(draftText) },
                            enabled = selectedFindings.isNotEmpty() || insertedSnippets.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("copy_negotiation_email_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy")
                        }
                        OutlinedButton(
                            onClick = { onShareDraft(draftText) },
                            enabled = selectedFindings.isNotEmpty() || insertedSnippets.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_negotiation_email_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share / Email")
                        }
                    }
                    OutlinedButton(
                        onClick = onCreateDraftV2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("negotiate_create_v2_button")
                    ) {
                        Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Create Draft v2 with Fair Rewrites")
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
