package com.example.ui.screens.analysis

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.SavedContract
import com.example.domain.export.IcsCalendarExporter
import com.example.domain.export.PdfAuditReportExporter
import com.example.domain.model.ClauseFinding
import com.example.domain.model.ContractType
import com.example.domain.model.CustomPlaybookSnippet
import com.example.domain.model.ExecutionMode
import com.example.domain.model.ExtractedEntity
import com.example.domain.redline.ClauseRedlineSuggestion
import com.example.domain.rules.PromptEscapeHatchBuilder
import com.example.domain.share.RedFlagShareCardRenderer
import com.example.domain.share.RenderedShareCard
import com.example.ui.components.LegalGlossaryDialog
import com.example.ui.screens.copyToClipboard
import com.example.ui.screens.vault.PlaybookTemplatesDialog

@Composable
internal fun AnalysisScreenOverlays(
    context: Context,
    contract: SavedContract,
    executionMode: ExecutionMode,
    redactPiiBeforeCloud: Boolean,
    customSnippets: List<CustomPlaybookSnippet>,
    shareDialogFinding: ClauseFinding?,
    isRenderingShareCard: Boolean,
    renderedShareCard: RenderedShareCard?,
    shareRenderError: String?,
    onDismissShareCard: () -> Unit,
    showPdfExportDialog: Boolean,
    pdfRedactPii: Boolean,
    pdfIncludeNotes: Boolean,
    pdfIncludeFairRewrites: Boolean,
    isExportingPdf: Boolean,
    onTogglePdfRedactPii: (Boolean) -> Unit,
    onTogglePdfIncludeNotes: (Boolean) -> Unit,
    onTogglePdfIncludeFairRewrites: (Boolean) -> Unit,
    onConfirmPdfExport: () -> Unit,
    onDismissPdfExport: () -> Unit,
    redlineSuggestion: ClauseRedlineSuggestion?,
    isRefiningRedline: Boolean,
    redlineRefinedByLabel: String?,
    redlineRefineNotice: String?,
    onRefineWithAi: () -> Unit,
    onResetToTemplate: () -> Unit,
    onDismissRedline: () -> Unit,
    showPlaybookDialog: Boolean,
    onSaveSnippet: (String, ContractType, String, String) -> Unit,
    onDeleteSnippet: (String) -> Unit,
    onDismissPlaybook: () -> Unit,
    showGlossaryDialog: Boolean,
    glossaryTermId: String?,
    onDismissGlossary: () -> Unit,
    showReviseDraftDialog: Boolean,
    reviseInitialSelection: Set<String>?,
    onCreateDraftV2: suspend (SavedContract, String, String) -> String,
    onDraftV2Created: (originalId: String, newDraftId: String, autoCompare: Boolean) -> Unit,
    onDismissReviseDraft: () -> Unit,
    pendingAlertEntity: ExtractedEntity?,
    onRequestNotificationPermission: (Int) -> Unit,
    onScheduleLocalAlert: (SavedContract, String, String, Int) -> Unit,
    onDismissAlertEntity: () -> Unit,
    onShowToast: (String) -> Unit
) {
    shareDialogFinding?.let { finding ->
        RedFlagShareCardDialog(
            finding = finding,
            isLoading = isRenderingShareCard,
            renderedCard = renderedShareCard,
            errorMessage = shareRenderError,
            onSharePng = { card -> RedFlagShareCardRenderer.launchShareImageIntent(context, card) },
            onShareTextOnly = {
                val cardText = PromptEscapeHatchBuilder.buildShareableRedFlagCardText(contract.contractType, finding)
                sharePlainText(context, "Red Flag Spotted by FinePrint", cardText)
            },
            onDismiss = onDismissShareCard
        )
    }

    if (showPdfExportDialog) {
        PdfExportOptionsDialog(
            redactPii = pdfRedactPii,
            includeNotes = pdfIncludeNotes,
            includeFairRewrites = pdfIncludeFairRewrites,
            isExporting = isExportingPdf,
            onToggleRedactPii = onTogglePdfRedactPii,
            onToggleIncludeNotes = onTogglePdfIncludeNotes,
            onToggleIncludeFairRewrites = onTogglePdfIncludeFairRewrites,
            onConfirmExport = onConfirmPdfExport,
            onDismiss = onDismissPdfExport
        )
    }

    redlineSuggestion?.let { suggestion ->
        val alreadySaved = customSnippets.any {
            it.clauseText.trim().equals(suggestion.fairRewrite.trim(), ignoreCase = true)
        }
        RedlineClauseDialog(
            suggestion = suggestion,
            executionMode = executionMode,
            redactPiiEnabled = redactPiiBeforeCloud,
            isRefiningWithAi = isRefiningRedline,
            refinedByLabel = redlineRefinedByLabel,
            refineNotice = redlineRefineNotice,
            isSavedAsSnippet = alreadySaved,
            onRefineWithAi = onRefineWithAi,
            onResetToTemplate = onResetToTemplate,
            onSaveAsSnippet = {
                onSaveSnippet(
                    suggestion.title,
                    contract.contractType,
                    suggestion.fairRewrite,
                    suggestion.rationale.take(120)
                )
            },
            onCopyFairRewrite = { rewrite ->
                copyToClipboard(context, "Fair Clause Rewrite", rewrite)
                onShowToast("Copied balanced clause rewrite!")
            },
            onShareRedline = { text ->
                sharePlainText(context, "Proposed Redline: ${suggestion.title}", text)
            },
            onDismiss = onDismissRedline
        )
    }

    if (showPlaybookDialog) {
        PlaybookTemplatesDialog(
            initialType = contract.contractType,
            customSnippets = customSnippets,
            onSaveSnippet = onSaveSnippet,
            onDeleteSnippet = onDeleteSnippet,
            onCopyClause = { clauseText ->
                copyToClipboard(context, "Playbook Clause", clauseText)
                onShowToast("Copied fair clause wording!")
            },
            onDismiss = onDismissPlaybook
        )
    }

    if (showGlossaryDialog) {
        LegalGlossaryDialog(
            initialTermId = glossaryTermId,
            onCopyCounterExample = { counterText ->
                copyToClipboard(context, "Glossary Counter", counterText)
                onShowToast("Copied fair counter wording!")
            },
            onDismiss = onDismissGlossary
        )
    }

    if (showReviseDraftDialog) {
        ReviseDraftDialog(
            contract = contract,
            initialFindingIds = reviseInitialSelection,
            customSnippets = customSnippets,
            onSaveDraftV2 = { newTitle, revisedText ->
                onCreateDraftV2(contract, newTitle, revisedText)
            },
            onCompleted = { newDraftId, autoCompare ->
                onDismissReviseDraft()
                onDraftV2Created(contract.id, newDraftId, autoCompare)
            },
            onShowMessage = onShowToast,
            onDismiss = onDismissReviseDraft
        )
    }

    pendingAlertEntity?.let { entity ->
        ScheduleDeadlineAlertDialog(
            entity = entity,
            onConfirmDays = { days ->
                val needsPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                if (needsPerm) {
                    onRequestNotificationPermission(days)
                } else {
                    onScheduleLocalAlert(contract, entity.label, entity.value, days)
                    onDismissAlertEntity()
                }
            },
            onDismiss = onDismissAlertEntity
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ContractAnalysisTopBar(
    contract: SavedContract,
    onBack: () -> Unit,
    onOpenReviseV2: () -> Unit,
    onCompareDraft: () -> Unit,
    onOpenExportPdf: () -> Unit,
    onOpenGlossary: () -> Unit,
    onRescanContract: () -> Unit
) {
    var topMenuExpanded by remember(contract.id) { mutableStateOf(false) }
    TopAppBar(
        title = {
            Column {
                Text(
                    text = contract.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${contract.contractType.displayName} · ${contract.userRole.displayName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.testTag("analysis_back_button")) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back)
                )
            }
        },
        actions = {
            IconButton(
                onClick = onOpenReviseV2,
                modifier = Modifier.testTag("analysis_revise_v2_button")
            ) {
                Icon(Icons.Default.EditNote, contentDescription = "Edit as Revised Draft v2")
            }
            IconButton(onClick = onCompareDraft, modifier = Modifier.testTag("analysis_compare_button")) {
                Icon(Icons.AutoMirrored.Filled.CompareArrows, contentDescription = "Compare with another draft")
            }
            IconButton(onClick = onOpenExportPdf, modifier = Modifier.testTag("analysis_export_pdf_button")) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = "Export PDF audit report")
            }
            Box {
                IconButton(
                    onClick = { topMenuExpanded = true },
                    modifier = Modifier.testTag("analysis_more_menu_button")
                ) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More tools")
                }
                DropdownMenu(
                    expanded = topMenuExpanded,
                    onDismissRequest = { topMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Legal Jargon Glossary") },
                        leadingIcon = { Icon(Icons.Default.School, contentDescription = null) },
                        onClick = {
                            topMenuExpanded = false
                            onOpenGlossary()
                        },
                        modifier = Modifier.testTag("analysis_glossary_button")
                    )
                    DropdownMenuItem(
                        text = { Text("Re-scan with AI Tier") },
                        leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                        onClick = {
                            topMenuExpanded = false
                            onRescanContract()
                        },
                        modifier = Modifier.testTag("analysis_rescan_button")
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
    )
}

internal suspend fun exportContractPdfAndShare(
    context: Context,
    contract: SavedContract,
    redactPii: Boolean,
    includeNotes: Boolean,
    includeFairRewrites: Boolean
): Result<Int> = runCatching {
    val exported = PdfAuditReportExporter.exportToCache(
        context = context,
        contract = contract,
        redactPii = redactPii,
        includeTriageNotes = includeNotes,
        includeFairRewrites = includeFairRewrites
    )
    PdfAuditReportExporter.launchSharePdfIntent(context, exported, contract.title)
    exported.pageCount
}

internal fun sharePlainText(context: Context, subject: String, body: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
    }
    context.startActivity(Intent.createChooser(intent, "Share via"))
}

internal fun exportDeadlineIcsAndShare(
    context: Context,
    contractTitle: String,
    entity: ExtractedEntity,
    onShowToast: (String) -> Unit
) {
    IcsCalendarExporter.exportToCacheAndShare(
        context = context,
        contractTitle = contractTitle,
        entity = entity
    ).onSuccess { fileName ->
        onShowToast("Exported $fileName calendar reminder.")
    }.onFailure { err ->
        onShowToast(err.message ?: "Unable to export .ics calendar file.")
    }
}
