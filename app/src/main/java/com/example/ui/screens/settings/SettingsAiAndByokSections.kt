package com.example.ui.screens.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ai.ByokConnectionResult
import com.example.domain.model.AiPrivacySettings
import com.example.domain.model.ByokConfig
import com.example.domain.model.ByokProviderPreset
import com.example.domain.model.ExecutionMode
import com.example.domain.model.FallbackPolicy
import kotlin.math.roundToInt

@Composable
fun ExecutionModeSection(
    selectedMode: ExecutionMode,
    onSelectMode: (ExecutionMode) -> Unit
) {
    SettingsSectionCard(title = "Default Execution Engine") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ExecutionMode.entries.forEach { mode ->
                val selected = selectedMode == mode
                val cardBg by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.background,
                    animationSpec = tween(220),
                    label = "mode_card_bg"
                )
                val borderColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    animationSpec = tween(220),
                    label = "mode_card_border"
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cardBg,
                    border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectMode(mode) }
                        .testTag("settings_mode_${mode.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onSelectMode(mode) }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mode.displayName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                mode.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FallbackPolicySection(
    selectedPolicy: FallbackPolicy,
    onSelectFallbackPolicy: (FallbackPolicy) -> Unit
) {
    SettingsSectionCard(title = "Graceful Fallback Policy") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Golden Privacy Rule: Fallback may flow downward (Cloud -> Offline Rules), NEVER upward (Offline/Local -> Cloud) without your explicit tap.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            FallbackPolicy.entries.forEach { policy ->
                val selected = selectedPolicy == policy
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectFallbackPolicy(policy) }
                        .padding(vertical = 4.dp)
                        .testTag("settings_fallback_${policy.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = { onSelectFallbackPolicy(policy) }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(policy.displayName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            policy.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ByokStudioSection(
    settings: AiPrivacySettings,
    byokTestRunning: Boolean,
    byokTestResult: ByokConnectionResult?,
    onSelectByokPreset: (ByokProviderPreset) -> Unit,
    onUpdateByokConfig: ((ByokConfig) -> ByokConfig) -> Unit,
    onTestByokConnection: () -> Unit
) {
    var apiKeyVisible by remember { mutableStateOf(false) }
    var baseUrlDraft by remember { mutableStateOf(settings.byokConfig.baseUrl) }
    var modelIdDraft by remember { mutableStateOf(settings.byokConfig.modelId) }
    var apiKeyDraft by remember { mutableStateOf(settings.byokConfig.apiKey) }

    LaunchedEffect(settings.byokConfig.preset) {
        baseUrlDraft = settings.byokConfig.baseUrl
        modelIdDraft = settings.byokConfig.modelId
    }
    LaunchedEffect(settings.byokConfig.baseUrl) {
        if (settings.byokConfig.baseUrl != baseUrlDraft && baseUrlDraft.isBlank()) {
            baseUrlDraft = settings.byokConfig.baseUrl
        }
    }
    LaunchedEffect(settings.byokConfig.modelId) {
        if (settings.byokConfig.modelId != modelIdDraft && modelIdDraft.isBlank()) {
            modelIdDraft = settings.byokConfig.modelId
        }
    }
    LaunchedEffect(settings.byokConfig.apiKey) {
        if (settings.byokConfig.apiKey != apiKeyDraft && apiKeyDraft.isBlank()) {
            apiKeyDraft = settings.byokConfig.apiKey
        }
    }

    SettingsSectionCard(title = "BYOK & Custom Endpoint (Tier 2)") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "API keys are encrypted with Android Keystore (AES-256-GCM) and sent directly from your device to your chosen endpoint.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ByokProviderPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = settings.byokConfig.preset == preset,
                        onClick = { onSelectByokPreset(preset) },
                        label = { Text(preset.displayName) },
                        modifier = Modifier.testTag("byok_preset_${preset.name.lowercase()}")
                    )
                }
            }

            OutlinedTextField(
                value = baseUrlDraft,
                onValueChange = { url ->
                    baseUrlDraft = url
                    onUpdateByokConfig { it.copy(baseUrl = url) }
                },
                label = { Text("Base URL (OpenAI / Anthropic / Local Ollama)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("byok_base_url_input")
            )

            OutlinedTextField(
                value = modelIdDraft,
                onValueChange = { model ->
                    modelIdDraft = model
                    onUpdateByokConfig { it.copy(modelId = model) }
                },
                label = { Text("Model ID") },
                placeholder = { Text("e.g., gpt-4o-mini, claude-3-5-haiku-latest, qwen2.5:7b") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("byok_model_id_input")
            )

            OutlinedTextField(
                value = apiKeyDraft,
                onValueChange = { key ->
                    apiKeyDraft = key
                    onUpdateByokConfig { it.copy(apiKey = key) }
                },
                label = {
                    Text(
                        if (settings.byokConfig.preset.requiresApiKey) "API Key (Encrypted locally)" else "API Key (Optional for local server)"
                    )
                },
                leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { apiKeyVisible = !apiKeyVisible }) {
                        Icon(
                            imageVector = if (apiKeyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = stringResource(R.string.cd_toggle_api_key_visibility)
                        )
                    }
                },
                visualTransformation = if (apiKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("byok_api_key_input")
            )

            Column {
                Text(
                    text = "Request Timeout: ${settings.byokConfig.timeoutSeconds}s",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = settings.byokConfig.timeoutSeconds.toFloat(),
                    onValueChange = { v -> onUpdateByokConfig { it.copy(timeoutSeconds = v.roundToInt()) } },
                    valueRange = 10f..90f,
                    steps = 7
                )
            }

            Button(
                onClick = onTestByokConnection,
                enabled = !byokTestRunning,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("byok_test_connection_button")
            ) {
                if (byokTestRunning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Testing Endpoint...")
                } else {
                    Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Test BYOK Connection")
                }
            }

            if (byokTestResult != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (byokTestResult.success) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (byokTestResult.success) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = if (byokTestResult.success) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = byokTestResult.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (byokTestResult.success) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }
    }
}
