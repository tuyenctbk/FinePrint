package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ai.RedlineRefineResult
import com.example.data.local.SavedContract
import com.example.domain.engagement.AppEventType
import com.example.domain.engagement.SuggestionTriggerMoment
import com.example.domain.model.ClauseFinding
import com.example.domain.model.ClauseTriageStatus
import com.example.domain.model.ContractLifecycleStatus
import com.example.domain.model.ContractType
import com.example.domain.model.CustomPlaybookSnippet
import com.example.domain.model.ExecutionMode
import com.example.domain.model.ExtractedEntity
import com.example.domain.model.FindingSeverity
import com.example.domain.qa.ContractQaAnswer
import com.example.domain.redline.ClauseRedlineEngine
import com.example.domain.redline.ClauseRedlineSuggestion
import com.example.domain.redline.ContractRevisionEngine
import com.example.domain.share.RedFlagShareCardRenderer
import com.example.domain.share.RenderedShareCard
import com.example.ui.components.ReportAudioController
import com.example.ui.components.rememberReportAudioController
import com.example.ui.screens.analysis.AnalysisScreenOverlays
import com.example.ui.screens.analysis.AskContractTab
import com.example.ui.screens.analysis.ContractAnalysisTopBar
import com.example.ui.screens.analysis.DocumentViewerTab
import com.example.ui.screens.analysis.MoneyAndDatesTab
import com.example.ui.screens.analysis.NegotiateTab
import com.example.ui.screens.analysis.RedFlagsTab
import com.example.ui.screens.analysis.exportContractPdfAndShare
import com.example.ui.screens.analysis.exportDeadlineIcsAndShare
import com.example.ui.screens.analysis.sharePlainText
import com.example.ui.screens.vault.CustomDeadlineDialog
import kotlinx.coroutines.launch

@Composable
fun ContractAnalysisScreen(
    contract: SavedContract?,
    executionMode: ExecutionMode,
    redactPiiBeforeCloud: Boolean,
    customSnippets: List<CustomPlaybookSnippet> = emptyList(),
    qaMessages: List<ContractQaAnswer>,
    qaLoading: Boolean,
    onBack: () -> Unit,
    onRescanContract: (SavedContract) -> Unit,
    onCompareDraft: (SavedContract) -> Unit,
    onFlagFinding: (SavedContract, String) -> Unit,
    onUpdateTriage: (SavedContract, String, ClauseTriageStatus) -> Unit,
    onUpdateNote: (SavedContract, String, String) -> Unit,
    onUpdateLifecycleStatus: (SavedContract, ContractLifecycleStatus) -> Unit,
    onRefineRedline: suspend (SavedContract, ClauseFinding, ClauseRedlineSuggestion) -> RedlineRefineResult,
    onSaveSnippet: (String, ContractType, String, String) -> Unit = { _, _, _, _ -> },
    onDeleteSnippet: (String) -> Unit = {},
    onAskQuestion: (SavedContract, String) -> Unit,
    onClearQaHistory: (SavedContract) -> Unit,
    onCreateDraftV2: suspend (SavedContract, String, String) -> String,
    onDraftV2Created: (originalId: String, newDraftId: String, autoCompare: Boolean) -> Unit,
    onScheduleLocalAlert: (SavedContract, String, String, Int) -> Unit,
    onShowToast: (String) -> Unit,
    onTrackEvent: (AppEventType, String, Map<String, String>, SuggestionTriggerMoment?) -> Unit = { _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(
        stringResource(R.string.tab_red_flags),
        stringResource(R.string.tab_ask),
        stringResource(R.string.tab_dates_money),
        stringResource(R.string.tab_negotiate),
        stringResource(R.string.tab_document)
    )

    if (contract == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Contract not found", style = MaterialTheme.typography.titleMedium)
                Button(onClick = onBack) { Text("Back to Vault") }
            }
        }
        return
    }

    val scope = rememberCoroutineScope()
    val report = contract.report
    var selectedNegotiationIds by remember(contract.id, report.findings.size) {
        mutableStateOf(
            report.findings
                .filter { it.severity == FindingSeverity.RED_FLAG || it.severity == FindingSeverity.MISSING_CLAUSE }
                .take(3)
                .map { it.id }
                .toSet()
        )
    }

    var pendingJumpQuote by remember(contract.id) { mutableStateOf<String?>(null) }
    var pendingJumpSeverity by remember(contract.id) { mutableStateOf<FindingSeverity?>(null) }
    var jumpTriggerNonce by remember(contract.id) { mutableIntStateOf(0) }

    var shareDialogFinding by remember(contract.id) { mutableStateOf<ClauseFinding?>(null) }
    var renderedShareCard by remember(contract.id) { mutableStateOf<RenderedShareCard?>(null) }
    var isRenderingShareCard by remember(contract.id) { mutableStateOf(false) }
    var shareRenderError by remember(contract.id) { mutableStateOf<String?>(null) }

    val audioController = rememberReportAudioController()

    var redlineFinding by remember(contract.id) { mutableStateOf<ClauseFinding?>(null) }
    var redlineTemplateSuggestion by remember(contract.id) { mutableStateOf<ClauseRedlineSuggestion?>(null) }
    var redlineSuggestion by remember(contract.id) { mutableStateOf<ClauseRedlineSuggestion?>(null) }
    var isRefiningRedline by remember(contract.id) { mutableStateOf(false) }
    var redlineRefinedByLabel by remember(contract.id) { mutableStateOf<String?>(null) }
    var redlineRefineNotice by remember(contract.id) { mutableStateOf<String?>(null) }
    var showPlaybookDialog by remember(contract.id) { mutableStateOf(false) }
    var showGlossaryDialog by remember(contract.id) { mutableStateOf(false) }
    var glossaryTermId by remember(contract.id) { mutableStateOf<String?>(null) }
    var showReviseDraftDialog by remember(contract.id) { mutableStateOf(false) }
    var reviseInitialSelection by remember(contract.id) { mutableStateOf<Set<String>?>(null) }

    var showPdfExportDialog by remember(contract.id) { mutableStateOf(false) }
    var pdfRedactPii by remember(contract.id) { mutableStateOf(true) }
    var pdfIncludeNotes by remember(contract.id) { mutableStateOf(true) }
    var pdfIncludeFairRewrites by remember(contract.id) { mutableStateOf(true) }
    var isExportingPdf by remember(contract.id) { mutableStateOf(false) }

    var pendingAlertEntity by remember(contract.id) { mutableStateOf<ExtractedEntity?>(null) }
    var pendingAlertDays by remember(contract.id) { mutableIntStateOf(30) }
    var showCustomDeadlineDialog by remember(contract.id) { mutableStateOf(false) }
    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val entity = pendingAlertEntity
        pendingAlertEntity = null
        if (entity != null) {
            onScheduleLocalAlert(contract, entity.label, entity.value, pendingAlertDays)
            if (!granted) {
                onShowToast("Reminder saved to Vault banner (notifications denied in system settings).")
            }
        }
    }

    fun openShareCardPreview(finding: ClauseFinding) {
        shareDialogFinding = finding
        renderedShareCard = null
        shareRenderError = null
        isRenderingShareCard = true
        scope.launch {
            runCatching {
                RedFlagShareCardRenderer.renderToCache(context, contract.contractType, finding)
            }.onSuccess { card ->
                if (shareDialogFinding?.id == finding.id) {
                    renderedShareCard = card
                    isRenderingShareCard = false
                }
            }.onFailure { err ->
                if (shareDialogFinding?.id == finding.id) {
                    shareRenderError = err.message ?: "Unable to render PNG card."
                    isRenderingShareCard = false
                }
            }
        }
    }

    AnalysisScreenOverlays(
        context = context,
        contract = contract,
        executionMode = executionMode,
        redactPiiBeforeCloud = redactPiiBeforeCloud,
        customSnippets = customSnippets,
        shareDialogFinding = shareDialogFinding,
        isRenderingShareCard = isRenderingShareCard,
        renderedShareCard = renderedShareCard,
        shareRenderError = shareRenderError,
        onDismissShareCard = {
            shareDialogFinding = null
            renderedShareCard = null
            shareRenderError = null
            isRenderingShareCard = false
        },
        showPdfExportDialog = showPdfExportDialog,
        pdfRedactPii = pdfRedactPii,
        pdfIncludeNotes = pdfIncludeNotes,
        pdfIncludeFairRewrites = pdfIncludeFairRewrites,
        isExportingPdf = isExportingPdf,
        onTogglePdfRedactPii = { pdfRedactPii = it },
        onTogglePdfIncludeNotes = { pdfIncludeNotes = it },
        onTogglePdfIncludeFairRewrites = { pdfIncludeFairRewrites = it },
        onConfirmPdfExport = {
            isExportingPdf = true
            scope.launch {
                exportContractPdfAndShare(
                    context = context,
                    contract = contract,
                    redactPii = pdfRedactPii,
                    includeNotes = pdfIncludeNotes,
                    includeFairRewrites = pdfIncludeFairRewrites
                ).onSuccess { pages ->
                    isExportingPdf = false
                    showPdfExportDialog = false
                    onShowToast("Exported $pages-page PDF audit report.")
                    onTrackEvent(
                        AppEventType.PDF_REPORT_EXPORTED,
                        "analysis",
                        mapOf("pages" to pages.toString()),
                        SuggestionTriggerMoment.POST_PDF_EXPORT
                    )
                }.onFailure { err ->
                    isExportingPdf = false
                    onShowToast(err.message ?: "Failed to export PDF report.")
                }
            }
        },
        onDismissPdfExport = { showPdfExportDialog = false },
        redlineSuggestion = redlineSuggestion,
        isRefiningRedline = isRefiningRedline,
        redlineRefinedByLabel = redlineRefinedByLabel,
        redlineRefineNotice = redlineRefineNotice,
        onRefineWithAi = {
            val finding = redlineFinding ?: return@AnalysisScreenOverlays
            val baseline = redlineTemplateSuggestion ?: redlineSuggestion ?: return@AnalysisScreenOverlays
            isRefiningRedline = true
            redlineRefineNotice = null
            scope.launch {
                val res = onRefineRedline(contract, finding, baseline)
                isRefiningRedline = false
                redlineSuggestion = res.suggestion
                redlineRefinedByLabel = if (res.notice == null) res.engineLabel else null
                redlineRefineNotice = res.notice
            }
        },
        onResetToTemplate = {
            redlineSuggestion = redlineTemplateSuggestion
            redlineRefinedByLabel = null
            redlineRefineNotice = null
        },
        onDismissRedline = {
            redlineSuggestion = null
            redlineFinding = null
            redlineTemplateSuggestion = null
            isRefiningRedline = false
            redlineRefinedByLabel = null
            redlineRefineNotice = null
        },
        showPlaybookDialog = showPlaybookDialog,
        onSaveSnippet = onSaveSnippet,
        onDeleteSnippet = onDeleteSnippet,
        onDismissPlaybook = { showPlaybookDialog = false },
        showGlossaryDialog = showGlossaryDialog,
        glossaryTermId = glossaryTermId,
        onDismissGlossary = {
            showGlossaryDialog = false
            glossaryTermId = null
        },
        showReviseDraftDialog = showReviseDraftDialog,
        reviseInitialSelection = reviseInitialSelection,
        onCreateDraftV2 = onCreateDraftV2,
        onDraftV2Created = onDraftV2Created,
        onDismissReviseDraft = {
            showReviseDraftDialog = false
            reviseInitialSelection = null
        },
        pendingAlertEntity = pendingAlertEntity,
        onRequestNotificationPermission = { days ->
            pendingAlertDays = days
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
        onScheduleLocalAlert = onScheduleLocalAlert,
        onDismissAlertEntity = { pendingAlertEntity = null },
        onShowToast = onShowToast
    )

    if (showCustomDeadlineDialog) {
        CustomDeadlineDialog(
            contracts = listOf(contract),
            fixedContract = contract,
            onConfirm = { _, label, noteValue, days ->
                onScheduleLocalAlert(contract, label, noteValue, days)
                showCustomDeadlineDialog = false
            },
            onDismiss = { showCustomDeadlineDialog = false }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ContractAnalysisTopBar(
            contract = contract,
            onBack = onBack,
            onOpenReviseV2 = {
                reviseInitialSelection = null
                showReviseDraftDialog = true
            },
            onCompareDraft = { onCompareDraft(contract) },
            onOpenExportPdf = { showPdfExportDialog = true },
            onOpenGlossary = {
                glossaryTermId = null
                showGlossaryDialog = true
                onTrackEvent(AppEventType.PLAYBOOK_OR_GLOSSARY_USED, "glossary", emptyMap(), null)
            },
            onRescanContract = { onRescanContract(contract) }
        )

        Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = stringResource(R.string.disclaimer_banner),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        PrimaryScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 16.dp,
            containerColor = MaterialTheme.colorScheme.background
        ) {
            tabs.forEachIndexed { index, title ->
                val countBadge = when (index) {
                    0 -> " (${report.findings.size})"
                    1 -> if (qaMessages.isNotEmpty()) " (${qaMessages.size})" else ""
                    2 -> " (${report.entities.size})"
                    else -> ""
                }
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text("$title$countBadge", style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier.testTag("analysis_tab_$index")
                )
            }
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    val forward = targetState > initialState
                    (fadeIn(tween(220, easing = EaseOutCubic)) +
                        slideInHorizontally(tween(240, easing = EaseOutCubic)) { w -> if (forward) w / 12 else -w / 12 }) togetherWith
                        (fadeOut(tween(150)) +
                            slideOutHorizontally(tween(180)) { w -> if (forward) -w / 14 else w / 14 })
                },
                label = "analysis_tab_content"
            ) { activeTab ->
            when (activeTab) {
                0 -> RedFlagsTab(
                    contract = contract,
                    audioIsSpeaking = audioController.isSpeaking,
                    audioSpeed = audioController.speechRate,
                    onToggleAudio = {
                        if (audioController.isUnavailable) {
                            onShowToast("On-device text-to-speech isn't available on this device.")
                        } else {
                            audioController.toggleSpeak(ReportAudioController.buildReportSpeechScript(contract))
                        }
                    },
                    onCycleAudioSpeed = {
                        val speed = audioController.cycleSpeed()
                        onShowToast("Audio speed: ${speed}x")
                    },
                    onUpdateLifecycleStatus = { status -> onUpdateLifecycleStatus(contract, status) },
                    onRescan = { onRescanContract(contract) },
                    onCopyPushback = { msg ->
                        copyToClipboard(context, "Negotiation Pushback", msg)
                        onShowToast("Copied polite pushback sentence!")
                    },
                    onRedlineFinding = { finding ->
                        val generated = ClauseRedlineEngine.generateRedline(finding, contract.userRole)
                        redlineFinding = finding
                        redlineTemplateSuggestion = generated
                        redlineSuggestion = generated
                        redlineRefinedByLabel = null
                        redlineRefineNotice = null
                        isRefiningRedline = false
                        onTrackEvent(AppEventType.REDLINE_VIEWED, "red_flags", emptyMap(), null)
                    },
                    onAppendMissingToDraftV2 = { finding ->
                        scope.launch {
                            val preview = ContractRevisionEngine.buildRevisedDraft(
                                originalText = contract.rawText,
                                contractTitle = contract.title,
                                userRole = contract.userRole,
                                findingsToApply = listOf(finding)
                            )
                            val newId = onCreateDraftV2(contract, preview.suggestedTitle, preview.revisedText)
                            onShowToast("Appended safeguard into \"${preview.suggestedTitle}\".")
                            onDraftV2Created(contract.id, newId, true)
                        }
                    },
                    onCopyMissingClause = { clauseText ->
                        copyToClipboard(context, "Protective Safeguard Clause", clauseText)
                        onShowToast("Copied protective clause to clipboard!")
                    },
                    onShareCard = { finding -> openShareCardPreview(finding) },
                    onJumpToQuote = { finding ->
                        pendingJumpQuote = finding.exactQuote
                        pendingJumpSeverity = finding.severity
                        jumpTriggerNonce += 1
                        selectedTab = 4
                    },
                    onInspectGlossaryTerm = { termId ->
                        glossaryTermId = termId
                        showGlossaryDialog = true
                        onTrackEvent(AppEventType.PLAYBOOK_OR_GLOSSARY_USED, "glossary_chip", emptyMap(), null)
                    },
                    onFlagFinding = { findingId -> onFlagFinding(contract, findingId) },
                    onUpdateTriage = { findingId, status -> onUpdateTriage(contract, findingId, status) },
                    onUpdateNote = { findingId, note -> onUpdateNote(contract, findingId, note) }
                )

                1 -> AskContractTab(
                    contract = contract,
                    executionMode = executionMode,
                    messages = qaMessages,
                    isLoading = qaLoading,
                    onAskQuestion = { q -> onAskQuestion(contract, q) },
                    onClearHistory = { onClearQaHistory(contract) },
                    onJumpToQuote = { quote ->
                        pendingJumpQuote = quote
                        pendingJumpSeverity = FindingSeverity.WATCH_OUT
                        jumpTriggerNonce += 1
                        selectedTab = 4
                    }
                )

                2 -> MoneyAndDatesTab(
                    entities = report.entities,
                    onAddCalendarReminder = { entity ->
                        exportDeadlineIcsAndShare(context, contract.title, entity, onShowToast)
                    },
                    onScheduleLocalAlert = { entity -> pendingAlertEntity = entity },
                    onAddCustomDeadline = { showCustomDeadlineDialog = true }
                )

                3 -> NegotiateTab(
                    contract = contract,
                    selectedIds = selectedNegotiationIds,
                    customSnippets = customSnippets,
                    onToggleId = { id ->
                        selectedNegotiationIds = if (id in selectedNegotiationIds) selectedNegotiationIds - id else selectedNegotiationIds + id
                    },
                    onOpenPlaybook = {
                        showPlaybookDialog = true
                        onTrackEvent(AppEventType.PLAYBOOK_OR_GLOSSARY_USED, "playbook", emptyMap(), null)
                    },
                    onCreateDraftV2 = {
                        reviseInitialSelection = selectedNegotiationIds
                        showReviseDraftDialog = true
                    },
                    onCopyDraft = { draftText ->
                        copyToClipboard(context, "Negotiation Email", draftText)
                        onShowToast("Negotiation message copied!")
                        onTrackEvent(
                            AppEventType.NEGOTIATION_COPIED_OR_SHARED,
                            "negotiate_copy",
                            emptyMap(),
                            SuggestionTriggerMoment.POST_NEGOTIATE_SHARE
                        )
                    },
                    onShareDraft = { draftText ->
                        sharePlainText(context, "Questions on ${contract.title}", draftText)
                        onTrackEvent(
                            AppEventType.NEGOTIATION_COPIED_OR_SHARED,
                            "negotiate_share",
                            emptyMap(),
                            SuggestionTriggerMoment.POST_NEGOTIATE_SHARE
                        )
                    }
                )

                4 -> DocumentViewerTab(
                    contract = contract,
                    jumpQuote = pendingJumpQuote,
                    jumpSeverity = pendingJumpSeverity,
                    jumpTriggerNonce = jumpTriggerNonce,
                    onClearJumpHighlight = {
                        pendingJumpQuote = null
                        pendingJumpSeverity = null
                    },
                    onQuoteNotFound = { onShowToast("Quote not found verbatim — try toggling PII-Redacted View.") },
                    onCopyRedactedPrompt = { promptText ->
                        copyToClipboard(context, "FinePrint Redacted Prompt", promptText)
                        onShowToast("Copied redacted contract + expert prompt!")
                    },
                    onSafeExportMessage = onShowToast
                )
            }
            }
        }
    }
}
