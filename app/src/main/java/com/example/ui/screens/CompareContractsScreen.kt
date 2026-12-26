package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SavedContract
import com.example.domain.diff.ContractDiffEngine
import com.example.domain.diff.RedlineMemoExporter
import com.example.ui.screens.compare.ClauseDiffListTab
import com.example.ui.screens.compare.CompareEmptyState
import com.example.ui.screens.compare.DraftDropdownPicker
import com.example.ui.screens.compare.RedlineMemoPreviewDialog
import com.example.ui.screens.compare.TextDiffListTab

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompareContractsScreen(
    contracts: List<SavedContract>,
    initialBaselineId: String? = null,
    initialRevisedId: String? = null,
    onBack: () -> Unit,
    onOpenContract: (String) -> Unit,
    onShowToast: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showMemoDialog by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopAppBar(
            title = {
                Column {
                    Text("Compare Drafts", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Spot added, removed & resolved clauses offline",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("compare_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                }
            },
            actions = {
                if (contracts.size >= 2) {
                    IconButton(
                        onClick = { showMemoDialog = true },
                        modifier = Modifier.testTag("compare_export_memo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Export Redline Memo"
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            )
        )

        if (contracts.size < 2) {
            CompareEmptyState(onBack = onBack)
            return
        }

        var baselineId by rememberSaveable(contracts.map { it.id }, initialBaselineId) {
            mutableStateOf(
                initialBaselineId?.takeIf { id -> contracts.any { it.id == id } }
                    ?: contracts.first().id
            )
        }
        var revisedId by rememberSaveable(contracts.map { it.id }, initialRevisedId) {
            mutableStateOf(
                initialRevisedId?.takeIf { id -> id != baselineId && contracts.any { it.id == id } }
                    ?: contracts.firstOrNull { it.id != baselineId }?.id
                    ?: contracts.last().id
            )
        }

        val baseline = contracts.firstOrNull { it.id == baselineId } ?: contracts.first()
        val revised = contracts.firstOrNull { it.id == revisedId } ?: contracts.last()

        val comparison = remember(baseline.id, baseline.updatedAtEpochMs, revised.id, revised.updatedAtEpochMs) {
            ContractDiffEngine.compare(baseline, revised)
        }

        var selectedTab by rememberSaveable { mutableIntStateOf(0) }
        var showChangesOnly by rememberSaveable { mutableStateOf(true) }

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
            ) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DraftDropdownPicker(
                                label = "Draft A (Baseline)",
                                selected = baseline,
                                options = contracts,
                                testTag = "compare_pick_baseline",
                                onSelect = { baselineId = it.id }
                            )
                            DraftDropdownPicker(
                                label = "Draft B (Revised)",
                                selected = revised,
                                options = contracts,
                                testTag = "compare_pick_revised",
                                onSelect = { revisedId = it.id }
                            )
                        }
                        IconButton(
                            onClick = {
                                val temp = baselineId
                                baselineId = revisedId
                                revisedId = temp
                            },
                            modifier = Modifier.testTag("compare_swap_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.SwapVert,
                                contentDescription = "Swap Draft A and Draft B",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.background
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Clause Changes (${comparison.resolvedCount + comparison.newRiskCount + comparison.changedCount})") },
                        modifier = Modifier.testTag("compare_tab_clauses")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Text Diff (+${comparison.addedLinesCount}/-${comparison.removedLinesCount})") },
                        modifier = Modifier.testTag("compare_tab_text")
                    )
                }

                when (selectedTab) {
                    0 -> ClauseDiffListTab(
                        comparison = comparison,
                        onOpenContract = onOpenContract,
                        onOpenMemoDialog = { showMemoDialog = true }
                    )
                    1 -> TextDiffListTab(
                        lines = comparison.lineDiffs,
                        addedCount = comparison.addedLinesCount,
                        removedCount = comparison.removedLinesCount,
                        showChangesOnly = showChangesOnly,
                        onToggleChangesOnly = { showChangesOnly = it }
                    )
                }
            }
        }
        if (showMemoDialog) {
            RedlineMemoPreviewDialog(
                comparison = comparison,
                onCopyMemo = { memoText ->
                    copyToClipboard(context, "FinePrint Redline Memo", memoText)
                    onShowToast("Copied Redline Memo to clipboard!")
                    showMemoDialog = false
                },
                onShareMemo = { memoText ->
                    RedlineMemoExporter.shareMemoText(
                        context = context,
                        subject = "Redline Memo: ${revised.title} vs ${baseline.title}",
                        memoText = memoText
                    )
                    showMemoDialog = false
                },
                onDismiss = { showMemoDialog = false }
            )
        }
    }
}
