package com.example.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.AiPrivacySettings
import com.example.domain.model.AppThemeMode
import com.example.domain.model.CustomRedFlagRule
import com.example.domain.model.RiskSensitivity
import com.example.domain.model.UserRole
import com.example.ui.components.canAuthenticateDevice

@Composable
fun PrivacyShieldSection(
    settings: AiPrivacySettings,
    onToggleRedactPii: (Boolean) -> Unit,
    onToggleInspectBeforeSend: (Boolean) -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit,
    onToggleBlockScreenshots: (Boolean) -> Unit,
    onResetCloudConsent: () -> Unit,
    onShowMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    SettingsSectionCard(title = "Privacy & Local PII Shield") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ToggleSettingRow(
                title = "Pre-Cloud PII Scrubber",
                subtitle = "Automatically mask SSNs, bank IDs, emails, phones, addresses, and party names on-device before any cloud scan.",
                checked = settings.redactPiiBeforeCloud,
                tag = "settings_redact_pii_switch",
                onCheckedChange = onToggleRedactPii
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ToggleSettingRow(
                title = "Inspect Redacted Payload Before Sending",
                subtitle = "Show an exact side-by-side preview of masked text before uploading to any remote AI model.",
                checked = settings.inspectBeforeCloudSend,
                tag = "settings_inspect_before_send_switch",
                onCheckedChange = onToggleInspectBeforeSend
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ToggleSettingRow(
                title = "Biometric / PIN Vault Lock",
                subtitle = "Require fingerprint, face unlock, or device PIN when opening FinePrint or returning from background.",
                checked = settings.biometricLockEnabled,
                tag = "settings_biometric_lock_switch",
                onCheckedChange = { enable ->
                    if (enable && !canAuthenticateDevice(context)) {
                        onShowMessage("Set up a screen lock, PIN, or biometrics in Android Settings first.")
                    } else {
                        onToggleBiometricLock(enable)
                    }
                }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ToggleSettingRow(
                title = "Block Screenshots & Recents Preview",
                subtitle = "Enables Android FLAG_SECURE to prevent screen captures, recordings, and app-switcher thumbnails.",
                checked = settings.blockScreenshotsEnabled,
                tag = "settings_flag_secure_switch",
                onCheckedChange = onToggleBlockScreenshots
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Cloud Upload Consent", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = if (settings.cloudConsentGranted) "Granted (tap Reset to re-prompt before next upload)" else "Not granted yet (will prompt before first cloud scan)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (settings.cloudConsentGranted) {
                    OutlinedButton(onClick = onResetCloudConsent) {
                        Text("Reset")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuditLensSection(
    settings: AiPrivacySettings,
    supportedLanguages: List<String>,
    onSelectDefaultRole: (UserRole) -> Unit,
    onSelectSensitivity: (RiskSensitivity) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onUpdateWatchlist: (String) -> Unit
) {
    var watchlistDraft by remember { mutableStateOf(settings.customWatchlist) }
    LaunchedEffect(settings.customWatchlist) {
        if (settings.customWatchlist != watchlistDraft && watchlistDraft.isBlank()) {
            watchlistDraft = settings.customWatchlist
        }
    }
    SettingsSectionCard(title = "Audit Lens, Language & Watchlist") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Default Perspective", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                UserRole.entries.forEach { role ->
                    FilterChip(
                        selected = settings.defaultRole == role,
                        onClick = { onSelectDefaultRole(role) },
                        label = { Text(role.displayName) }
                    )
                }
            }

            Text("Risk Sensitivity", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RiskSensitivity.entries.forEach { sens ->
                    FilterChip(
                        selected = settings.defaultSensitivity == sens,
                        onClick = { onSelectSensitivity(sens) },
                        label = { Text(sens.displayName) }
                    )
                }
            }

            Text("Plain-English Output Language (Bilingual Wedge)", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                supportedLanguages.forEach { lang ->
                    FilterChip(
                        selected = settings.outputLanguage == lang,
                        onClick = { onSelectLanguage(lang) },
                        label = { Text(lang) }
                    )
                }
            }

            OutlinedTextField(
                value = watchlistDraft,
                onValueChange = { next ->
                    watchlistDraft = next
                    onUpdateWatchlist(next)
                },
                label = { Text("Custom Watchlist Topics (comma-separated)") },
                placeholder = { Text("e.g., pet fees, subletting, remote work, parking") },
                supportingText = {
                    Text("FinePrint checks every scan for these exact topics and flags if they are missing.")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_watchlist_input")
            )
        }
    }
}

@Composable
fun CustomRulesSection(
    customRules: List<CustomRedFlagRule>,
    onToggleCustomRule: (String, Boolean) -> Unit,
    onDeleteCustomRule: (String) -> Unit,
    onOpenAddRule: () -> Unit
) {
    SettingsSectionCard(title = "Custom Offline Red-Flag Rules") {
        Text(
            text = "Define personal deal-breaker keywords evaluated 100% offline during every scan alongside FinePrint's 40+ built-in rules.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (customRules.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No custom rules yet. Tap below to flag clauses that matter specifically to you.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                customRules.forEach { rule ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_rule_item_${rule.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${rule.title} · ${rule.severity.label}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (rule.enabled) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Text(
                                    text = "Matches: ${rule.keywordsCsv}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (rule.suggestedPushback.isNotBlank()) {
                                    Text(
                                        text = "Pushback: ${rule.suggestedPushback}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { onToggleCustomRule(rule.id, it) }
                            )
                            IconButton(onClick = { onDeleteCustomRule(rule.id) }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete rule ${rule.title}",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onOpenAddRule,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("add_custom_rule_button")
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Add Custom Rule")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceSection(
    selectedThemeMode: AppThemeMode,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onReplayOnboarding: () -> Unit
) {
    SettingsSectionCard(title = "Appearance & Walkthrough") {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Palette,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text("Theme Mode", style = MaterialTheme.typography.titleSmall)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AppThemeMode.entries.forEach { mode ->
                FilterChip(
                    selected = selectedThemeMode == mode,
                    onClick = { onSelectThemeMode(mode) },
                    label = { Text(mode.displayName) },
                    modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        OutlinedButton(
            onClick = onReplayOnboarding,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("replay_onboarding_button")
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Replay Welcome Walkthrough")
        }
    }
}

@Composable
fun VaultBackupSection(
    onOpenExport: () -> Unit,
    onOpenRestore: () -> Unit
) {
    SettingsSectionCard(title = "Encrypted Vault Backup") {
        Text(
            text = "Move your contracts, triage statuses, and negotiation notes to a new phone using an AES-256-GCM passphrase-encrypted file. Zero cloud accounts required.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onOpenExport,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_export_backup_button")
            ) {
                Text("Export Backup")
            }
            OutlinedButton(
                onClick = onOpenRestore,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_restore_backup_button")
            ) {
                Text("Restore File")
            }
        }
    }
}

@Composable
fun PrivacyPolicySection(
    onViewPolicy: () -> Unit
) {
    SettingsSectionCard(title = "Privacy Policy & Zero Data Collection") {
        Text(
            text = "FinePrint is engineered with a strict zero-surveillance architecture. Learn how our local deterministic rules, on-device PII scrubber, and offline-first design protect your documents.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(
            onClick = onViewPolicy,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_view_privacy_policy_button")
        ) {
            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Read Privacy Policy")
        }
    }
}

@Composable
fun PrivacyPolicyDialog(
    onDismiss: () -> Unit
) {
    val scrollState = rememberScrollState()
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("FinePrint Privacy Policy")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Zero Surveillance Pledge: No personal data is collected, sold, or shared with third-party advertisers. Documents stay private on your device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Text(
                    text = "1. Local On-Device Processing",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "By default, document parsing, OCR text extraction, regex legal heuristic rules, risk scoring, and deadline calculations run 100% locally on your phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = "2. Automatic PII Redaction",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "When cloud analysis is enabled, FinePrint automatically masks names, addresses, emails, phone numbers, and account identifiers before any text leaves your device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = "3. Minimal Permissions",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "Internet access is used only for optional cloud AI or user-configured BYOK endpoints. Notifications are strictly local alarms for your scheduled deadlines.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = "4. Data Ownership & Deletion",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "You own your data completely. Contracts and findings can be exported or permanently deleted from your local vault at any time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = "Developer Contact: tuyenctbk@gmail.com",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
