package com.example.ui.screens.analysis

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.glossary.LegalJargonGlossary
import com.example.domain.model.ClauseFinding
import com.example.domain.model.ClauseTriageStatus
import com.example.domain.model.FindingSeverity
import com.example.domain.model.UserRole
import com.example.domain.redline.ClauseRedlineEngine
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun ClauseFindingCard(
    finding: ClauseFinding,
    userRole: UserRole = UserRole.MEMBER_BUYER,
    onCopyPushback: () -> Unit,
    onRedline: () -> Unit,
    onAppendMissingToDraftV2: () -> Unit = {},
    onCopyMissingClause: (String) -> Unit = {},
    onShareCard: () -> Unit,
    onJumpToQuote: () -> Unit,
    onInspectGlossaryTerm: (String) -> Unit,
    onFlagFinding: () -> Unit,
    onUpdateTriage: (ClauseTriageStatus) -> Unit,
    onUpdateNote: (String) -> Unit
) {
    var expanded by remember(finding.id) { mutableStateOf(finding.severity == FindingSeverity.RED_FLAG) }
    var noteDraft by remember(finding.id, finding.userNote) { mutableStateOf(finding.userNote) }
    val missingSafeguard = remember(finding.id, finding.title, userRole) {
        if (finding.severity == FindingSeverity.MISSING_CLAUSE) {
            ClauseRedlineEngine.generateRedline(finding, userRole)
        } else null
    }

    val matchedGlossaryTerms = remember(finding.id, finding.title, finding.exactQuote, finding.plainEnglishExplanation) {
        LegalJargonGlossary.findMatchingTerms(
            finding.title,
            finding.exactQuote,
            finding.plainEnglishExplanation
        ).take(4)
    }

    val (triageBg, triageFg) = when (finding.triageStatus) {
        ClauseTriageStatus.OPEN -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        ClauseTriageStatus.NEGOTIATING -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        ClauseTriageStatus.RESOLVED -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        ClauseTriageStatus.ACCEPTED -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }

    val accentColor = when (finding.severity) {
        FindingSeverity.RED_FLAG -> MaterialTheme.colorScheme.error
        FindingSeverity.WATCH_OUT -> MaterialTheme.colorScheme.tertiary
        FindingSeverity.MISSING_CLAUSE -> MaterialTheme.colorScheme.secondary
        FindingSeverity.INFO_SAFE -> MaterialTheme.colorScheme.primary
    }
    val containerTint = when (finding.severity) {
        FindingSeverity.RED_FLAG -> MaterialTheme.colorScheme.errorContainer
        FindingSeverity.WATCH_OUT -> MaterialTheme.colorScheme.tertiaryContainer
        FindingSeverity.MISSING_CLAUSE -> MaterialTheme.colorScheme.secondaryContainer
        FindingSeverity.INFO_SAFE -> MaterialTheme.colorScheme.primaryContainer
    }
    val contentTint = when (finding.severity) {
        FindingSeverity.RED_FLAG -> MaterialTheme.colorScheme.onErrorContainer
        FindingSeverity.WATCH_OUT -> MaterialTheme.colorScheme.onTertiaryContainer
        FindingSeverity.MISSING_CLAUSE -> MaterialTheme.colorScheme.onSecondaryContainer
        FindingSeverity.INFO_SAFE -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("finding_card_${finding.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            Surface(shape = RoundedCornerShape(6.dp), color = containerTint) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Flag,
                                        contentDescription = null,
                                        tint = contentTint,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = finding.severity.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = contentTint
                                    )
                                }
                            }
                        }
                        item {
                            Surface(shape = RoundedCornerShape(6.dp), color = triageBg) {
                                Text(
                                    text = finding.triageStatus.shortLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = triageFg,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                        item {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = finding.source.badgeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = finding.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                val chevronRotation by animateFloatAsState(
                    targetValue = if (expanded) 180f else 0f,
                    animationSpec = tween(220),
                    label = "finding_chevron_rotation"
                )
                Icon(
                    imageVector = Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.rotate(chevronRotation)
                )
            }

            Text(
                text = finding.plainEnglishExplanation,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (missingSafeguard != null) {
                MissingSafeguardBuilderBox(
                    findingId = finding.id,
                    clauseWording = missingSafeguard.fairRewrite,
                    onAppendToDraftV2 = onAppendMissingToDraftV2,
                    onCopyClause = { onCopyMissingClause(missingSafeguard.fairRewrite) }
                )
            }

            if (matchedGlossaryTerms.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(matchedGlossaryTerms, key = { "${finding.id}_jargon_${it.id}" }) { term ->
                        Surface(
                            onClick = { onInspectGlossaryTerm(term.id) },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.testTag("jargon_chip_${finding.id}_${term.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.School,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = term.term,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(240)) + fadeIn(tween(220)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(150))
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (finding.whyItMatters.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Why it matters",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = finding.whyItMatters,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (finding.exactQuote.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Verified,
                                        contentDescription = null,
                                        tint = if (finding.quoteVerified) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (finding.quoteVerified) "Verbatim Quote · Verified in Document" else "Referenced Clause",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (finding.quoteVerified) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
                                    )
                                }
                                Text(
                                    text = "\"${finding.exactQuote}\"",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                TextButton(
                                    onClick = onJumpToQuote,
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("jump_highlight_${finding.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FindInPage,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Jump to Highlight", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    if (finding.suggestedPushback.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Polite pushback you can send",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = finding.suggestedPushback,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Negotiation Status",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(ClauseTriageStatus.entries, key = { "${finding.id}_${it.name}" }) { status ->
                                FilterChip(
                                    selected = finding.triageStatus == status,
                                    onClick = { onUpdateTriage(status) },
                                    label = { Text(status.shortLabel, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("triage_chip_${finding.id}_${status.name.lowercase()}")
                                )
                            }
                        }

                        OutlinedTextField(
                            value = noteDraft,
                            onValueChange = { noteDraft = it },
                            label = { Text("Personal note (e.g., landlord agreed to waive)") },
                            minLines = 1,
                            maxLines = 3,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("note_input_${finding.id}")
                        )
                        if (noteDraft.trim() != finding.userNote.trim()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                Button(
                                    onClick = { onUpdateNote(noteDraft) },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("save_note_${finding.id}")
                                ) {
                                    Text("Save Note", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LazyRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
                                TextButton(
                                    onClick = onRedline,
                                    modifier = Modifier.testTag("redline_finding_${finding.id}")
                                ) {
                                    Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Rewrite")
                                }
                            }
                            if (finding.suggestedPushback.isNotBlank()) {
                                item {
                                    TextButton(
                                        onClick = onCopyPushback,
                                        modifier = Modifier.testTag("copy_pushback_${finding.id}")
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Copy")
                                    }
                                }
                            }
                            item {
                                IconButton(
                                    onClick = onShareCard,
                                    modifier = Modifier.testTag("share_finding_${finding.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Share,
                                        contentDescription = stringResource(R.string.cd_share_red_flag),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }

                        TextButton(
                            onClick = onFlagFinding,
                            enabled = !finding.isFlaggedByUser,
                            modifier = Modifier.testTag("flag_output_${finding.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ReportProblem,
                                contentDescription = stringResource(R.string.cd_flag_ai_output),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (finding.isFlaggedByUser) "Flagged" else "Flag",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }
    }
}
