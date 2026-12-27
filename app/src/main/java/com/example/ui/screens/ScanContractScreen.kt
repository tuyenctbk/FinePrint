package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.domain.model.AiPrivacySettings
import com.example.domain.model.AnalysisStage
import com.example.domain.model.ContractType
import com.example.domain.model.ExecutionMode
import com.example.domain.model.UserRole
import com.example.ui.PreFlightGate
import com.example.ui.ScanDraftState
import com.example.ui.ScanRunState
import com.example.ui.screens.scan.CaptureSourceStrip
import com.example.ui.screens.scan.CloudConsentDialog
import com.example.ui.screens.scan.FallbackDecisionCard
import com.example.ui.screens.scan.LiveScanProgressCard
import com.example.ui.screens.scan.OcrLoadingBanner
import com.example.ui.screens.scan.OcrStatusBanner
import com.example.ui.screens.scan.QueuedPagesTray
import com.example.ui.screens.scan.RedactionPreviewDialog
import com.example.ui.screens.scan.ScanActionButtonsColumn
import com.example.ui.screens.scan.ScanDraftEditorCard
import com.example.ui.screens.scan.ScanPreFlightOptionsCard
import com.example.ui.screens.scan.StarterTemplatesStrip
import com.example.ui.screens.scan.hasClipboardTextReady
import com.example.ui.screens.scan.readClipboardPlainText
import java.io.File

@Composable
fun ScanContractScreen(
    draft: ScanDraftState,
    settings: AiPrivacySettings,
    runState: ScanRunState,
    preFlightGate: PreFlightGate,
    initialActionHint: String?,
    onClearActionHint: () -> Unit,
    onTitleChange: (String) -> Unit,
    onTextChange: (String) -> Unit,
    onTypeChange: (ContractType) -> Unit,
    onRoleChange: (UserRole) -> Unit,
    onModeOverride: (ExecutionMode) -> Unit,
    onRedactOverride: (Boolean) -> Unit,
    onImportUri: (Uri, String?, Boolean) -> Unit,
    onAddQueuedPage: (Uri) -> Unit,
    onAddQueuedPages: (List<Uri>) -> Unit,
    onRemoveQueuedPage: (Uri) -> Unit,
    onClearQueuedPages: () -> Unit,
    onExtractQueuedPages: (Boolean) -> Unit,
    onStartScan: (ExecutionMode?) -> Unit,
    onApproveConsent: () -> Unit,
    onConfirmInspectAndSend: () -> Unit,
    onDismissPreFlight: () -> Unit,
    onRunOfflineInstead: () -> Unit,
    onAcceptOfflineFallback: (AnalysisStage.FallbackDecisionRequired) -> Unit,
    onCopyExternalPrompt: () -> String,
    onOpenAiSettings: () -> Unit,
    onShowToast: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showPiiDiffDialog by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var appendModeOverride by remember { mutableStateOf<Boolean?>(null) }
    val hasExistingText = draft.rawText.isNotBlank()
    val appendToDraft = hasExistingText && (appendModeOverride ?: true)
    val lifecycleOwner = LocalLifecycleOwner.current
    var clipboardCheckTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                clipboardCheckTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val hasClipboardText = remember(draft.rawText, clipboardCheckTick) { hasClipboardTextReady(context) }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportUri(uri, resolveDisplayName(context, uri), appendToDraft)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isNotEmpty()) {
            if (uris.size == 1 && draft.queuedPageUris.isEmpty()) {
                onImportUri(uris.first(), "Photo Scan", appendToDraft)
            } else {
                onAddQueuedPages(uris)
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            onAddQueuedPage(uri)
        }
    }

    fun launchCameraCapture() {
        val dir = File(context.cacheDir, "scans").apply { mkdirs() }
        val file = File(dir, "scan_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pendingCameraUri = uri
        cameraLauncher.launch(uri)
    }

    LaunchedEffect(initialActionHint) {
        when (initialActionHint) {
            "pdf" -> {
                onClearActionHint()
                pdfPickerLauncher.launch(arrayOf("application/pdf", "text/plain", "image/*"))
            }
            "photo" -> {
                onClearActionHint()
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
            "camera" -> {
                onClearActionHint()
                launchCameraCapture()
            }
            else -> if (initialActionHint != null) onClearActionHint()
        }
    }

    val effectiveMode = draft.executionModeOverride ?: settings.executionMode
    val effectiveRedact = draft.redactPiiOverride ?: settings.redactPiiBeforeCloud
    val isScanning = runState is ScanRunState.Running

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "scan_header") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Scan Fine Print",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Capture a PDF, photo, or text. Offline rules run in <150ms; choose your exact AI & privacy tier below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item(key = "capture_strip") {
                CaptureSourceStrip(
                    enabled = !draft.isExtractingDocument && !isScanning,
                    hasExistingText = hasExistingText,
                    appendModeEnabled = appendToDraft,
                    onToggleAppendMode = { appendModeOverride = !appendToDraft },
                    onPickPdf = { pdfPickerLauncher.launch(arrayOf("application/pdf", "text/plain", "image/*")) },
                    onPickPhoto = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onLaunchCamera = { launchCameraCapture() }
                )
            }

            item(key = "starter_templates_strip") {
                StarterTemplatesStrip(
                    enabled = !draft.isExtractingDocument && !isScanning,
                    hasExistingText = draft.rawText.isNotBlank() || draft.title.isNotBlank(),
                    onSelectTemplate = { template ->
                        appendModeOverride = null
                        onTitleChange(template.title)
                        onTypeChange(template.contractType)
                        onRoleChange(template.userRole)
                        onTextChange(template.sampleText)
                        onShowToast("Loaded ${template.chipLabel} starter sample.")
                    },
                    onClearDraft = {
                        appendModeOverride = null
                        onTitleChange("")
                        onTextChange("")
                        onTypeChange(ContractType.AUTO_DETECT)
                    }
                )
            }

            if (draft.queuedPageUris.isNotEmpty()) {
                item(key = "queued_pages_tray") {
                    QueuedPagesTray(
                        queuedPageUris = draft.queuedPageUris,
                        isExtracting = draft.isExtractingDocument,
                        appendToDraft = appendToDraft,
                        onClearQueuedPages = onClearQueuedPages,
                        onRemoveQueuedPage = onRemoveQueuedPage,
                        onAddPageCamera = { launchCameraCapture() },
                        onExtractQueuedPages = { onExtractQueuedPages(appendToDraft) }
                    )
                }
            }

            if (draft.isExtractingDocument) {
                item(key = "ocr_loading") {
                    OcrLoadingBanner(progressLabel = draft.extractionProgressLabel)
                }
            }

            if (draft.extractionWarning != null || draft.extractionError != null) {
                item(key = "ocr_warning") {
                    OcrStatusBanner(
                        errorText = draft.extractionError,
                        warningText = draft.extractionWarning
                    )
                }
            }

            item(key = "contract_inputs") {
                ScanDraftEditorCard(
                    draft = draft,
                    hasClipboardText = hasClipboardText,
                    enabled = !draft.isExtractingDocument && !isScanning,
                    onTitleChange = onTitleChange,
                    onTextChange = onTextChange,
                    onPasteClipboard = {
                        val pasted = readClipboardPlainText(context)
                        if (pasted != null) {
                            onTextChange(pasted)
                            if (draft.title.isBlank()) {
                                val firstLine = pasted.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
                                if (firstLine.length in 4..48) {
                                    onTitleChange(firstLine)
                                }
                            }
                            onShowToast("Pasted ${pasted.length} characters from clipboard.")
                        } else {
                            onShowToast("Clipboard has no plain text to paste.")
                        }
                    }
                )
            }

            item(key = "preflight_controls") {
                ScanPreFlightOptionsCard(
                    draft = draft,
                    effectiveMode = effectiveMode,
                    effectiveRedact = effectiveRedact,
                    onRoleChange = onRoleChange,
                    onTypeChange = onTypeChange,
                    onModeOverride = onModeOverride,
                    onRedactOverride = onRedactOverride,
                    onOpenAiSettings = onOpenAiSettings,
                    onInspectPii = { showPiiDiffDialog = true }
                )
            }

            when (runState) {
                is ScanRunState.Running -> {
                    item(key = "live_progress") {
                        LiveScanProgressCard(stage = runState.stage)
                    }
                }
                is ScanRunState.NeedsFallbackDecision -> {
                    item(key = "fallback_decision") {
                        FallbackDecisionCard(
                            stage = runState.stage,
                            onKeepOffline = { onAcceptOfflineFallback(runState.stage) },
                            onRetry = { onStartScan(effectiveMode) },
                            onSwitchToCloud = { onStartScan(ExecutionMode.MANAGED_CLOUD) },
                            onSwitchToByok = { onStartScan(ExecutionMode.BYOK_CUSTOM) },
                            onOpenSettings = onOpenAiSettings,
                            onCopyPrompt = {
                                copyToClipboard(context, "FinePrint Audit Prompt", onCopyExternalPrompt())
                                onShowToast("Copied redacted text + expert prompt to clipboard!")
                            }
                        )
                    }
                }
                else -> Unit
            }

            item(key = "scan_action_buttons") {
                ScanActionButtonsColumn(
                    isScanning = isScanning,
                    isExtracting = draft.isExtractingDocument,
                    rawText = draft.rawText,
                    effectiveMode = effectiveMode,
                    onStartScan = { onStartScan(null) },
                    onCopyEscapeHatch = {
                        if (draft.rawText.isBlank()) {
                            onShowToast("Add contract text first to build the redacted prompt.")
                        } else {
                            copyToClipboard(context, "FinePrint Redacted Prompt", onCopyExternalPrompt())
                            onShowToast("Copied PII-redacted text + expert audit prompt!")
                        }
                    }
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showPiiDiffDialog) {
        RedactionPreviewDialog(
            redactionResult = draft.redactionPreview,
            confirmLabel = "Done",
            onConfirm = { showPiiDiffDialog = false },
            onDismiss = { showPiiDiffDialog = false }
        )
    }

    when (preFlightGate) {
        is PreFlightGate.CloudConsentRequired -> {
            CloudConsentDialog(
                gate = preFlightGate,
                onApproveConsent = onApproveConsent,
                onRunOfflineInstead = onRunOfflineInstead,
                onDismiss = onDismissPreFlight
            )
        }
        is PreFlightGate.InspectPayloadRequired -> {
            RedactionPreviewDialog(
                redactionResult = preFlightGate.redactionResult,
                title = "Inspect Payload Before Sending",
                subtitle = "Exact text going to ${preFlightGate.providerLabel}:",
                confirmLabel = "Send to AI",
                secondaryLabel = "Run Offline Instead",
                onConfirm = onConfirmInspectAndSend,
                onSecondary = onRunOfflineInstead,
                onDismiss = onDismissPreFlight
            )
        }
        PreFlightGate.None -> Unit
    }
}

private fun resolveDisplayName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}

fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java) ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}
