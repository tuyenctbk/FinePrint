package com.example.ui.screens.vault

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SavedContract
import com.example.domain.model.ContractLifecycleStatus
import com.example.domain.model.OverallRiskLevel
import com.example.domain.readiness.ReadinessVerdict
import com.example.domain.readiness.SignReadinessEvaluator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VaultContractCard(
    contract: SavedContract,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onRename: () -> Unit,
    onUpdateLifecycleStatus: (ContractLifecycleStatus) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val report = contract.report
    val readiness = remember(report.findings) { SignReadinessEvaluator.evaluate(report) }
    var statusMenuOpen by remember { mutableStateOf(false) }

    val (readinessBg, readinessFg) = when (readiness.verdict) {
        ReadinessVerdict.DO_NOT_SIGN ->
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        ReadinessVerdict.CAUTION ->
            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        ReadinessVerdict.READY_TO_SIGN ->
            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    }

    val riskContainer = when (report.overallRiskLevel) {
        OverallRiskLevel.HIGH -> MaterialTheme.colorScheme.errorContainer
        OverallRiskLevel.MODERATE -> MaterialTheme.colorScheme.tertiaryContainer
        OverallRiskLevel.LOW -> MaterialTheme.colorScheme.secondaryContainer
    }
    val riskContent = when (report.overallRiskLevel) {
        OverallRiskLevel.HIGH -> MaterialTheme.colorScheme.onErrorContainer
        OverallRiskLevel.MODERATE -> MaterialTheme.colorScheme.onTertiaryContainer
        OverallRiskLevel.LOW -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    val accentStripe = when (report.overallRiskLevel) {
        OverallRiskLevel.HIGH -> MaterialTheme.colorScheme.error
        OverallRiskLevel.MODERATE -> MaterialTheme.colorScheme.tertiary
        OverallRiskLevel.LOW -> MaterialTheme.colorScheme.secondary
    }
    val pinTint by animateColorAsState(
        targetValue = if (contract.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(220),
        label = "pin_tint"
    )

    val (statusBg, statusFg) = lifecycleColors(report.lifecycleStatus)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("vault_contract_card_${contract.id}")
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        color = accentStripe,
                        topLeft = Offset.Zero,
                        size = Size(width = 4.dp.toPx(), height = size.height)
                    )
                }
                .padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = riskContainer
                            ) {
                                Text(
                                    text = report.overallRiskLevel.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = riskContent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        item {
                            Box {
                                Surface(
                                    onClick = { statusMenuOpen = true },
                                    shape = RoundedCornerShape(6.dp),
                                    color = statusBg,
                                    modifier = Modifier.testTag("contract_status_chip_${contract.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = report.lifecycleStatus.shortLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = statusFg
                                        )
                                        Icon(
                                            imageVector = Icons.Default.ExpandMore,
                                            contentDescription = "Change contract status",
                                            tint = statusFg,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = statusMenuOpen,
                                    onDismissRequest = { statusMenuOpen = false }
                                ) {
                                    ContractLifecycleStatus.entries.forEach { st ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = if (st == report.lifecycleStatus) "• ${st.label}" else st.label,
                                                    fontWeight = if (st == report.lifecycleStatus) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            onClick = {
                                                statusMenuOpen = false
                                                onUpdateLifecycleStatus(st)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        item {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = readinessBg,
                                modifier = Modifier.testTag("vault_readiness_${contract.id}")
                            ) {
                                Text(
                                    text = "${readiness.verdict.shortBadge} · ${readiness.score}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = readinessFg,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (contract.isPinned) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "PINNED",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = contract.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${contract.contractType.displayName} · Role: ${contract.userRole.displayName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onTogglePin,
                        modifier = Modifier.testTag("pin_contract_${contract.id}")
                    ) {
                        Icon(
                            imageVector = if (contract.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            contentDescription = if (contract.isPinned) "Unpin ${contract.title}" else "Pin ${contract.title}",
                            tint = pinTint,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onRename,
                        modifier = Modifier.testTag("rename_contract_${contract.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Rename ${contract.title}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_contract_${contract.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_contract),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MetricPill(
                    icon = Icons.Default.Flag,
                    label = "${report.redFlagCount} Red Flags",
                    tint = MaterialTheme.colorScheme.error
                )
                MetricPill(
                    icon = Icons.Default.WarningAmber,
                    label = "${report.watchOutCount} Watch-Outs",
                    tint = MaterialTheme.colorScheme.tertiary
                )
                if (report.missingCount > 0) {
                    Text(
                        text = "${report.missingCount} Missing",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = report.engineUsedLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = formatTimestamp(contract.updatedAtEpochMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun lifecycleColors(status: ContractLifecycleStatus) = when (status) {
    ContractLifecycleStatus.DRAFT ->
        MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    ContractLifecycleStatus.NEGOTIATING ->
        MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
    ContractLifecycleStatus.SIGNED ->
        MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    ContractLifecycleStatus.ARCHIVED ->
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f) to MaterialTheme.colorScheme.onPrimaryContainer
}

private fun formatTimestamp(epochMs: Long): String {
    return SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(epochMs))
}
