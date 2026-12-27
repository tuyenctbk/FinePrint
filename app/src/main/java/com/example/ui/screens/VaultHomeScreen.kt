package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.local.DeadlineReminder
import com.example.data.local.SavedContract
import com.example.domain.export.IcsCalendarExporter
import com.example.domain.model.AiPrivacySettings
import com.example.domain.model.ContractLifecycleStatus
import com.example.domain.model.ContractType
import com.example.domain.model.CustomPlaybookSnippet
import com.example.domain.model.OverallRiskLevel
import com.example.domain.vault.SignedCommitmentsEvaluator
import com.example.ui.components.LegalGlossaryDialog
import com.example.ui.screens.vault.CustomDeadlineDialog
import com.example.ui.screens.vault.HeroBannerCard
import com.example.ui.screens.vault.PlaybookTemplatesDialog
import com.example.ui.screens.vault.SignedCommitmentsSummaryCard
import com.example.ui.screens.vault.UpcomingDeadlinesBanner
import com.example.ui.screens.vault.VaultBrandHeader
import com.example.ui.screens.vault.VaultContractCard
import com.example.ui.screens.vault.VaultDisclaimerFooter
import com.example.ui.screens.vault.VaultEmptyContractsCard
import com.example.ui.screens.vault.VaultFilteredEmptyCard
import com.example.ui.screens.vault.VaultQuickActionsStrip
import com.example.ui.screens.vault.VaultRenameDialog
import com.example.ui.screens.vault.VaultSearchAndFilterBar
import com.example.ui.screens.vault.VaultSectionHeader
import com.example.ui.screens.vault.VaultSortOrder

@Composable
fun VaultHomeScreen(
    contracts: List<SavedContract>,
    reminders: List<DeadlineReminder>,
    settings: AiPrivacySettings,
    customSnippets: List<CustomPlaybookSnippet> = emptyList(),
    onOpenNewScan: (String) -> Unit,
    onOpenContract: (String) -> Unit,
    onOpenCompare: () -> Unit,
    onTogglePin: (SavedContract) -> Unit,
    onRenameContract: (SavedContract, String) -> Unit,
    onUpdateLifecycleStatus: (SavedContract, ContractLifecycleStatus) -> Unit,
    onSaveSnippet: (String, ContractType, String, String) -> Unit = { _, _, _, _ -> },
    onDeleteSnippet: (String) -> Unit = {},
    onScheduleCustomDeadline: (SavedContract?, String, String, Int) -> Unit = { _, _, _, _ -> },
    onDismissReminder: (String) -> Unit,
    onDeleteContract: (String) -> Unit,
    onOpenAiControls: () -> Unit,
    onShowToast: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var pinnedOnly by rememberSaveable { mutableStateOf(false) }
    var selectedRiskFilter by rememberSaveable { mutableStateOf<OverallRiskLevel?>(null) }
    var selectedStatusFilter by rememberSaveable { mutableStateOf<ContractLifecycleStatus?>(null) }
    var selectedTypeFilter by rememberSaveable { mutableStateOf<ContractType?>(null) }
    var sortOrder by rememberSaveable { mutableStateOf(VaultSortOrder.NEWEST) }
    var showPlaybooksDialog by remember { mutableStateOf(false) }
    var showGlossaryDialog by remember { mutableStateOf(false) }
    var showCustomDeadlineDialog by remember { mutableStateOf(false) }
    var renamingContract by remember { mutableStateOf<SavedContract?>(null) }
    var renameDraft by remember { mutableStateOf("") }

    val availableTypes = remember(contracts) {
        contracts.map { it.contractType }.distinct().sortedBy { it.displayName }
    }
    val pinnedCount = remember(contracts) { contracts.count { it.isPinned } }
    val statusCounts = remember(contracts) {
        ContractLifecycleStatus.entries.associateWith { st ->
            contracts.count { it.report.lifecycleStatus == st }
        }
    }
    val signedSummary = remember(contracts, reminders) {
        SignedCommitmentsEvaluator.evaluate(contracts, reminders)
    }

    val filteredContracts = remember(
        contracts,
        searchQuery,
        pinnedOnly,
        selectedRiskFilter,
        selectedStatusFilter,
        selectedTypeFilter,
        sortOrder
    ) {
        val q = searchQuery.trim().lowercase()
        val matched = contracts.filter { c ->
            val matchesQuery = q.isEmpty() ||
                c.title.lowercase().contains(q) ||
                c.contractType.displayName.lowercase().contains(q) ||
                c.report.plainEnglishSummary.lowercase().contains(q)
            val matchesPin = !pinnedOnly || c.isPinned
            val matchesRisk = selectedRiskFilter == null || c.report.overallRiskLevel == selectedRiskFilter
            val matchesStatus = selectedStatusFilter == null || c.report.lifecycleStatus == selectedStatusFilter
            val matchesType = selectedTypeFilter == null || c.contractType == selectedTypeFilter
            matchesQuery && matchesPin && matchesRisk && matchesStatus && matchesType
        }
        val secondaryComparator: Comparator<SavedContract> = when (sortOrder) {
            VaultSortOrder.NEWEST -> compareByDescending { it.updatedAtEpochMs }
            VaultSortOrder.HIGHEST_RISK -> compareByDescending<SavedContract> {
                when (it.report.overallRiskLevel) {
                    OverallRiskLevel.HIGH -> 3
                    OverallRiskLevel.MODERATE -> 2
                    OverallRiskLevel.LOW -> 1
                }
            }.thenByDescending { it.report.redFlagCount }
            VaultSortOrder.MOST_RED_FLAGS -> compareByDescending { it.report.redFlagCount }
            VaultSortOrder.ALPHABETICAL -> compareBy { it.title.lowercase() }
        }
        matched.sortedWith(compareByDescending<SavedContract> { it.isPinned }.then(secondaryComparator))
    }

    val hasActiveFilters = searchQuery.isNotBlank() ||
        pinnedOnly ||
        selectedRiskFilter != null ||
        selectedStatusFilter != null ||
        selectedTypeFilter != null

    fun clearAllFilters() {
        searchQuery = ""
        pinnedOnly = false
        selectedRiskFilter = null
        selectedStatusFilter = null
        selectedTypeFilter = null
    }

    if (showPlaybooksDialog) {
        PlaybookTemplatesDialog(
            customSnippets = customSnippets,
            onSaveSnippet = onSaveSnippet,
            onDeleteSnippet = onDeleteSnippet,
            onCopyClause = { clauseText ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("Playbook Clause", clauseText))
                onShowToast("Copied fair clause wording!")
            },
            onDismiss = { showPlaybooksDialog = false }
        )
    }

    if (showGlossaryDialog) {
        LegalGlossaryDialog(
            onCopyCounterExample = { counterText ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("Glossary Counter", counterText))
                onShowToast("Copied fair counter wording!")
            },
            onDismiss = { showGlossaryDialog = false }
        )
    }

    if (showCustomDeadlineDialog) {
        CustomDeadlineDialog(
            contracts = contracts,
            onConfirm = { linkedContract, label, noteValue, days ->
                onScheduleCustomDeadline(linkedContract, label, noteValue, days)
                showCustomDeadlineDialog = false
            },
            onDismiss = { showCustomDeadlineDialog = false }
        )
    }

    renamingContract?.let { target ->
        VaultRenameDialog(
            renameDraft = renameDraft,
            onDraftChange = { renameDraft = it },
            onConfirm = {
                onRenameContract(target, renameDraft)
                renamingContract = null
            },
            onDismiss = { renamingContract = null }
        )
    }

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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "header_brand") {
                VaultBrandHeader(
                    executionMode = settings.executionMode,
                    onOpenAiControls = onOpenAiControls
                )
            }

            item(key = "hero_banner_card") {
                HeroBannerCard(
                    redactPiiEnabled = settings.redactPiiBeforeCloud,
                    onStartScan = { onOpenNewScan("paste") }
                )
            }

            item(key = "quick_actions") {
                VaultQuickActionsStrip(onOpenNewScan = onOpenNewScan)
            }

            item(key = "upcoming_deadlines_banner") {
                UpcomingDeadlinesBanner(
                    reminders = reminders,
                    onOpenContract = onOpenContract,
                    onAddCustomDeadline = { showCustomDeadlineDialog = true },
                    onExportBatchIcs = {
                        IcsCalendarExporter.exportBatchToCacheAndShare(context, reminders)
                            .onSuccess {
                                onShowToast("Exported ${reminders.size} deadline(s) to .ics calendar.")
                            }
                            .onFailure { err ->
                                onShowToast(err.message ?: "Unable to export calendar file.")
                            }
                    },
                    onDismissReminder = onDismissReminder
                )
            }

            if (signedSummary.signedCount > 0) {
                item(key = "signed_commitments_summary") {
                    SignedCommitmentsSummaryCard(
                        summary = signedSummary,
                        isSignedFilterActive = selectedStatusFilter == ContractLifecycleStatus.SIGNED,
                        onToggleSignedFilter = {
                            selectedStatusFilter = if (selectedStatusFilter == ContractLifecycleStatus.SIGNED) {
                                null
                            } else {
                                ContractLifecycleStatus.SIGNED
                            }
                        }
                    )
                }
            }

            item(key = "vault_section_header") {
                VaultSectionHeader(
                    contractCount = contracts.size,
                    onOpenGlossary = { showGlossaryDialog = true },
                    onOpenPlaybooks = { showPlaybooksDialog = true },
                    onOpenCompare = onOpenCompare
                )
            }

            if (contracts.isNotEmpty()) {
                item(key = "vault_search_and_filters") {
                    VaultSearchAndFilterBar(
                        totalCount = contracts.size,
                        pinnedCount = pinnedCount,
                        statusCounts = statusCounts,
                        availableTypes = availableTypes,
                        searchQuery = searchQuery,
                        pinnedOnly = pinnedOnly,
                        selectedRiskFilter = selectedRiskFilter,
                        selectedStatusFilter = selectedStatusFilter,
                        selectedTypeFilter = selectedTypeFilter,
                        sortOrder = sortOrder,
                        onSearchQueryChange = { searchQuery = it },
                        onTogglePinnedOnly = { pinnedOnly = !pinnedOnly },
                        onSelectRiskFilter = { selectedRiskFilter = it },
                        onSelectStatusFilter = { selectedStatusFilter = it },
                        onSelectTypeFilter = { selectedTypeFilter = it },
                        onClearAllFilters = ::clearAllFilters,
                        onSelectSortOrder = { sortOrder = it }
                    )
                }
            }

            if (contracts.isEmpty()) {
                item(key = "empty_vault") {
                    VaultEmptyContractsCard(onStartScan = { onOpenNewScan("paste") })
                }
            } else if (filteredContracts.isEmpty() && hasActiveFilters) {
                item(key = "empty_filtered_vault") {
                    VaultFilteredEmptyCard(onClearFilters = ::clearAllFilters)
                }
            } else {
                items(filteredContracts, key = { it.id }) { contract ->
                    VaultContractCard(
                        contract = contract,
                        onOpen = { onOpenContract(contract.id) },
                        onTogglePin = { onTogglePin(contract) },
                        onRename = {
                            renameDraft = contract.title
                            renamingContract = contract
                        },
                        onUpdateLifecycleStatus = { status -> onUpdateLifecycleStatus(contract, status) },
                        onDelete = { onDeleteContract(contract.id) },
                        modifier = Modifier.animateItem()
                    )
                }
            }

            item(key = "disclaimer_footer") {
                VaultDisclaimerFooter()
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
