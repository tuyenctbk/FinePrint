package com.example.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.domain.model.FindingSeverity

@Composable
fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
fun ExportBackupDialog(
    passphrase: String,
    onPassphraseChange: (String) -> Unit,
    busy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Export Encrypted Backup") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Choose a passphrase (6+ characters). Your vault is encrypted with AES-256-GCM before saving to your device or cloud drive.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = onPassphraseChange,
                    label = { Text("Backup Passphrase") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_export_passphrase")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = passphrase.length >= 6 && !busy,
                onClick = onConfirm
            ) { Text(if (busy) "Encrypting..." else "Save Backup File") }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ImportBackupDialog(
    passphrase: String,
    onPassphraseChange: (String) -> Unit,
    busy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Restore Encrypted Backup") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Enter the passphrase used when this backup was created. Restored contracts are merged safely into your local vault.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = onPassphraseChange,
                    label = { Text("Backup Passphrase") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_import_passphrase")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = passphrase.isNotBlank() && !busy,
                onClick = onConfirm
            ) { Text(if (busy) "Decrypting..." else "Decrypt & Restore") }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddCustomRuleDialog(
    onSave: (title: String, keywords: String, severity: FindingSeverity, pushback: String) -> Unit,
    onDismiss: () -> Unit
) {
    var ruleTitle by remember { mutableStateOf("") }
    var ruleKeywords by remember { mutableStateOf("") }
    var ruleSeverity by remember { mutableStateOf(FindingSeverity.RED_FLAG) }
    var rulePushback by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Custom Offline Rule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = ruleTitle,
                    onValueChange = { ruleTitle = it },
                    label = { Text("Rule Title") },
                    placeholder = { Text("e.g., No Weekend Calls") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_rule_title_input")
                )
                OutlinedTextField(
                    value = ruleKeywords,
                    onValueChange = { ruleKeywords = it },
                    label = { Text("Keywords (comma-separated)") },
                    placeholder = { Text("e.g., weekend, on-call, after hours") },
                    singleLine = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_rule_keywords_input")
                )
                Text("Severity", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        FindingSeverity.RED_FLAG,
                        FindingSeverity.WATCH_OUT,
                        FindingSeverity.INFO_SAFE
                    ).forEach { sev ->
                        FilterChip(
                            selected = ruleSeverity == sev,
                            onClick = { ruleSeverity = sev },
                            label = { Text(sev.label) },
                            modifier = Modifier.testTag("custom_rule_sev_${sev.name.lowercase()}")
                        )
                    }
                }
                OutlinedTextField(
                    value = rulePushback,
                    onValueChange = { rulePushback = it },
                    label = { Text("Suggested Pushback Text") },
                    placeholder = { Text("What would you ask them to change?") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_rule_pushback_input")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = ruleTitle.trim().isNotEmpty() && ruleKeywords.split(",").any { it.trim().length >= 2 },
                onClick = { onSave(ruleTitle, ruleKeywords, ruleSeverity, rulePushback) },
                modifier = Modifier.testTag("custom_rule_save_button")
            ) {
                Text("Save Rule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
