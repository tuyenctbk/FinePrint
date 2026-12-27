package com.example.ui.screens.compare

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.SavedContract
import com.example.domain.diff.ContractComparisonResult
import com.example.domain.diff.FindingDiffItem
import com.example.domain.diff.FindingDiffStatus
import com.example.domain.diff.LineDiffKind
import com.example.domain.diff.TextDiffLine
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun CompareEmptyState(
    onBack: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text("Need at least 2 contracts", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Scan or import a second draft (e.g., after sending your pushback email) to compare clause changes side by side.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onBack) { Text("Back to Vault") }
            }
        }
    }
}

@Composable
fun DraftDropdownPicker(
    label: String,
    selected: SavedContract,
    options: List<SavedContract>,
    testTag: String,
    onSelect: (SavedContract) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = selected.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Choose $label",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(option.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${option.contractType.displayName} · ${option.report.redFlagCount} red flags",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    }
                )
            }
        }
    }
}

@Composable
fun ClauseDiffListTab(
    comparison: ContractComparisonResult,
    onOpenContract: (String) -> Unit,
    onOpenMemoDialog: () -> Unit = {}
) {
    val isSafer = comparison.scoreDelta < 0
    val isRiskier = comparison.scoreDelta > 0

    val summaryBg = when {
        isSafer -> MaterialTheme.colorScheme.secondaryContainer
        isRiskier -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val summaryFg = when {
        isSafer -> MaterialTheme.colorScheme.onSecondaryContainer
        isRiskier -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val trendIcon = when {
        isSafer -> Icons.AutoMirrored.Filled.TrendingDown
        isRiskier -> Icons.AutoMirrored.Filled.TrendingUp
        else -> Icons.AutoMirrored.Filled.TrendingFlat
    }
    val headline = when {
        isSafer -> "Draft B looks safer (${comparison.scoreDelta} risk pts)"
        isRiskier -> "Draft B adds risk (+${comparison.scoreDelta} risk pts)"
        else -> "Same overall risk score (0 pt change)"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "delta_hero") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = summaryBg)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(trendIcon, contentDescription = null, tint = summaryFg)
                        Text(headline, style = MaterialTheme.typography.titleMedium, color = summaryFg)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DeltaMiniChip(
                            value = "${comparison.resolvedCount}",
                            label = "Resolved",
                            modifier = Modifier.weight(1f),
                            container = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            content = MaterialTheme.colorScheme.secondary
                        )
                        DeltaMiniChip(
                            value = "${comparison.newRiskCount}",
                            label = "New Risks",
                            modifier = Modifier.weight(1f),
                            container = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            content = MaterialTheme.colorScheme.error
                        )
                        DeltaMiniChip(
                            value = formatDelta(comparison.redFlagDelta),
                            label = "Red Flags",
                            modifier = Modifier.weight(1f),
                            container = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            content = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenMemoDialog,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("compare_hero_export_memo_button")
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Export / Share Redline Memo")
                    }
                }
            }
        }

        items(
            comparison.findingDiffs,
            key = { "${it.status.name}_${it.baselineFinding?.id ?: ""}_${it.revisedFinding?.id ?: ""}" }
        ) { item ->
            FindingDiffCard(
                item = item,
                onOpenBaseline = item.baselineFinding?.let { { onOpenContract(comparison.baseline.id) } },
                onOpenRevised = item.revisedFinding?.let { { onOpenContract(comparison.revised.id) } }
            )
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun DeltaMiniChip(
    value: String,
    label: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier
) {
    Surface(shape = RoundedCornerShape(10.dp), color = container, modifier = modifier) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, color = content, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = content)
        }
    }
}

@Composable
private fun FindingDiffCard(
    item: FindingDiffItem,
    onOpenBaseline: (() -> Unit)?,
    onOpenRevised: (() -> Unit)?
) {
    val (bg, fg, icon) = when (item.status) {
        FindingDiffStatus.RESOLVED -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            Icons.Default.CheckCircleOutline
        )
        FindingDiffStatus.NEW_RISK -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Default.AddCircleOutline
        )
        FindingDiffStatus.SEVERITY_CHANGED -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            Icons.Default.RemoveCircleOutline
        )
        FindingDiffStatus.UNCHANGED -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.AutoMirrored.Filled.TrendingFlat
        )
    }

    val explanation = item.revisedFinding?.plainEnglishExplanation
        ?: item.baselineFinding?.plainEnglishExplanation
        ?: ""

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                (onOpenRevised ?: onOpenBaseline)?.invoke()
            }
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(6.dp), color = bg) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(13.dp))
                        Text(item.status.label, style = MaterialTheme.typography.labelSmall, color = fg)
                    }
                }
                if (item.status == FindingDiffStatus.SEVERITY_CHANGED &&
                    item.baselineFinding != null && item.revisedFinding != null
                ) {
                    Text(
                        text = "${item.baselineFinding.severity.label} -> ${item.revisedFinding.severity.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(item.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            if (explanation.isNotBlank()) {
                Text(
                    text = explanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun TextDiffListTab(
    lines: List<TextDiffLine>,
    addedCount: Int,
    removedCount: Int,
    showChangesOnly: Boolean,
    onToggleChangesOnly: (Boolean) -> Unit
) {
    val displayed = remember(lines, showChangesOnly) {
        if (showChangesOnly) lines.filter { it.kind != LineDiffKind.UNCHANGED } else lines
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item(key = "text_diff_controls") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Show Changes Only", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "$addedCount added · $removedCount removed lines",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = showChangesOnly,
                        onCheckedChange = onToggleChangesOnly,
                        modifier = Modifier.testTag("compare_changes_only_switch")
                    )
                }
            }
        }

        if (displayed.isEmpty()) {
            item(key = "no_text_diff") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Text(
                        text = "Draft A and Draft B have identical wording.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(displayed) { line ->
                val bg = when (line.kind) {
                    LineDiffKind.ADDED -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                    LineDiffKind.REMOVED -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                    LineDiffKind.UNCHANGED -> MaterialTheme.colorScheme.surface
                }
                val prefix = when (line.kind) {
                    LineDiffKind.ADDED -> "+ "
                    LineDiffKind.REMOVED -> "- "
                    LineDiffKind.UNCHANGED -> "  "
                }
                val textColor = when (line.kind) {
                    LineDiffKind.ADDED -> MaterialTheme.colorScheme.onSecondaryContainer
                    LineDiffKind.REMOVED -> MaterialTheme.colorScheme.onErrorContainer
                    LineDiffKind.UNCHANGED -> MaterialTheme.colorScheme.onSurface
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = bg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "$prefix${line.text}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = textColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

private fun formatDelta(delta: Int): String = when {
    delta > 0 -> "+$delta"
    else -> "$delta"
}
