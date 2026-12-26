package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.ai.ByokConnectionResult
import com.example.data.ai.RedlineRefineResult
import com.example.data.local.DeadlineReminder
import com.example.data.local.SavedContract
import com.example.data.local.SuggestionUserResponse
import com.example.di.AppContainer
import com.example.domain.engagement.AppEngagementMetrics
import com.example.domain.engagement.AppEventRecord
import com.example.domain.engagement.AppEventType
import com.example.domain.engagement.AutoSuggestionEngine
import com.example.domain.engagement.SuggestionDecision
import com.example.domain.engagement.SuggestionTriggerMoment
import com.example.domain.engagement.SuggestionType
import com.example.domain.model.AiPrivacySettings
import com.example.domain.model.AppThemeMode
import com.example.domain.model.ByokConfig
import com.example.domain.model.ByokProviderPreset
import com.example.domain.model.ClauseFinding
import com.example.domain.model.ClauseTriageStatus
import com.example.domain.model.ContractLifecycleStatus
import com.example.domain.model.ContractReport
import com.example.domain.model.ContractType
import com.example.domain.model.CustomPlaybookSnippet
import com.example.domain.model.CustomRedFlagRule
import com.example.domain.model.ExecutionMode
import com.example.domain.model.FallbackPolicy
import com.example.domain.model.FindingSeverity
import com.example.domain.model.RiskSensitivity
import com.example.domain.model.UserRole
import com.example.domain.qa.ContractQaAnswer
import com.example.domain.redline.ClauseRedlineSuggestion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FinePrintViewModel(private val container: AppContainer) : ViewModel() {

    val contracts: StateFlow<List<SavedContract>> = container.vaultRepository.allContracts
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _settings = MutableStateFlow(AiPrivacySettings())
    val settings: StateFlow<AiPrivacySettings> = _settings.asStateFlow()

    private val _hasLoadedSettings = MutableStateFlow(false)
    val hasLoadedSettings: StateFlow<Boolean> = _hasLoadedSettings.asStateFlow()

    val customRules: StateFlow<List<CustomRedFlagRule>> = container.customRulesStore.rulesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    val customSnippets: StateFlow<List<CustomPlaybookSnippet>> = container.customSnippetsStore.snippetsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    val upcomingReminders: StateFlow<List<DeadlineReminder>> = container.deadlineReminderStore.remindersFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val qaConversations: StateFlow<Map<String, List<ContractQaAnswer>>> = container.qaHistoryStore.historyMapFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyMap()
        )

    val engagementMetrics: StateFlow<AppEngagementMetrics> = container.engagementStore.metricsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = AppEngagementMetrics()
        )

    val appEvents: StateFlow<List<AppEventRecord>> = container.engagementStore.eventsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _activeAutoSuggestion = MutableStateFlow<SuggestionDecision.Show?>(null)
    val activeAutoSuggestion: StateFlow<SuggestionDecision.Show?> = _activeAutoSuggestion.asStateFlow()

    private val _lastSuggestionSuppressionReason = MutableStateFlow<String?>(null)
    val lastSuggestionSuppressionReason: StateFlow<String?> = _lastSuggestionSuppressionReason.asStateFlow()

    private var sessionPopupShown = false
    private var hasVisitedNonVaultRouteInSession = false
    private var lastTrackedRoute: String? = null

    private val scanDelegate = ScanPipelineDelegate(
        container = container,
        scope = viewModelScope,
        settingsProvider = { settings.value },
        customRulesProvider = { customRules.value },
        postMessage = ::postMessage
    )

    private val settingsDelegate = SettingsManagementDelegate(
        container = container,
        scope = viewModelScope,
        settingsProvider = { settings.value },
        postMessage = ::postMessage
    )

    private val contractActionsDelegate = ContractActionsDelegate(
        container = container,
        scope = viewModelScope,
        contractsProvider = { contracts.value },
        settingsProvider = { settings.value },
        customRulesProvider = { customRules.value },
        postMessage = ::postMessage,
        onRecordDraftV2Event = {
            val updated = container.engagementStore.recordEvent(
                type = AppEventType.DRAFT_V2_CREATED,
                source = "revise_v2"
            )
            evaluateAutoSuggestionWithMetrics(updated, SuggestionTriggerMoment.POST_DRAFT_V2)
        }
    )

    val scanDraft: StateFlow<ScanDraftState> = scanDelegate.scanDraft
    val scanRunState: StateFlow<ScanRunState> = scanDelegate.scanRunState
    val preFlightGate: StateFlow<PreFlightGate> = scanDelegate.preFlightGate
    val byokTestRunning: StateFlow<Boolean> = settingsDelegate.byokTestRunning
    val byokTestResult: StateFlow<ByokConnectionResult?> = settingsDelegate.byokTestResult
    val pendingUndoDeleteTitle: StateFlow<String?> = contractActionsDelegate.pendingUndoDeleteTitle
    val qaLoadingContractId: StateFlow<String?> = contractActionsDelegate.qaLoadingContractId

    init {
        viewModelScope.launch {
            container.settingsDataStore.settingsFlow.collect { loaded ->
                _settings.value = loaded
                _hasLoadedSettings.value = true
            }
        }
        viewModelScope.launch {
            container.vaultRepository.seedDemoContractsIfEmpty()
        }
        viewModelScope.launch {
            val metrics = container.engagementStore.recordSessionStart()
            val decision = AutoSuggestionEngine.evaluate(
                metrics = metrics,
                moment = SuggestionTriggerMoment.APP_START,
                currentVersionCode = BuildConfig.VERSION_CODE,
                nowEpochMs = System.currentTimeMillis(),
                sessionPopupAlreadyShown = sessionPopupShown,
                hasActiveBlockingUi = true
            )
            if (decision is SuggestionDecision.Suppressed) {
                _lastSuggestionSuppressionReason.value = decision.reason
            }
        }
    }

    fun observeContract(id: String) = container.vaultRepository.observeContract(id)
    fun clearSnackbar() { _snackbarMessage.value = null }
    fun postMessage(msg: String) { _snackbarMessage.value = msg }

    // --- Scan Draft & Pipeline Delegation ---
    fun resetScanDraft(useDefaults: Boolean = true) = scanDelegate.resetScanDraft(useDefaults)
    fun loadContractForRescan(contract: SavedContract) = scanDelegate.loadContractForRescan(contract)
    fun updateDraftTitle(title: String) = scanDelegate.updateDraftTitle(title)
    fun updateDraftText(text: String) = scanDelegate.updateDraftText(text)
    fun updateDraftType(type: ContractType) = scanDelegate.updateDraftType(type)
    fun updateDraftRole(role: UserRole) = scanDelegate.updateDraftRole(role)
    fun updateDraftSensitivity(sensitivity: RiskSensitivity) = scanDelegate.updateDraftSensitivity(sensitivity)
    fun updateDraftExecutionMode(mode: ExecutionMode) = scanDelegate.updateDraftExecutionMode(mode)
    fun updateDraftRedactPii(enabled: Boolean) = scanDelegate.updateDraftRedactPii(enabled)
    fun importFromUri(uri: Uri, suggestedTitle: String? = null, appendToExistingDraft: Boolean = false) =
        scanDelegate.importFromUri(uri, suggestedTitle, appendToExistingDraft)
    fun addQueuedPage(uri: Uri) = scanDelegate.addQueuedPage(uri)
    fun addQueuedPages(uris: List<Uri>) = scanDelegate.addQueuedPages(uris)
    fun removeQueuedPage(uri: Uri) = scanDelegate.removeQueuedPage(uri)
    fun clearQueuedPages() = scanDelegate.clearQueuedPages()
    fun extractQueuedPages(appendToExistingDraft: Boolean = false) =
        scanDelegate.extractQueuedPages(appendToExistingDraft)
    fun importSharedPlainText(text: String) = scanDelegate.importSharedPlainText(text)
    fun initiateScan(forceMode: ExecutionMode? = null, bypassPreFlight: Boolean = false) =
        scanDelegate.initiateScan(forceMode, bypassPreFlight)
    fun approveCloudConsentAndProceed() = scanDelegate.approveCloudConsentAndProceed()
    fun dismissPreFlightGate() = scanDelegate.dismissPreFlightGate()
    fun runOfflineInsteadOfCloud() = scanDelegate.runOfflineInsteadOfCloud()
    fun acceptOfflineFallbackReport(report: ContractReport, notice: String) =
        scanDelegate.acceptOfflineFallbackReport(report, notice)
    fun consumeCompletedScan() = scanDelegate.consumeCompletedScan()
    fun buildExternalPromptForDraft(): String = scanDelegate.buildExternalPromptForDraft()

    // --- Vault Actions, Triage, Q&A, Deadlines & Backup Delegation ---
    fun clearPendingUndoDelete() = contractActionsDelegate.clearPendingUndoDelete()
    fun deleteContract(id: String) = contractActionsDelegate.deleteContract(id)
    fun restoreLastDeletedContract() = contractActionsDelegate.restoreLastDeletedContract()
    fun renameContract(contract: SavedContract, newTitle: String) =
        contractActionsDelegate.renameContract(contract, newTitle)
    fun toggleContractPin(contract: SavedContract) = contractActionsDelegate.toggleContractPin(contract)
    suspend fun refineClauseRedline(
        contract: SavedContract,
        finding: ClauseFinding,
        baseline: ClauseRedlineSuggestion
    ): RedlineRefineResult = contractActionsDelegate.refineClauseRedline(contract, finding, baseline)
    fun flagAiFinding(contract: SavedContract, findingId: String) =
        contractActionsDelegate.flagAiFinding(contract, findingId)
    fun updateFindingTriage(contract: SavedContract, findingId: String, status: ClauseTriageStatus) =
        contractActionsDelegate.updateFindingTriage(contract, findingId, status)
    fun updateFindingNote(contract: SavedContract, findingId: String, note: String) =
        contractActionsDelegate.updateFindingNote(contract, findingId, note)
    fun updateContractLifecycleStatus(contract: SavedContract, status: ContractLifecycleStatus) =
        contractActionsDelegate.updateContractLifecycleStatus(contract, status)
    suspend fun createRevisedDraftV2(
        original: SavedContract,
        newTitle: String,
        revisedText: String
    ): String = contractActionsDelegate.createRevisedDraftV2(original, newTitle, revisedText)
    fun askContractQuestion(contract: SavedContract, question: String) =
        contractActionsDelegate.askContractQuestion(contract, question)
    fun clearQaHistory(contractId: String) = contractActionsDelegate.clearQaHistory(contractId)
    fun scheduleDeadlineReminder(
        context: Context,
        contract: SavedContract,
        label: String,
        valueText: String,
        daysFromNow: Int
    ) = contractActionsDelegate.scheduleDeadlineReminder(context, contract, label, valueText, daysFromNow)
    fun scheduleCustomDeadline(
        context: Context,
        contract: SavedContract?,
        label: String,
        valueText: String,
        daysFromNow: Int
    ) = contractActionsDelegate.scheduleDeadlineReminder(context, contract, label, valueText, daysFromNow)
    fun removeDeadlineReminder(context: Context, reminderId: String) =
        contractActionsDelegate.removeDeadlineReminder(context, reminderId)
    suspend fun exportEncryptedVaultBackup(passphrase: String): Result<String> =
        contractActionsDelegate.exportEncryptedVaultBackup(passphrase)
    suspend fun importEncryptedVaultBackup(encryptedEnvelope: String, passphrase: String): Result<Int> =
        contractActionsDelegate.importEncryptedVaultBackup(encryptedEnvelope, passphrase)
    fun saveCustomSnippet(title: String, contractType: ContractType, clauseText: String, note: String = "") =
        contractActionsDelegate.saveCustomSnippet(title, contractType, clauseText, note)
    fun deleteCustomSnippet(snippetId: String) = contractActionsDelegate.deleteCustomSnippet(snippetId)

    // --- App Event Logging & Conservative Auto-Suggestion Timing ---
    fun trackScreenView(route: String?) {
        if (route.isNullOrBlank() || route == lastTrackedRoute) return
        val hadPreviousRoute = lastTrackedRoute != null
        lastTrackedRoute = route
        if (!route.startsWith(ROUTE_VAULT)) hasVisitedNonVaultRouteInSession = true
        viewModelScope.launch {
            val metrics = container.engagementStore.recordEvent(
                type = AppEventType.SCREEN_VIEWED,
                source = route.substringBefore("?").substringBefore("/")
            )
            if (route == ROUTE_VAULT && hadPreviousRoute && hasVisitedNonVaultRouteInSession) {
                evaluateAutoSuggestionWithMetrics(metrics, SuggestionTriggerMoment.RETURN_TO_VAULT_IDLE)
            }
        }
    }

    fun trackEvent(
        type: AppEventType,
        source: String = "",
        metadata: Map<String, String> = emptyMap(),
        evaluateMoment: SuggestionTriggerMoment? = null
    ) {
        viewModelScope.launch {
            val updated = container.engagementStore.recordEvent(type, source, metadata)
            if (evaluateMoment != null) evaluateAutoSuggestionWithMetrics(updated, evaluateMoment)
        }
    }

    fun evaluateAutoSuggestion(moment: SuggestionTriggerMoment, hasActiveBlockingUi: Boolean = false) {
        viewModelScope.launch {
            evaluateAutoSuggestionWithMetrics(
                metrics = engagementMetrics.value,
                moment = moment,
                hasActiveBlockingUi = hasActiveBlockingUi
            )
        }
    }

    private suspend fun evaluateAutoSuggestionWithMetrics(
        metrics: AppEngagementMetrics,
        moment: SuggestionTriggerMoment,
        hasActiveBlockingUi: Boolean = false
    ) {
        val currentSettings = settings.value
        val blocked = hasActiveBlockingUi ||
            !currentSettings.onboardingCompleted ||
            _activeAutoSuggestion.value != null ||
            scanRunState.value is ScanRunState.Running ||
            scanRunState.value is ScanRunState.NeedsFallbackDecision ||
            preFlightGate.value != PreFlightGate.None

        val now = System.currentTimeMillis()
        when (
            val decision = AutoSuggestionEngine.evaluate(
                metrics = metrics,
                moment = moment,
                currentVersionCode = BuildConfig.VERSION_CODE,
                nowEpochMs = now,
                sessionPopupAlreadyShown = sessionPopupShown,
                hasActiveBlockingUi = blocked
            )
        ) {
            is SuggestionDecision.Show -> {
                sessionPopupShown = true
                container.engagementStore.recordSuggestionShown(
                    type = decision.type,
                    moment = decision.moment,
                    reason = decision.reason,
                    nowEpochMs = now
                )
                _lastSuggestionSuppressionReason.value = null
                _activeAutoSuggestion.value = decision
            }
            is SuggestionDecision.Suppressed -> {
                _lastSuggestionSuppressionReason.value = decision.reason
            }
        }
    }

    fun respondToAutoSuggestion(response: SuggestionUserResponse) {
        val active = _activeAutoSuggestion.value ?: return
        _activeAutoSuggestion.value = null
        viewModelScope.launch {
            container.engagementStore.recordSuggestionResponse(active.type, response)
        }
    }

    fun trackManualSuggestionAction(type: SuggestionType) {
        viewModelScope.launch {
            container.engagementStore.recordSuggestionResponse(type, SuggestionUserResponse.ACCEPTED)
        }
    }

    fun reportAvailableUpdateVersion(versionCode: Int, versionName: String) {
        viewModelScope.launch {
            container.engagementStore.reportAvailableUpdate(versionCode, versionName)
            postMessage("Update check recorded v$versionName ($versionCode).")
        }
    }

    fun clearAppEventLog() {
        viewModelScope.launch {
            container.engagementStore.clearEventLog()
            postMessage("Cleared local event log.")
        }
    }

    fun resetSuggestionCooldowns() {
        sessionPopupShown = false
        _lastSuggestionSuppressionReason.value = null
        viewModelScope.launch {
            container.engagementStore.resetSuggestionCooldowns()
            postMessage("Reset suggestion cooldowns.")
        }
    }

    // --- AI, Privacy & Custom Rule Settings Delegation ---
    fun setExecutionMode(mode: ExecutionMode) = settingsDelegate.setExecutionMode(mode)
    fun setFallbackPolicy(policy: FallbackPolicy) = settingsDelegate.setFallbackPolicy(policy)
    fun setRedactPiiBeforeCloud(enabled: Boolean) = settingsDelegate.setRedactPiiBeforeCloud(enabled)
    fun setInspectBeforeCloudSend(enabled: Boolean) = settingsDelegate.setInspectBeforeCloudSend(enabled)
    fun resetCloudConsent() = settingsDelegate.resetCloudConsent()
    fun setBiometricLockEnabled(enabled: Boolean) = settingsDelegate.setBiometricLockEnabled(enabled)
    fun setBlockScreenshotsEnabled(enabled: Boolean) = settingsDelegate.setBlockScreenshotsEnabled(enabled)
    fun setDefaultRole(role: UserRole) = settingsDelegate.setDefaultRole(role)
    fun setDefaultSensitivity(sensitivity: RiskSensitivity) = settingsDelegate.setDefaultSensitivity(sensitivity)
    fun setOutputLanguage(language: String) = settingsDelegate.setOutputLanguage(language)
    fun setCustomWatchlist(watchlist: String) = settingsDelegate.setCustomWatchlist(watchlist)
    fun setThemeMode(mode: AppThemeMode) = settingsDelegate.setThemeMode(mode)
    fun completeOnboarding(selectedRole: UserRole) = settingsDelegate.completeOnboarding(selectedRole)
    fun replayOnboarding() = settingsDelegate.replayOnboarding()
    fun saveCustomRule(title: String, keywordsCsv: String, severity: FindingSeverity, suggestedPushback: String) =
        settingsDelegate.saveCustomRule(title, keywordsCsv, severity, suggestedPushback)
    fun toggleCustomRule(ruleId: String, enabled: Boolean) = settingsDelegate.toggleCustomRule(ruleId, enabled)
    fun deleteCustomRule(ruleId: String) = settingsDelegate.deleteCustomRule(ruleId)
    fun selectByokPreset(preset: ByokProviderPreset) = settingsDelegate.selectByokPreset(preset)
    fun updateByokConfig(transform: (ByokConfig) -> ByokConfig) = settingsDelegate.updateByokConfig(transform)
    fun testByokConnection() = settingsDelegate.testByokConnection()

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FinePrintViewModel(container) as T
        }
    }
}
