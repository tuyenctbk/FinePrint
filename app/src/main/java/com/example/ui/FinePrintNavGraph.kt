package com.example.ui

import android.content.Context
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.data.local.DeadlineReminder
import com.example.data.local.SavedContract
import com.example.domain.engagement.AppEngagementMetrics
import com.example.domain.engagement.AppEventRecord
import com.example.domain.model.AiPrivacySettings
import com.example.domain.model.CustomPlaybookSnippet
import com.example.domain.model.CustomRedFlagRule
import com.example.domain.qa.ContractQaAnswer
import com.example.ui.screens.AiPrivacySettingsScreen
import com.example.ui.screens.CompareContractsScreen
import com.example.ui.screens.ContractAnalysisScreen
import com.example.ui.screens.ScanContractScreen
import com.example.ui.screens.VaultHomeScreen

const val ROUTE_VAULT = "vault"
const val ROUTE_SCAN = "scan"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_ANALYSIS = "analysis/{contractId}"
const val ROUTE_COMPARE = "compare?baselineId={baselineId}&revisedId={revisedId}"

@Composable
internal fun FinePrintNavGraph(
    navController: NavHostController,
    useListDetail: Boolean,
    viewModel: FinePrintViewModel,
    appContext: Context,
    contracts: List<SavedContract>,
    reminders: List<DeadlineReminder>,
    settings: AiPrivacySettings,
    customRules: List<CustomRedFlagRule>,
    customSnippets: List<CustomPlaybookSnippet>,
    scanDraft: ScanDraftState,
    scanRunState: ScanRunState,
    preFlightGate: PreFlightGate,
    qaConversations: Map<String, List<ContractQaAnswer>>,
    qaLoadingContractId: String?,
    engagementMetrics: AppEngagementMetrics,
    appEvents: List<AppEventRecord>,
    lastSuppressionReason: String?,
    selectedDetailContractId: String?,
    pendingScanActionHint: String?,
    onClearPendingScanActionHint: () -> Unit,
    onSetPendingScanActionHint: (String) -> Unit,
    onSelectDetailContractId: (String?) -> Unit,
    onNavigateTopLevel: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val byokTestRunning by viewModel.byokTestRunning.collectAsStateWithLifecycle()
    val byokTestResult by viewModel.byokTestResult.collectAsStateWithLifecycle()

    val topLevelRoutes = setOf(ROUTE_VAULT, ROUTE_SCAN, ROUTE_SETTINGS)
    NavHost(
        navController = navController,
        startDestination = ROUTE_VAULT,
        enterTransition = {
            if (initialState.destination.route in topLevelRoutes && targetState.destination.route in topLevelRoutes) {
                fadeIn(animationSpec = tween(200))
            } else {
                fadeIn(animationSpec = tween(240, easing = EaseOutCubic)) +
                    slideIntoContainer(
                        AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(260, easing = EaseOutCubic)
                    )
            }
        },
        exitTransition = {
            if (initialState.destination.route in topLevelRoutes && targetState.destination.route in topLevelRoutes) {
                fadeOut(animationSpec = tween(160))
            } else {
                fadeOut(animationSpec = tween(180)) +
                    slideOutOfContainer(
                        AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(220, easing = EaseOutCubic),
                        targetOffset = { it / 4 }
                    )
            }
        },
        popEnterTransition = {
            fadeIn(animationSpec = tween(220, easing = EaseOutCubic)) +
                slideIntoContainer(
                    AnimatedContentTransitionScope.SlideDirection.End,
                    animationSpec = tween(240, easing = EaseOutCubic),
                    initialOffset = { it / 4 }
                )
        },
        popExitTransition = {
            fadeOut(animationSpec = tween(180)) +
                slideOutOfContainer(
                    AnimatedContentTransitionScope.SlideDirection.End,
                    animationSpec = tween(220, easing = EaseOutCubic)
                )
        },
        modifier = modifier
    ) {
        composable(ROUTE_VAULT) {
            if (useListDetail) {
                val activeContract = contracts.find { it.id == selectedDetailContractId }
                    ?: contracts.firstOrNull()
                Row(modifier = Modifier.fillMaxSize()) {
                    VaultHomeScreen(
                        contracts = contracts,
                        reminders = reminders,
                        settings = settings,
                        customSnippets = customSnippets,
                        onOpenNewScan = { actionHint ->
                            viewModel.resetScanDraft()
                            onSetPendingScanActionHint(actionHint)
                            onNavigateTopLevel(ROUTE_SCAN)
                        },
                        onOpenContract = onSelectDetailContractId,
                        onOpenCompare = { navController.navigate("compare") },
                        onTogglePin = viewModel::toggleContractPin,
                        onRenameContract = viewModel::renameContract,
                        onUpdateLifecycleStatus = viewModel::updateContractLifecycleStatus,
                        onSaveSnippet = viewModel::saveCustomSnippet,
                        onDeleteSnippet = viewModel::deleteCustomSnippet,
                        onScheduleCustomDeadline = { linked, label, value, days ->
                            viewModel.scheduleCustomDeadline(appContext, linked, label, value, days)
                        },
                        onDismissReminder = { id -> viewModel.removeDeadlineReminder(appContext, id) },
                        onDeleteContract = { id ->
                            if (selectedDetailContractId == id) onSelectDetailContractId(null)
                            viewModel.deleteContract(id)
                        },
                        onOpenAiControls = { onNavigateTopLevel(ROUTE_SETTINGS) },
                        onShowToast = viewModel::postMessage,
                        modifier = Modifier.weight(0.42f)
                    )
                    VerticalDivider()
                    ContractAnalysisScreen(
                        contract = activeContract,
                        executionMode = settings.executionMode,
                        redactPiiBeforeCloud = settings.redactPiiBeforeCloud,
                        customSnippets = customSnippets,
                        qaMessages = activeContract?.let { qaConversations[it.id].orEmpty() }.orEmpty(),
                        qaLoading = activeContract != null && qaLoadingContractId == activeContract.id,
                        onBack = { onSelectDetailContractId(null) },
                        onRescanContract = { saved ->
                            viewModel.loadContractForRescan(saved)
                            onNavigateTopLevel(ROUTE_SCAN)
                        },
                        onCompareDraft = { saved ->
                            navController.navigate("compare?baselineId=${saved.id}")
                        },
                        onFlagFinding = viewModel::flagAiFinding,
                        onUpdateTriage = viewModel::updateFindingTriage,
                        onUpdateNote = viewModel::updateFindingNote,
                        onUpdateLifecycleStatus = viewModel::updateContractLifecycleStatus,
                        onRefineRedline = viewModel::refineClauseRedline,
                        onSaveSnippet = viewModel::saveCustomSnippet,
                        onDeleteSnippet = viewModel::deleteCustomSnippet,
                        onAskQuestion = viewModel::askContractQuestion,
                        onClearQaHistory = { saved -> viewModel.clearQaHistory(saved.id) },
                        onCreateDraftV2 = viewModel::createRevisedDraftV2,
                        onDraftV2Created = { originalId, newDraftId, autoCompare ->
                            onSelectDetailContractId(newDraftId)
                            if (autoCompare) {
                                navController.navigate("compare?baselineId=$originalId&revisedId=$newDraftId")
                            }
                        },
                        onScheduleLocalAlert = { saved, label, value, days ->
                            viewModel.scheduleDeadlineReminder(appContext, saved, label, value, days)
                        },
                        onShowToast = viewModel::postMessage,
                        onTrackEvent = viewModel::trackEvent,
                        modifier = Modifier.weight(0.58f)
                    )
                }
            } else {
                VaultHomeScreen(
                    contracts = contracts,
                    reminders = reminders,
                    settings = settings,
                    customSnippets = customSnippets,
                    onOpenNewScan = { actionHint ->
                        viewModel.resetScanDraft()
                        onSetPendingScanActionHint(actionHint)
                        onNavigateTopLevel(ROUTE_SCAN)
                    },
                    onOpenContract = { contractId -> navController.navigate("analysis/$contractId") },
                    onOpenCompare = { navController.navigate("compare") },
                    onTogglePin = viewModel::toggleContractPin,
                    onRenameContract = viewModel::renameContract,
                    onUpdateLifecycleStatus = viewModel::updateContractLifecycleStatus,
                    onSaveSnippet = viewModel::saveCustomSnippet,
                    onDeleteSnippet = viewModel::deleteCustomSnippet,
                    onScheduleCustomDeadline = { linked, label, value, days ->
                        viewModel.scheduleCustomDeadline(appContext, linked, label, value, days)
                    },
                    onDismissReminder = { id -> viewModel.removeDeadlineReminder(appContext, id) },
                    onDeleteContract = viewModel::deleteContract,
                    onOpenAiControls = { onNavigateTopLevel(ROUTE_SETTINGS) },
                    onShowToast = viewModel::postMessage
                )
            }
        }

        composable(ROUTE_SCAN) {
            ScanContractScreen(
                draft = scanDraft,
                settings = settings,
                runState = scanRunState,
                preFlightGate = preFlightGate,
                initialActionHint = pendingScanActionHint,
                onClearActionHint = onClearPendingScanActionHint,
                onTitleChange = viewModel::updateDraftTitle,
                onTextChange = viewModel::updateDraftText,
                onTypeChange = viewModel::updateDraftType,
                onRoleChange = viewModel::updateDraftRole,
                onModeOverride = viewModel::updateDraftExecutionMode,
                onRedactOverride = viewModel::updateDraftRedactPii,
                onImportUri = viewModel::importFromUri,
                onAddQueuedPage = viewModel::addQueuedPage,
                onAddQueuedPages = viewModel::addQueuedPages,
                onRemoveQueuedPage = viewModel::removeQueuedPage,
                onClearQueuedPages = viewModel::clearQueuedPages,
                onExtractQueuedPages = viewModel::extractQueuedPages,
                onStartScan = { mode -> viewModel.initiateScan(forceMode = mode) },
                onApproveConsent = viewModel::approveCloudConsentAndProceed,
                onConfirmInspectAndSend = { viewModel.initiateScan(bypassPreFlight = true) },
                onDismissPreFlight = viewModel::dismissPreFlightGate,
                onRunOfflineInstead = viewModel::runOfflineInsteadOfCloud,
                onAcceptOfflineFallback = { stage ->
                    viewModel.acceptOfflineFallbackReport(
                        report = stage.instantHeuristicReport,
                        notice = "${stage.failure.title}: Viewing instant offline deterministic audit."
                    )
                },
                onCopyExternalPrompt = viewModel::buildExternalPromptForDraft,
                onOpenAiSettings = { onNavigateTopLevel(ROUTE_SETTINGS) },
                onShowToast = viewModel::postMessage
            )
        }

        composable(ROUTE_SETTINGS) {
            AiPrivacySettingsScreen(
                settings = settings,
                customRules = customRules,
                byokTestRunning = byokTestRunning,
                byokTestResult = byokTestResult,
                onSelectMode = viewModel::setExecutionMode,
                onSelectFallbackPolicy = viewModel::setFallbackPolicy,
                onToggleRedactPii = viewModel::setRedactPiiBeforeCloud,
                onToggleInspectBeforeSend = viewModel::setInspectBeforeCloudSend,
                onToggleBiometricLock = viewModel::setBiometricLockEnabled,
                onToggleBlockScreenshots = viewModel::setBlockScreenshotsEnabled,
                onResetCloudConsent = viewModel::resetCloudConsent,
                onSelectThemeMode = viewModel::setThemeMode,
                onReplayOnboarding = viewModel::replayOnboarding,
                onSelectDefaultRole = viewModel::setDefaultRole,
                onSelectSensitivity = viewModel::setDefaultSensitivity,
                onSelectLanguage = viewModel::setOutputLanguage,
                onUpdateWatchlist = viewModel::setCustomWatchlist,
                onSaveCustomRule = viewModel::saveCustomRule,
                onToggleCustomRule = viewModel::toggleCustomRule,
                onDeleteCustomRule = viewModel::deleteCustomRule,
                onSelectByokPreset = viewModel::selectByokPreset,
                onUpdateByokConfig = viewModel::updateByokConfig,
                onTestByokConnection = viewModel::testByokConnection,
                onExportEncryptedBackup = viewModel::exportEncryptedVaultBackup,
                onImportEncryptedBackup = viewModel::importEncryptedVaultBackup,
                engagementMetrics = engagementMetrics,
                appEvents = appEvents,
                lastSuppressionReason = lastSuppressionReason,
                onManualSuggestionAction = viewModel::trackManualSuggestionAction,
                onClearEventLog = viewModel::clearAppEventLog,
                onResetCooldowns = viewModel::resetSuggestionCooldowns,
                onShowToast = viewModel::postMessage
            )
        }

        composable(
            route = ROUTE_ANALYSIS,
            arguments = listOf(navArgument("contractId") { type = NavType.StringType })
        ) { entry ->
            val contractId = entry.arguments?.getString("contractId").orEmpty()
            val contract by viewModel.observeContract(contractId).collectAsStateWithLifecycle(initialValue = null)
            ContractAnalysisScreen(
                contract = contract,
                executionMode = settings.executionMode,
                redactPiiBeforeCloud = settings.redactPiiBeforeCloud,
                customSnippets = customSnippets,
                qaMessages = qaConversations[contractId].orEmpty(),
                qaLoading = qaLoadingContractId == contractId,
                onBack = { navController.popBackStack() },
                onRescanContract = { saved ->
                    viewModel.loadContractForRescan(saved)
                    onNavigateTopLevel(ROUTE_SCAN)
                },
                onCompareDraft = { saved -> navController.navigate("compare?baselineId=${saved.id}") },
                onFlagFinding = viewModel::flagAiFinding,
                onUpdateTriage = viewModel::updateFindingTriage,
                onUpdateNote = viewModel::updateFindingNote,
                onUpdateLifecycleStatus = viewModel::updateContractLifecycleStatus,
                onRefineRedline = viewModel::refineClauseRedline,
                onSaveSnippet = viewModel::saveCustomSnippet,
                onDeleteSnippet = viewModel::deleteCustomSnippet,
                onAskQuestion = viewModel::askContractQuestion,
                onClearQaHistory = { saved -> viewModel.clearQaHistory(saved.id) },
                onCreateDraftV2 = viewModel::createRevisedDraftV2,
                onDraftV2Created = { originalId, newDraftId, autoCompare ->
                    if (autoCompare) {
                        navController.navigate("compare?baselineId=$originalId&revisedId=$newDraftId")
                    } else {
                        navController.navigate("analysis/$newDraftId") { launchSingleTop = true }
                    }
                },
                onScheduleLocalAlert = { saved, label, value, days ->
                    viewModel.scheduleDeadlineReminder(appContext, saved, label, value, days)
                },
                onShowToast = viewModel::postMessage,
                onTrackEvent = viewModel::trackEvent
            )
        }

        composable(
            route = ROUTE_COMPARE,
            arguments = listOf(
                navArgument("baselineId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("revisedId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { entry ->
            CompareContractsScreen(
                contracts = contracts,
                initialBaselineId = entry.arguments?.getString("baselineId"),
                initialRevisedId = entry.arguments?.getString("revisedId"),
                onBack = { navController.popBackStack() },
                onOpenContract = { contractId -> navController.navigate("analysis/$contractId") },
                onShowToast = viewModel::postMessage
            )
        }
    }
}
