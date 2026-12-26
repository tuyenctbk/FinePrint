package com.example.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.StarRate
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.domain.engagement.AppEngagementMetrics
import com.example.domain.engagement.AppEventRecord
import com.example.domain.engagement.AutoSuggestionEngine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsEngagementSection(
    metrics: AppEngagementMetrics,
    events: List<AppEventRecord>,
    lastSuppressionReason: String?,
    onManualShareApp: () -> Unit,
    onManualRateApp: () -> Unit,
    onManualCheckUpdates: () -> Unit,
    onClearEventLog: () -> Unit,
    onResetCooldowns: () -> Unit
) {
    var showLogDialog by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val nextEligibleMs = AutoSuggestionEngine.nextGlobalEligibleEpochMs(metrics)
    val cooldownSummary = if (nextEligibleMs > now) {
        val hoursLeft = ((nextEligibleMs - now) / 3_600_000L).coerceAtLeast(1L)
        val days = hoursLeft / 24L
        val remHours = hoursLeft % 24L
        if (days > 0) "Paused (${days}d ${remHours}h remaining)" else "Paused (${hoursLeft}h remaining)"
    } else {
        "Minimal policy ready (max 1/session, 1/7 days)"
    }

    SettingsSectionCard(
        title = "Updates, Feedback & Event Log"
    ) {
        Text(
            text = "FinePrint v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}) · $cooldownSummary",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "Sessions: ${metrics.sessionCount} · Active days: ${metrics.distinctActiveDays} · Scans: ${metrics.successfulScansCount} · Logged events: ${events.size}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onManualShareApp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_share_app_button")
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Share")
            }
            OutlinedButton(
                onClick = onManualRateApp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_rate_app_button")
            ) {
                Icon(Icons.Default.StarRate, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Rate")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onManualCheckUpdates,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_check_updates_button")
            ) {
                Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Updates")
            }
            Button(
                onClick = { showLogDialog = true },
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_view_event_log_button")
            ) {
                Icon(Icons.Default.Analytics, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Event Log")
            }
        }
    }

    if (showLogDialog) {
        AppEventLogDialog(
            metrics = metrics,
            events = events,
            lastSuppressionReason = lastSuppressionReason,
            onClearEventLog = onClearEventLog,
            onResetCooldowns = onResetCooldowns,
            onDismiss = { showLogDialog = false }
        )
    }
}

@Composable
private fun AppEventLogDialog(
    metrics: AppEngagementMetrics,
    events: List<AppEventRecord>,
    lastSuppressionReason: String?,
    onClearEventLog: () -> Unit,
    onResetCooldowns: () -> Unit,
    onDismiss: () -> Unit
) {
    val timeFormatter = remember { SimpleDateFormat("MMM d · HH:mm:ss", Locale.getDefault()) }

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
                .heightIn(max = 700.dp)
                .testTag("app_event_log_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Local App Event Log",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "On-device only · Zero PII · Drives smart popup timing",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Anti-Spam Popup Policy",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "• Never on app start  • Max 1/session, 1/7 days, 2/30 days\n• Paused 24h after errors  • Earned-trust gates before Rate/Share",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!lastSuppressionReason.isNullOrBlank()) {
                            Text(
                                text = "Latest check: $lastSuppressionReason",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = "Rate shown ${metrics.rateState.shownCount}x · Share shown ${metrics.shareState.shownCount}x · Update shown ${metrics.updateState.shownCount}x",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (events.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                    ) {
                        Text(
                            text = "No events logged yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(events, key = { it.id }) { event ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.background,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = event.type.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = timeFormatter.format(Date(event.timestampEpochMs)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    val detail = buildString {
                                        if (event.source.isNotBlank()) append(event.source)
                                        if (event.metadata.isNotEmpty()) {
                                            if (isNotEmpty()) append(" · ")
                                            append(event.metadata.entries.joinToString(", ") { "${it.key}=${it.value}" })
                                        }
                                    }
                                    if (detail.isNotBlank()) {
                                        Text(
                                            text = detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = onClearEventLog,
                        modifier = Modifier.testTag("clear_event_log_button")
                    ) {
                        Text("Clear Log")
                    }
                    TextButton(
                        onClick = onResetCooldowns,
                        modifier = Modifier.testTag("reset_suggestion_cooldowns_button")
                    ) {
                        Text("Reset Cooldowns")
                    }
                }
            }
        }
    }
}
