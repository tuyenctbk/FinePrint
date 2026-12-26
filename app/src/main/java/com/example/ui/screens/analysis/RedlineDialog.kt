package com.example.ui.screens.analysis

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.model.ExecutionMode
import com.example.domain.redline.ClauseRedlineSuggestion
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun RedlineClauseDialog(
    suggestion: ClauseRedlineSuggestion,
    executionMode: ExecutionMode,
    redactPiiEnabled: Boolean,
    isRefiningWithAi: Boolean,
    refinedByLabel: String?,
    refineNotice: String?,
    isSavedAsSnippet: Boolean = false,
    onRefineWithAi: () -> Unit,
    onResetToTemplate: () -> Unit,
    onSaveAsSnippet: () -> Unit = {},
    onCopyFairRewrite: (String) -> Unit,
    onShareRedline: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 720.dp)
                .testTag("redline_clause_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoFixHigh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Fair Clause Rewrite",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = refinedByLabel?.let { "${suggestion.title} · $it" } ?: suggestion.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    val sideBySide = maxWidth >= 500.dp
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (sideBySide) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RedlinePane(
                                    label = "ORIGINAL CLAUSE",
                                    body = suggestion.originalExcerpt,
                                    isProposed = false,
                                    modifier = Modifier.weight(1f)
                                )
                                RedlinePane(
                                    label = "BALANCED REWRITE",
                                    body = suggestion.fairRewrite,
                                    isProposed = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            RedlinePane(
                                label = "ORIGINAL CLAUSE",
                                body = suggestion.originalExcerpt,
                                isProposed = false,
                                modifier = Modifier.fillMaxWidth()
                            )
                            RedlinePane(
                                label = "BALANCED REWRITE",
                                body = suggestion.fairRewrite,
                                isProposed = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "Why this change helps",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = suggestion.rationale,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (!refineNotice.isNullOrBlank()) {
                            Text(
                                text = refineNotice,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }

                        // Optional AI Refine row respecting PII Shield & Golden Privacy Rule
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val canCallAi = executionMode != ExecutionMode.RULES_ONLY
                            OutlinedButton(
                                onClick = onRefineWithAi,
                                enabled = canCallAi && !isRefiningWithAi,
                                modifier = Modifier.testTag("redline_ai_refine_button")
                            ) {
                                if (isRefiningWithAi) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Tailoring...")
                                } else {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        if (!canCallAi) "Offline Mode Active"
                                        else if (redactPiiEnabled) "Refine with AI (PII Shield)"
                                        else "Refine with AI"
                                    )
                                }
                            }
                            if (refinedByLabel != null) {
                                TextButton(onClick = onResetToTemplate) {
                                    Text("Reset")
                                }
                            } else if (redactPiiEnabled && executionMode != ExecutionMode.RULES_ONLY) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Shield,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "PII Masked",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onSaveAsSnippet,
                    enabled = !isSavedAsSnippet,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("redline_save_snippet_button")
                ) {
                    Icon(
                        imageVector = if (isSavedAsSnippet) Icons.Default.BookmarkAdded else Icons.Default.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isSavedAsSnippet) "Saved to My Snippets" else "Save Rewrite to My Snippets")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onCopyFairRewrite(suggestion.fairRewrite) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("redline_copy_rewrite_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy Rewrite")
                    }
                    OutlinedButton(
                        onClick = {
                            val shareText = buildString {
                                appendLine("Proposed Redline — ${suggestion.title}")
                                appendLine()
                                appendLine("Original:")
                                appendLine("\"${suggestion.originalExcerpt}\"")
                                appendLine()
                                appendLine("Proposed Fair Revision:")
                                appendLine("\"${suggestion.fairRewrite}\"")
                                appendLine()
                                appendLine("Why: ${suggestion.rationale}")
                            }
                            onShareRedline(shareText)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("redline_share_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share Redline")
                    }
                }
            }
        }
    }
}

@Composable
private fun RedlinePane(
    label: String,
    body: String,
    isProposed: Boolean,
    modifier: Modifier = Modifier
) {
    val bg = if (isProposed) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
    }
    val border = if (isProposed) {
        MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
    } else {
        MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
    }
    val fg = if (isProposed) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = fg
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = if (!isProposed) JetBrainsMonoFontFamily else MaterialTheme.typography.bodySmall.fontFamily
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
