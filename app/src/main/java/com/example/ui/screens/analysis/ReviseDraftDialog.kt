package com.example.ui.screens.analysis

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.SavedContract
import com.example.domain.model.ClauseTriageStatus
import com.example.domain.model.CustomPlaybookSnippet
import com.example.domain.model.FindingSeverity
import com.example.domain.redline.ContractRevisionEngine
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch

@Composable
fun ReviseDraftDialog(
    contract: SavedContract,
    initialFindingIds: Set<String>?,
    customSnippets: List<CustomPlaybookSnippet> = emptyList(),
    onSaveDraftV2: suspend (title: String, revisedText: String) -> String,
    onCompleted: (newDraftId: String, autoCompare: Boolean) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val rewritableFindings = remember(contract.id, contract.report.findings) {
        contract.report.findings.filter { it.severity != FindingSeverity.INFO_SAFE }
    }

    var selectedIds by remember(contract.id, initialFindingIds) {
        mutableStateOf(
            initialFindingIds ?: rewritableFindings
                .filter {
                    (it.severity == FindingSeverity.RED_FLAG || it.severity == FindingSeverity.MISSING_CLAUSE) &&
                        (it.triageStatus == ClauseTriageStatus.OPEN || it.triageStatus == ClauseTriageStatus.NEGOTIATING)
                }
                .map { it.id }
                .toSet()
        )
    }

    val initialPreview = remember(contract.id) {
        val chosen = rewritableFindings.filter { it.id in selectedIds }
        ContractRevisionEngine.buildRevisedDraft(
            originalText = contract.rawText,
            contractTitle = contract.title,
            userRole = contract.userRole,
            findingsToApply = chosen
        )
    }

    var draftTitle by remember(contract.id) { mutableStateOf(initialPreview.suggestedTitle) }
    var draftText by remember(contract.id) { mutableStateOf(initialPreview.revisedText) }
    var appliedCount by remember(contract.id) { mutableStateOf(initialPreview.totalAppliedCount) }
    var statusSummary by remember(contract.id) {
        mutableStateOf(formatPreviewSummary(initialPreview.appliedInlineCount, initialPreview.appendedAddendaCount))
    }
    var autoOpenCompare by remember(contract.id) { mutableStateOf(true) }
    var isSaving by remember(contract.id) { mutableStateOf(false) }
    var insertedSnippetIds by remember(contract.id) { mutableStateOf(emptySet<String>()) }
    val orderedSnippets = remember(customSnippets, contract.contractType) {
        customSnippets.sortedByDescending { it.contractType == contract.contractType }
    }

    fun rebuildFromSelection(ids: Set<String>) {
        val chosen = rewritableFindings.filter { it.id in ids }
        val preview = ContractRevisionEngine.buildRevisedDraft(
            originalText = contract.rawText,
            contractTitle = contract.title,
            userRole = contract.userRole,
            findingsToApply = chosen
        )
        draftText = preview.revisedText
        appliedCount = preview.totalAppliedCount
        statusSummary = formatPreviewSummary(preview.appliedInlineCount, preview.appendedAddendaCount)
    }

    val exportCleanLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            val exportBody = ContractRevisionEngine.buildCleanRevisedExportText(
                title = draftTitle.ifBlank { initialPreview.suggestedTitle },
                revisedBody = draftText,
                appliedRewritesCount = appliedCount
            )
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(exportBody.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                onShowMessage("Exported clean revised Draft v2 (.txt).")
            }.onFailure {
                onShowMessage("Unable to export clean Draft v2.")
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 760.dp)
                .testTag("revise_draft_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.EditNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Edit as Revised Draft (v2)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Clone, apply fair rewrites & diff against original",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = { if (!isSaving) onDismiss() }) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = draftTitle,
                        onValueChange = { draftTitle = it },
                        label = { Text("New Draft Title") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("revise_draft_title_input")
                    )

                    if (rewritableFindings.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoFixHigh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Apply Fair Clause Rewrites (${selectedIds.size} selected)",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(rewritableFindings, key = { it.id }) { finding ->
                                        val isChecked = finding.id in selectedIds
                                        FilterChip(
                                            selected = isChecked,
                                            onClick = {
                                                val updated = if (isChecked) {
                                                    selectedIds - finding.id
                                                } else {
                                                    selectedIds + finding.id
                                                }
                                                selectedIds = updated
                                                rebuildFromSelection(updated)
                                            },
                                            label = {
                                                Text(
                                                    text = finding.title,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        )
                                    }
                                }
                                Text(
                                    text = statusSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    if (orderedSnippets.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.BookmarkAdded,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Insert Saved Playbook Snippets",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(orderedSnippets, key = { it.id }) { snippet ->
                                        val isAdded = snippet.id in insertedSnippetIds
                                        val block = "\n\nADDED CLAUSE — ${snippet.title.uppercase()}:\n${snippet.clauseText}"
                                        FilterChip(
                                            selected = isAdded,
                                            onClick = {
                                                if (isAdded) {
                                                    insertedSnippetIds = insertedSnippetIds - snippet.id
                                                    draftText = draftText.replace(block, "")
                                                } else {
                                                    insertedSnippetIds = insertedSnippetIds + snippet.id
                                                    draftText = draftText.trimEnd() + block
                                                    appliedCount += 1
                                                }
                                            },
                                            label = {
                                                Text(
                                                    text = snippet.title,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            modifier = Modifier.testTag("revise_snippet_${snippet.id}")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { draftText = it },
                        label = { Text("Revised Contract Wording") },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        minLines = 7,
                        maxLines = 12,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("revise_draft_text_input")
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Auto-open Compare after saving", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = "Show Draft A (original) vs Draft B (v2) side-by-side",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = autoOpenCompare,
                                onCheckedChange = { autoOpenCompare = it },
                                modifier = Modifier.testTag("revise_auto_compare_switch")
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        enabled = draftText.trim().length >= 20 && !isSaving,
                        onClick = {
                            val cleanName = (draftTitle.ifBlank { initialPreview.suggestedTitle })
                                .replace(Regex("[^a-zA-Z0-9_-]+"), "_")
                                .take(36)
                            exportCleanLauncher.launch("${cleanName}_clean.txt")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("revise_export_clean_button")
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export .txt")
                    }

                    Button(
                        enabled = draftText.trim().length >= 20 && draftTitle.isNotBlank() && !isSaving,
                        onClick = {
                            isSaving = true
                            scope.launch {
                                runCatching {
                                    onSaveDraftV2(draftTitle.trim(), draftText.trim())
                                }.onSuccess { newId ->
                                    isSaving = false
                                    onCompleted(newId, autoOpenCompare)
                                }.onFailure { err ->
                                    isSaving = false
                                    onShowMessage(err.message ?: "Unable to save Draft v2.")
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1.25f)
                            .testTag("revise_save_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Saving...")
                        } else {
                            Icon(Icons.AutoMirrored.Filled.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (autoOpenCompare) "Save & Compare" else "Save Draft v2")
                        }
                    }
                }
            }
        }
    }
}

private fun formatPreviewSummary(inlineCount: Int, addendaCount: Int): String = when {
    inlineCount == 0 && addendaCount == 0 ->
        "Exact copy of original text — tap chips above to swap risky clauses with fair rewrites."
    inlineCount > 0 && addendaCount > 0 ->
        "Replaced $inlineCount risky clause(s) inline and appended $addendaCount protective addenda."
    inlineCount > 0 ->
        "Replaced $inlineCount risky clause(s) inline with balanced wording."
    else ->
        "Appended $addendaCount protective addenda at the end of the draft."
}
