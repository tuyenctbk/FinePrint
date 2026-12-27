package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.ai.ByokConnectionResult
import com.example.domain.engagement.AppEngagementMetrics
import com.example.domain.engagement.AppEventRecord
import com.example.domain.engagement.SuggestionType
import com.example.domain.model.AiPrivacySettings
import com.example.domain.model.AppThemeMode
import com.example.domain.model.ByokConfig
import com.example.domain.model.ByokProviderPreset
import com.example.domain.model.CustomRedFlagRule
import com.example.domain.model.ExecutionMode
import com.example.domain.model.FallbackPolicy
import com.example.domain.model.FindingSeverity
import com.example.domain.model.RiskSensitivity
import com.example.domain.model.UserRole
import com.example.ui.components.launchPlayStoreListing
import com.example.ui.components.launchShareFinePrintApp
import com.example.ui.screens.settings.AddCustomRuleDialog
import com.example.ui.screens.settings.AppearanceSection
import com.example.ui.screens.settings.AuditLensSection
import com.example.ui.screens.settings.ByokStudioSection
import com.example.ui.screens.settings.CustomRulesSection
import com.example.ui.screens.settings.ExecutionModeSection
import com.example.ui.screens.settings.ExportBackupDialog
import com.example.ui.screens.settings.FallbackPolicySection
import com.example.ui.screens.settings.ImportBackupDialog
import com.example.ui.screens.settings.PrivacyPolicyDialog
import com.example.ui.screens.settings.PrivacyPolicySection
import com.example.ui.screens.settings.PrivacyShieldSection
import com.example.ui.screens.settings.SettingsEngagementSection
import com.example.ui.screens.settings.VaultBackupSection
import kotlinx.coroutines.launch

@Composable
fun AiPrivacySettingsScreen(
    settings: AiPrivacySettings,
    customRules: List<CustomRedFlagRule>,
    byokTestRunning: Boolean,
    byokTestResult: ByokConnectionResult?,
    onSelectMode: (ExecutionMode) -> Unit,
    onSelectFallbackPolicy: (FallbackPolicy) -> Unit,
    onToggleRedactPii: (Boolean) -> Unit,
    onToggleInspectBeforeSend: (Boolean) -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit,
    onToggleBlockScreenshots: (Boolean) -> Unit,
    onResetCloudConsent: () -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onReplayOnboarding: () -> Unit,
    onSelectDefaultRole: (UserRole) -> Unit,
    onSelectSensitivity: (RiskSensitivity) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onUpdateWatchlist: (String) -> Unit,
    onSaveCustomRule: (String, String, FindingSeverity, String) -> Unit,
    onToggleCustomRule: (String, Boolean) -> Unit,
    onDeleteCustomRule: (String) -> Unit,
    onSelectByokPreset: (ByokProviderPreset) -> Unit,
    onUpdateByokConfig: ((ByokConfig) -> ByokConfig) -> Unit,
    onTestByokConnection: () -> Unit,
    onExportEncryptedBackup: suspend (String) -> Result<String>,
    onImportEncryptedBackup: suspend (String, String) -> Result<Int>,
    engagementMetrics: AppEngagementMetrics = AppEngagementMetrics(),
    appEvents: List<AppEventRecord> = emptyList(),
    lastSuppressionReason: String? = null,
    onManualSuggestionAction: (SuggestionType) -> Unit = {},
    onClearEventLog: () -> Unit = {},
    onResetCooldowns: () -> Unit = {},
    onShowToast: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showExportDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showAddRuleDialog by remember { mutableStateOf(false) }
    var showPrivacyPolicyDialog by remember { mutableStateOf(false) }
    var backupPassphrase by remember { mutableStateOf("") }
    var pendingEncryptedPayload by remember { mutableStateOf<String?>(null) }
    var pendingImportEnvelope by remember { mutableStateOf<String?>(null) }
    var backupBusy by remember { mutableStateOf(false) }
    val supportedLanguages = listOf("English", "Spanish", "Vietnamese", "French", "German", "Japanese", "Portuguese")

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val payload = pendingEncryptedPayload
        pendingEncryptedPayload = null
        if (uri != null && payload != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(payload.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                onShowToast("Encrypted backup saved.")
            }.onFailure {
                onShowToast("Could not write backup file.")
            }
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { inp ->
                    inp.bufferedReader(Charsets.UTF_8).readText()
                }.orEmpty()
            }.onSuccess { text ->
                if (text.isNotBlank()) {
                    pendingImportEnvelope = text
                    backupPassphrase = ""
                    showImportDialog = true
                } else {
                    onShowToast("Selected backup file is empty.")
                }
            }.onFailure {
                onShowToast("Unable to read backup file.")
            }
        }
    }

    if (showExportDialog) {
        ExportBackupDialog(
            passphrase = backupPassphrase,
            onPassphraseChange = { backupPassphrase = it },
            busy = backupBusy,
            onConfirm = {
                backupBusy = true
                scope.launch {
                    val result = onExportEncryptedBackup(backupPassphrase)
                    backupBusy = false
                    result.onSuccess { encrypted ->
                        showExportDialog = false
                        backupPassphrase = ""
                        pendingEncryptedPayload = encrypted
                        createBackupLauncher.launch("fineprint_vault_${System.currentTimeMillis()}.fineprint")
                    }.onFailure { err ->
                        onShowToast(err.message ?: "Backup encryption failed.")
                    }
                }
            },
            onDismiss = { showExportDialog = false }
        )
    }

    if (showImportDialog) {
        ImportBackupDialog(
            passphrase = backupPassphrase,
            onPassphraseChange = { backupPassphrase = it },
            busy = backupBusy,
            onConfirm = {
                val env = pendingImportEnvelope ?: return@ImportBackupDialog
                backupBusy = true
                scope.launch {
                    val result = onImportEncryptedBackup(env, backupPassphrase)
                    backupBusy = false
                    result.onSuccess { count ->
                        showImportDialog = false
                        backupPassphrase = ""
                        pendingImportEnvelope = null
                        onShowToast("Restored $count contract${if (count == 1) "" else "s"} to your vault.")
                    }.onFailure { err ->
                        onShowToast(err.message ?: "Wrong passphrase or invalid file.")
                    }
                }
            },
            onDismiss = { showImportDialog = false }
        )
    }

    if (showAddRuleDialog) {
        AddCustomRuleDialog(
            onSave = { title, keywords, severity, pushback ->
                onSaveCustomRule(title, keywords, severity, pushback)
                showAddRuleDialog = false
            },
            onDismiss = { showAddRuleDialog = false }
        )
    }

    if (showPrivacyPolicyDialog) {
        PrivacyPolicyDialog(
            onDismiss = { showPrivacyPolicyDialog = false }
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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "settings_header") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "AI & Privacy Controls",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Full control over which AI tier runs, how failures fall back, and what data leaves your phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item(key = "execution_mode_section") {
                ExecutionModeSection(
                    selectedMode = settings.executionMode,
                    onSelectMode = onSelectMode
                )
            }

            item(key = "fallback_policy_section") {
                FallbackPolicySection(
                    selectedPolicy = settings.fallbackPolicy,
                    onSelectFallbackPolicy = onSelectFallbackPolicy
                )
            }

            item(key = "privacy_shield_section") {
                PrivacyShieldSection(
                    settings = settings,
                    onToggleRedactPii = onToggleRedactPii,
                    onToggleInspectBeforeSend = onToggleInspectBeforeSend,
                    onToggleBiometricLock = onToggleBiometricLock,
                    onToggleBlockScreenshots = onToggleBlockScreenshots,
                    onResetCloudConsent = onResetCloudConsent,
                    onShowMessage = onShowToast
                )
            }

            item(key = "byok_studio_section") {
                ByokStudioSection(
                    settings = settings,
                    byokTestRunning = byokTestRunning,
                    byokTestResult = byokTestResult,
                    onSelectByokPreset = onSelectByokPreset,
                    onUpdateByokConfig = onUpdateByokConfig,
                    onTestByokConnection = onTestByokConnection
                )
            }

            item(key = "audit_lens_section") {
                AuditLensSection(
                    settings = settings,
                    supportedLanguages = supportedLanguages,
                    onSelectDefaultRole = onSelectDefaultRole,
                    onSelectSensitivity = onSelectSensitivity,
                    onSelectLanguage = onSelectLanguage,
                    onUpdateWatchlist = onUpdateWatchlist
                )
            }

            item(key = "custom_rules_section") {
                CustomRulesSection(
                    customRules = customRules,
                    onToggleCustomRule = onToggleCustomRule,
                    onDeleteCustomRule = onDeleteCustomRule,
                    onOpenAddRule = { showAddRuleDialog = true }
                )
            }

            item(key = "appearance_section") {
                AppearanceSection(
                    selectedThemeMode = settings.themeMode,
                    onSelectThemeMode = onSelectThemeMode,
                    onReplayOnboarding = onReplayOnboarding
                )
            }

            item(key = "vault_backup_section") {
                VaultBackupSection(
                    onOpenExport = {
                        backupPassphrase = ""
                        showExportDialog = true
                    },
                    onOpenRestore = { openBackupLauncher.launch(arrayOf("*/*")) }
                )
            }

            item(key = "privacy_policy_section") {
                PrivacyPolicySection(
                    onViewPolicy = { showPrivacyPolicyDialog = true }
                )
            }

            item(key = "engagement_log_section") {
                SettingsEngagementSection(
                    metrics = engagementMetrics,
                    events = appEvents,
                    lastSuppressionReason = lastSuppressionReason,
                    onManualShareApp = {
                        launchShareFinePrintApp(context)
                        onManualSuggestionAction(SuggestionType.SHARE)
                    },
                    onManualRateApp = {
                        val opened = launchPlayStoreListing(context)
                        onManualSuggestionAction(SuggestionType.RATE)
                        if (!opened) {
                            onShowToast("Play Store is unavailable on this device.")
                        }
                    },
                    onManualCheckUpdates = {
                        val opened = launchPlayStoreListing(context)
                        onManualSuggestionAction(SuggestionType.UPDATE)
                        if (!opened) {
                            onShowToast("Play Store is unavailable on this device.")
                        }
                    },
                    onClearEventLog = onClearEventLog,
                    onResetCooldowns = onResetCooldowns
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
