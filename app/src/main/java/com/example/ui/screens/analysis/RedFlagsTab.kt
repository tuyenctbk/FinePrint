package com.example.ui.screens.analysis

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.SavedContract
import com.example.domain.model.ClauseFinding
import com.example.domain.model.ClauseTriageStatus
import com.example.domain.model.ContractLifecycleStatus

@Composable
fun RedFlagsTab(
    contract: SavedContract,
    audioIsSpeaking: Boolean,
    audioSpeed: Float,
    onToggleAudio: () -> Unit,
    onCycleAudioSpeed: () -> Unit,
    onUpdateLifecycleStatus: (ContractLifecycleStatus) -> Unit,
    onRescan: () -> Unit,
    onCopyPushback: (String) -> Unit,
    onRedlineFinding: (ClauseFinding) -> Unit,
    onAppendMissingToDraftV2: (ClauseFinding) -> Unit = {},
    onCopyMissingClause: (String) -> Unit = {},
    onShareCard: (ClauseFinding) -> Unit,
    onJumpToQuote: (ClauseFinding) -> Unit,
    onInspectGlossaryTerm: (String) -> Unit,
    onFlagFinding: (String) -> Unit,
    onUpdateTriage: (String, ClauseTriageStatus) -> Unit,
    onUpdateNote: (String, String) -> Unit
) {
    val report = contract.report
    var triageFilter by rememberSaveable(contract.id) { mutableStateOf<ClauseTriageStatus?>(null) }
    val visibleFindings = remember(report.findings, triageFilter) {
        if (triageFilter == null) report.findings
        else report.findings.filter { it.triageStatus == triageFilter }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "summary_header") {
            RiskSummaryHeaderCard(
                contract = contract,
                audioIsSpeaking = audioIsSpeaking,
                audioSpeed = audioSpeed,
                onToggleAudio = onToggleAudio,
                onCycleAudioSpeed = onCycleAudioSpeed,
                onUpdateLifecycleStatus = onUpdateLifecycleStatus,
                onRescan = onRescan
            )
        }

        if (report.findings.isNotEmpty()) {
            item(key = "triage_filter_row") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(key = "triage_all") {
                        FilterChip(
                            selected = triageFilter == null,
                            onClick = { triageFilter = null },
                            label = { Text("All (${report.findings.size})") },
                            modifier = Modifier.testTag("triage_filter_all")
                        )
                    }
                    items(ClauseTriageStatus.entries, key = { "triage_${it.name}" }) { status ->
                        val count = when (status) {
                            ClauseTriageStatus.OPEN -> report.openCount
                            ClauseTriageStatus.NEGOTIATING -> report.negotiatingCount
                            ClauseTriageStatus.RESOLVED -> report.resolvedCount
                            ClauseTriageStatus.ACCEPTED -> report.acceptedCount
                        }
                        FilterChip(
                            selected = triageFilter == status,
                            onClick = { triageFilter = if (triageFilter == status) null else status },
                            label = { Text("${status.shortLabel} ($count)") },
                            modifier = Modifier.testTag("triage_filter_${status.name.lowercase()}")
                        )
                    }
                }
            }
        }

        if (report.fallbackNotice != null) {
            item(key = "fallback_banner") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = report.fallbackNotice,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }
        }

        if (report.findings.isEmpty()) {
            item(key = "no_flags") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "No major trap patterns were flagged in this scan. You can re-scan with Thorough sensitivity or Gemini AI for deeper clause review.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        } else if (visibleFindings.isEmpty()) {
            item(key = "no_triage_matches") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "No findings marked ${triageFilter?.label ?: ""}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = { triageFilter = null }) { Text("Show All") }
                    }
                }
            }
        } else {
            items(visibleFindings, key = { it.id }) { finding ->
                ClauseFindingCard(
                    finding = finding,
                    userRole = contract.userRole,
                    onCopyPushback = { onCopyPushback(finding.suggestedPushback) },
                    onRedline = { onRedlineFinding(finding) },
                    onAppendMissingToDraftV2 = { onAppendMissingToDraftV2(finding) },
                    onCopyMissingClause = onCopyMissingClause,
                    onShareCard = { onShareCard(finding) },
                    onJumpToQuote = { onJumpToQuote(finding) },
                    onInspectGlossaryTerm = onInspectGlossaryTerm,
                    onFlagFinding = { onFlagFinding(finding.id) },
                    onUpdateTriage = { status -> onUpdateTriage(finding.id, status) },
                    onUpdateNote = { note -> onUpdateNote(finding.id, note) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
