package com.example.ui.screens.vault

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.ContractLifecycleStatus
import com.example.domain.model.ContractType
import com.example.domain.model.OverallRiskLevel

enum class VaultSortOrder(val label: String) {
    NEWEST("Newest First"),
    HIGHEST_RISK("Highest Risk"),
    MOST_RED_FLAGS("Most Red Flags"),
    ALPHABETICAL("Title (A-Z)")
}

@Composable
fun VaultSearchAndFilterBar(
    totalCount: Int,
    pinnedCount: Int,
    statusCounts: Map<ContractLifecycleStatus, Int>,
    availableTypes: List<ContractType>,
    searchQuery: String,
    pinnedOnly: Boolean,
    selectedRiskFilter: OverallRiskLevel?,
    selectedStatusFilter: ContractLifecycleStatus?,
    selectedTypeFilter: ContractType?,
    sortOrder: VaultSortOrder,
    onSearchQueryChange: (String) -> Unit,
    onTogglePinnedOnly: () -> Unit,
    onSelectRiskFilter: (OverallRiskLevel?) -> Unit,
    onSelectStatusFilter: (ContractLifecycleStatus?) -> Unit,
    onSelectTypeFilter: (ContractType?) -> Unit,
    onClearAllFilters: () -> Unit,
    onSelectSortOrder: (VaultSortOrder) -> Unit
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text(stringResource(R.string.vault_search_placeholder)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("vault_search_input")
            )

            Box {
                Surface(
                    onClick = { sortMenuExpanded = true },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.testTag("vault_sort_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Sort,
                            contentDescription = "Sort contracts",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Sort",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false }
                ) {
                    VaultSortOrder.entries.forEach { order ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (order == sortOrder) "• ${order.label}" else order.label,
                                    fontWeight = if (order == sortOrder) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                onSelectSortOrder(order)
                                sortMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "filter_all") {
                FilterChip(
                    selected = !pinnedOnly && selectedRiskFilter == null && selectedStatusFilter == null && selectedTypeFilter == null,
                    onClick = onClearAllFilters,
                    label = { Text("${stringResource(R.string.vault_filter_all)} ($totalCount)") },
                    modifier = Modifier.testTag("vault_filter_all")
                )
            }
            item(key = "filter_pinned") {
                FilterChip(
                    selected = pinnedOnly,
                    onClick = onTogglePinnedOnly,
                    label = { Text("${stringResource(R.string.vault_filter_pinned)} ($pinnedCount)") },
                    modifier = Modifier.testTag("vault_filter_pinned")
                )
            }
            items(ContractLifecycleStatus.entries, key = { "status_${it.name}" }) { st ->
                val count = statusCounts[st] ?: 0
                FilterChip(
                    selected = selectedStatusFilter == st,
                    onClick = { onSelectStatusFilter(if (selectedStatusFilter == st) null else st) },
                    label = { Text("${st.shortLabel} ($count)") },
                    modifier = Modifier.testTag("vault_filter_status_${st.name.lowercase()}")
                )
            }
            items(OverallRiskLevel.entries, key = { "risk_${it.name}" }) { level ->
                FilterChip(
                    selected = selectedRiskFilter == level,
                    onClick = { onSelectRiskFilter(if (selectedRiskFilter == level) null else level) },
                    label = {
                        Text(
                            when (level) {
                                OverallRiskLevel.HIGH -> stringResource(R.string.vault_filter_critical)
                                OverallRiskLevel.MODERATE -> stringResource(R.string.verdict_caution)
                                OverallRiskLevel.LOW -> stringResource(R.string.verdict_safe)
                            }
                        )
                    },
                    modifier = Modifier.testTag("vault_filter_risk_${level.name.lowercase()}")
                )
            }
            items(availableTypes, key = { "type_${it.name}" }) { type ->
                FilterChip(
                    selected = selectedTypeFilter == type,
                    onClick = { onSelectTypeFilter(if (selectedTypeFilter == type) null else type) },
                    label = { Text(type.displayName) },
                    modifier = Modifier.testTag("vault_filter_type_${type.name.lowercase()}")
                )
            }
        }
    }
}

@Composable
fun VaultEmptyContractsCard(
    onStartScan: () -> Unit = {}
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                text = "Your Vault is empty",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Import a PDF lease, snap a gym agreement, or paste freelance terms to spot hidden traps instantly — 100% private on-device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onStartScan,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("empty_vault_scan_button")
            ) {
                Icon(
                    imageVector = Icons.Default.DocumentScanner,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Scan Your First Contract", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun VaultFilteredEmptyCard(
    onClearFilters: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text("No matching contracts", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Try adjusting your search or clearing the active status/risk/type filters.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = onClearFilters,
                modifier = Modifier.testTag("vault_clear_filters_button")
            ) {
                Text("Clear Filters")
            }
        }
    }
}

@Composable
fun VaultRenameDialog(
    renameDraft: String,
    onDraftChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename Contract") },
        text = {
            OutlinedTextField(
                value = renameDraft,
                onValueChange = onDraftChange,
                label = { Text("Document Title") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_contract_input")
            )
        },
        confirmButton = {
            Button(
                enabled = renameDraft.trim().isNotEmpty(),
                onClick = onConfirm,
                modifier = Modifier.testTag("rename_contract_confirm_button")
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun VaultDisclaimerFooter() {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Default.Security,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.disclaimer_banner),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
