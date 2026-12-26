package com.example.ui

import android.content.Context
import com.example.data.ai.RedlineRefineResult
import com.example.data.local.DeadlineReminder
import com.example.data.local.SavedContract
import com.example.di.AppContainer
import com.example.domain.backup.EncryptedVaultBackup
import com.example.domain.engagement.AppEventType
import com.example.domain.engagement.SuggestionTriggerMoment
import com.example.domain.model.AiPrivacySettings
import com.example.domain.model.ClauseFinding
import com.example.domain.model.ClauseTriageStatus
import com.example.domain.model.ContractLifecycleStatus
import com.example.domain.model.ContractType
import com.example.domain.model.CustomPlaybookSnippet
import com.example.domain.model.CustomRedFlagRule
import com.example.domain.notifications.DeadlineNotificationScheduler
import com.example.domain.privacy.LocalPiiRedactor
import com.example.domain.redline.ClauseRedlineSuggestion
import com.example.domain.rules.DeterministicRulesEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

internal class ContractActionsDelegate(
    private val container: AppContainer,
    private val scope: CoroutineScope,
    private val contractsProvider: () -> List<SavedContract>,
    private val settingsProvider: () -> AiPrivacySettings,
    private val customRulesProvider: () -> List<CustomRedFlagRule>,
    private val postMessage: (String) -> Unit,
    private val onRecordDraftV2Event: suspend () -> Unit
) {
    private val _pendingUndoDeleteTitle = MutableStateFlow<String?>(null)
    val pendingUndoDeleteTitle: StateFlow<String?> = _pendingUndoDeleteTitle.asStateFlow()

    private val _qaLoadingContractId = MutableStateFlow<String?>(null)
    val qaLoadingContractId: StateFlow<String?> = _qaLoadingContractId.asStateFlow()

    private var lastDeletedContract: SavedContract? = null

    fun clearPendingUndoDelete() {
        _pendingUndoDeleteTitle.value = null
    }

    fun deleteContract(id: String) {
        scope.launch {
            val existing = container.vaultRepository.getContract(id)
                ?: contractsProvider().firstOrNull { it.id == id }
            if (existing != null) {
                lastDeletedContract = existing
                container.vaultRepository.deleteContract(id)
                _pendingUndoDeleteTitle.value = existing.title
            } else {
                container.vaultRepository.deleteContract(id)
                postMessage("Removed from local vault.")
            }
        }
    }

    fun restoreLastDeletedContract() {
        val toRestore = lastDeletedContract ?: return
        lastDeletedContract = null
        _pendingUndoDeleteTitle.value = null
        scope.launch {
            container.vaultRepository.saveContract(toRestore)
            postMessage("Restored \"${toRestore.title}\".")
        }
    }

    fun renameContract(contract: SavedContract, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) {
            postMessage("Contract title cannot be empty.")
            return
        }
        scope.launch {
            container.vaultRepository.renameContract(contract, clean)
            postMessage("Renamed contract.")
        }
    }

    fun toggleContractPin(contract: SavedContract) {
        val nowPinned = !contract.isPinned
        scope.launch {
            container.vaultRepository.togglePin(contract)
            postMessage(if (nowPinned) "Pinned to top of Vault." else "Unpinned from top.")
        }
    }

    suspend fun refineClauseRedline(
        contract: SavedContract,
        finding: ClauseFinding,
        baseline: ClauseRedlineSuggestion
    ): RedlineRefineResult {
        return container.clauseRedlineAiService.refineSuggestion(
            contract = contract,
            finding = finding,
            baseline = baseline,
            settings = settingsProvider()
        )
    }

    fun flagAiFinding(contract: SavedContract, findingId: String) {
        scope.launch {
            container.vaultRepository.flagFindingInContract(contract, findingId)
            postMessage("Thank you — output flagged for quality review.")
        }
    }

    fun updateFindingTriage(contract: SavedContract, findingId: String, status: ClauseTriageStatus) {
        scope.launch {
            container.vaultRepository.updateFindingTriage(contract, findingId, status)
        }
    }

    fun updateFindingNote(contract: SavedContract, findingId: String, note: String) {
        scope.launch {
            container.vaultRepository.updateFindingNote(contract, findingId, note)
            postMessage("Negotiation note saved.")
        }
    }

    fun updateContractLifecycleStatus(contract: SavedContract, status: ContractLifecycleStatus) {
        scope.launch {
            container.vaultRepository.updateLifecycleStatus(contract, status)
            postMessage("Marked as ${status.label}.")
        }
    }

    suspend fun createRevisedDraftV2(
        original: SavedContract,
        newTitle: String,
        revisedText: String
    ): String {
        val currentSettings = settingsProvider()
        val watchlist = currentSettings.customWatchlist
            .split(",", "\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val cleanText = revisedText.trim()
        val redactionCount = LocalPiiRedactor.redact(cleanText).items.size
        val analyzedReport = withContext(Dispatchers.Default) {
            DeterministicRulesEngine.analyze(
                rawText = cleanText,
                requestedType = original.contractType,
                userRole = original.userRole,
                sensitivity = currentSettings.defaultSensitivity,
                customWatchlist = watchlist,
                redactedCount = redactionCount,
                customRules = customRulesProvider()
            ).copy(lifecycleStatus = ContractLifecycleStatus.NEGOTIATING)
        }
        val newId = "doc_${UUID.randomUUID().toString().take(12)}"
        val now = System.currentTimeMillis()
        container.vaultRepository.saveContract(
            SavedContract(
                id = newId,
                title = newTitle.trim().ifBlank { "${original.title} (v2)" },
                rawText = cleanText,
                contractType = analyzedReport.detectedType,
                userRole = original.userRole,
                report = analyzedReport,
                isSampleDemo = false,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
                isPinned = original.isPinned
            )
        )
        postMessage("Saved \"${newTitle.trim()}\" to Vault.")
        scope.launch { onRecordDraftV2Event() }
        return newId
    }

    fun askContractQuestion(contract: SavedContract, question: String) {
        val clean = question.trim()
        if (clean.isEmpty() || _qaLoadingContractId.value != null) return
        scope.launch {
            _qaLoadingContractId.value = contract.id
            try {
                val answer = container.contractQaService.askQuestion(
                    contract = contract,
                    question = clean,
                    settings = settingsProvider()
                )
                container.qaHistoryStore.appendAnswer(contract.id, answer)
                container.engagementStore.recordEvent(
                    type = AppEventType.QA_ANSWER_RECEIVED,
                    source = "ask_tab",
                    metadata = mapOf("engine" to answer.engineUsedLabel)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                postMessage("Unable to answer question: ${e.localizedMessage ?: "unexpected error"}")
            } finally {
                _qaLoadingContractId.value = null
            }
        }
    }

    fun clearQaHistory(contractId: String) {
        scope.launch {
            container.qaHistoryStore.clearHistory(contractId)
            postMessage("Cleared Q&A thread.")
        }
    }

    fun scheduleDeadlineReminder(
        context: Context,
        contract: SavedContract?,
        label: String,
        valueText: String,
        daysFromNow: Int
    ) {
        scope.launch {
            val safeDays = daysFromNow.coerceIn(1, 1095)
            val triggerMs = System.currentTimeMillis() + (safeDays * 86_400_000L)
            val contractId = contract?.id ?: "general"
            val contractTitle = contract?.title ?: "General Reminder"
            val slug = label.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
            val suffix = if (contract == null) "_${UUID.randomUUID().toString().take(4)}" else ""
            val id = "${contractId}_$slug$suffix".take(64)
            val reminder = DeadlineReminder(
                id = id,
                contractId = contractId,
                contractTitle = contractTitle,
                label = label,
                valueText = valueText,
                triggerAtEpochMs = triggerMs
            )
            container.deadlineReminderStore.addOrUpdate(reminder)
            DeadlineNotificationScheduler.schedule(context.applicationContext, reminder)
            postMessage("Alert set for $safeDays day${if (safeDays == 1) "" else "s"} from now.")
        }
    }

    fun removeDeadlineReminder(context: Context, reminderId: String) {
        scope.launch {
            DeadlineNotificationScheduler.cancel(context.applicationContext, reminderId)
            container.deadlineReminderStore.remove(reminderId)
            postMessage("Deadline alert removed.")
        }
    }

    suspend fun exportEncryptedVaultBackup(passphrase: String): Result<String> =
        withContext(Dispatchers.Default) {
            val all = contractsProvider()
            runCatching {
                EncryptedVaultBackup.encryptContracts(all, passphrase)
            }.onSuccess {
                container.engagementStore.recordEvent(
                    type = AppEventType.BACKUP_EXPORTED,
                    source = "settings",
                    metadata = mapOf("contracts" to all.size.toString())
                )
            }
        }

    suspend fun importEncryptedVaultBackup(
        encryptedEnvelope: String,
        passphrase: String
    ): Result<Int> = withContext(Dispatchers.Default) {
        EncryptedVaultBackup.decryptContracts(encryptedEnvelope, passphrase).map { restored ->
            restored.forEach { contract ->
                container.vaultRepository.saveContract(contract)
            }
            restored.size
        }
    }

    fun saveCustomSnippet(
        title: String,
        contractType: ContractType,
        clauseText: String,
        note: String = ""
    ) {
        val cleanTitle = title.trim()
        val cleanClause = clauseText.trim()
        if (cleanTitle.isEmpty() || cleanClause.isEmpty()) {
            postMessage("Enter both a snippet title and clause wording.")
            return
        }
        scope.launch {
            container.customSnippetsStore.saveSnippet(
                CustomPlaybookSnippet(
                    id = "snip_${UUID.randomUUID().toString().take(8)}",
                    title = cleanTitle,
                    contractType = contractType,
                    clauseText = cleanClause,
                    note = note.trim()
                )
            )
            postMessage("Saved \"$cleanTitle\" to Playbook Snippets.")
        }
    }

    fun deleteCustomSnippet(snippetId: String) {
        scope.launch {
            container.customSnippetsStore.deleteSnippet(snippetId)
            postMessage("Removed saved snippet.")
        }
    }
}
