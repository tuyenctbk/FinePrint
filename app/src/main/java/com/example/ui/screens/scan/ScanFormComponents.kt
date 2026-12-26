package com.example.ui.screens.scan

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.ContractType
import com.example.domain.model.ExecutionMode
import com.example.domain.model.UserRole
import com.example.ui.ScanDraftState

@Composable
fun ScanDraftEditorCard(
    draft: ScanDraftState,
    hasClipboardText: Boolean,
    enabled: Boolean,
    onTitleChange: (String) -> Unit,
    onTextChange: (String) -> Unit,
    onPasteClipboard: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = draft.title,
                onValueChange = onTitleChange,
                label = { Text(stringResource(R.string.scan_title_label)) },
                placeholder = { Text(stringResource(R.string.scan_title_placeholder)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scan_title_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AssistChip(
                    onClick = onPasteClipboard,
                    enabled = enabled,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.ContentPaste,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            if (hasClipboardText) "Paste Clipboard (Ready)" else stringResource(R.string.scan_btn_paste)
                        )
                    },
                    colors = if (hasClipboardText) {
                        AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            leadingIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    } else {
                        AssistChipDefaults.assistChipColors()
                    },
                    modifier = Modifier.testTag("scan_paste_clipboard_chip")
                )

                if (draft.extractionMethodLabel != null) {
                    Text(
                        text = "Source: ${draft.extractionMethodLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            OutlinedTextField(
                value = draft.rawText,
                onValueChange = onTextChange,
                label = { Text(stringResource(R.string.scan_text_label)) },
                placeholder = { Text(stringResource(R.string.scan_text_placeholder)) },
                minLines = 6,
                maxLines = 12,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scan_contract_text_input")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScanPreFlightOptionsCard(
    draft: ScanDraftState,
    effectiveMode: ExecutionMode,
    effectiveRedact: Boolean,
    onRoleChange: (UserRole) -> Unit,
    onTypeChange: (ContractType) -> Unit,
    onModeOverride: (ExecutionMode) -> Unit,
    onRedactOverride: (Boolean) -> Unit,
    onOpenAiSettings: () -> Unit,
    onInspectPii: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Audit Perspective (Your Side)", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(UserRole.entries) { role ->
                    FilterChip(
                        selected = draft.userRole == role,
                        onClick = { onRoleChange(role) },
                        label = { Text(role.displayName) },
                        modifier = Modifier.testTag("role_chip_${role.name.lowercase()}")
                    )
                }
            }

            Text("Contract Type", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ContractType.entries) { type ->
                    FilterChip(
                        selected = draft.contractType == type,
                        onClick = { onTypeChange(type) },
                        label = { Text(type.displayName) },
                        modifier = Modifier.testTag("type_chip_${type.name.lowercase()}")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("AI Engine for This Scan", style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = onOpenAiSettings) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Configure")
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ExecutionMode.entries.forEach { mode ->
                    FilterChip(
                        selected = effectiveMode == mode,
                        onClick = { onModeOverride(mode) },
                        label = { Text(mode.shortLabel) },
                        modifier = Modifier.testTag("engine_chip_${mode.name.lowercase()}")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Local PII Scrubber",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "${draft.redactionPreview.items.size} personal detail${if (draft.redactionPreview.items.size == 1) "" else "s"} detected & masked on-device",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = effectiveRedact,
                    onCheckedChange = onRedactOverride,
                    modifier = Modifier.testTag("scan_pii_switch")
                )
            }

            if (draft.redactionPreview.items.isNotEmpty()) {
                OutlinedButton(
                    onClick = onInspectPii,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inspect_pii_diff_button")
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Inspect Masked PII (${draft.redactionPreview.items.size})")
                }
            }
        }
    }
}

@Composable
fun ScanActionButtonsColumn(
    isScanning: Boolean,
    isExtracting: Boolean,
    rawText: String,
    effectiveMode: ExecutionMode,
    onStartScan: () -> Unit,
    onCopyEscapeHatch: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = onStartScan,
            enabled = !isScanning && !isExtracting && rawText.trim().length >= 20,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("run_scan_button"),
            shape = RoundedCornerShape(14.dp)
        ) {
            if (isScanning) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.5.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text("Analyzing Fine Print...", style = MaterialTheme.typography.labelLarge)
            } else {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (effectiveMode == ExecutionMode.RULES_ONLY) {
                        stringResource(R.string.scan_btn_run_audit)
                    } else {
                        "Scan with ${effectiveMode.shortLabel}"
                    },
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }

        OutlinedButton(
            onClick = onCopyEscapeHatch,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("copy_escape_hatch_prompt_button"),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Copy Redacted Text + Expert Prompt (Escape Hatch)")
        }
    }
}

fun hasClipboardTextReady(context: Context): Boolean {
    return runCatching {
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return false
        if (!cm.hasPrimaryClip()) return false
        val desc = cm.primaryClipDescription ?: return false
        desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) ||
            desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)
    }.getOrDefault(false)
}

fun readClipboardPlainText(context: Context): String? {
    return runCatching {
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return null
        val clip = cm.primaryClip ?: return null
        if (clip.itemCount <= 0) return null
        clip.getItemAt(0)?.coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
    }.getOrNull()
}
