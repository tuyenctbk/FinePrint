package com.example.ui

import com.example.data.ai.ByokConnectionResult
import com.example.di.AppContainer
import com.example.domain.engagement.AppEventType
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

internal class SettingsManagementDelegate(
    private val container: AppContainer,
    private val scope: CoroutineScope,
    private val settingsProvider: () -> AiPrivacySettings,
    private val postMessage: (String) -> Unit
) {
    private val _byokTestRunning = MutableStateFlow(false)
    val byokTestRunning: StateFlow<Boolean> = _byokTestRunning.asStateFlow()

    private val _byokTestResult = MutableStateFlow<ByokConnectionResult?>(null)
    val byokTestResult: StateFlow<ByokConnectionResult?> = _byokTestResult.asStateFlow()

    fun setExecutionMode(mode: ExecutionMode) {
        scope.launch {
            container.settingsDataStore.updateSettings { it.copy(executionMode = mode) }
        }
    }

    fun setFallbackPolicy(policy: FallbackPolicy) {
        scope.launch {
            container.settingsDataStore.updateSettings { it.copy(fallbackPolicy = policy) }
        }
    }

    fun setRedactPiiBeforeCloud(enabled: Boolean) {
        scope.launch {
            container.settingsDataStore.updateSettings { it.copy(redactPiiBeforeCloud = enabled) }
        }
    }

    fun setInspectBeforeCloudSend(enabled: Boolean) {
        scope.launch {
            container.settingsDataStore.updateSettings { it.copy(inspectBeforeCloudSend = enabled) }
        }
    }

    fun resetCloudConsent() {
        scope.launch {
            container.settingsDataStore.updateSettings { it.copy(cloudConsentGranted = false) }
            postMessage("Cloud consent reset. You will be asked before the next cloud upload.")
        }
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        scope.launch {
            container.settingsDataStore.updateSettings { it.copy(biometricLockEnabled = enabled) }
            postMessage(if (enabled) "Biometric vault lock enabled." else "Biometric vault lock disabled.")
        }
    }

    fun setBlockScreenshotsEnabled(enabled: Boolean) {
        scope.launch {
            container.settingsDataStore.updateSettings { it.copy(blockScreenshotsEnabled = enabled) }
            postMessage(if (enabled) "Screenshots & recents preview blocked." else "Screenshots allowed.")
        }
    }

    fun setDefaultRole(role: UserRole) {
        scope.launch {
            container.settingsDataStore.updateSettings { it.copy(defaultRole = role) }
        }
    }

    fun setDefaultSensitivity(sensitivity: RiskSensitivity) {
        scope.launch {
            container.settingsDataStore.updateSettings { it.copy(defaultSensitivity = sensitivity) }
        }
    }

    fun setOutputLanguage(language: String) {
        scope.launch {
            container.settingsDataStore.updateSettings { it.copy(outputLanguage = language) }
        }
    }

    fun setCustomWatchlist(watchlist: String) {
        scope.launch {
            container.settingsDataStore.updateSettings { it.copy(customWatchlist = watchlist) }
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        scope.launch {
            container.settingsDataStore.updateSettings { it.copy(themeMode = mode) }
        }
    }

    fun completeOnboarding(selectedRole: UserRole) {
        scope.launch {
            container.settingsDataStore.updateSettings {
                it.copy(
                    onboardingCompleted = true,
                    defaultRole = selectedRole
                )
            }
            container.engagementStore.recordEvent(
                type = AppEventType.ONBOARDING_COMPLETED,
                source = "onboarding",
                metadata = mapOf("role" to selectedRole.name.lowercase())
            )
        }
    }

    fun replayOnboarding() {
        scope.launch {
            container.settingsDataStore.updateSettings { it.copy(onboardingCompleted = false) }
        }
    }

    fun saveCustomRule(
        title: String,
        keywordsCsv: String,
        severity: FindingSeverity,
        suggestedPushback: String
    ) {
        val cleanTitle = title.trim()
        val cleanKeywords = keywordsCsv.trim()
        if (cleanTitle.isEmpty() || cleanKeywords.split(",").none { it.trim().length >= 2 }) {
            postMessage("Enter a rule title and at least one keyword (2+ letters).")
            return
        }
        val rule = CustomRedFlagRule(
            id = "usr_${UUID.randomUUID().toString().take(8)}",
            title = cleanTitle,
            keywordsCsv = cleanKeywords,
            severity = severity,
            suggestedPushback = suggestedPushback.trim(),
            enabled = true
        )
        scope.launch {
            container.customRulesStore.saveRule(rule)
            postMessage("Custom offline rule saved.")
        }
    }

    fun toggleCustomRule(ruleId: String, enabled: Boolean) {
        scope.launch {
            container.customRulesStore.toggleRule(ruleId, enabled)
        }
    }

    fun deleteCustomRule(ruleId: String) {
        scope.launch {
            container.customRulesStore.deleteRule(ruleId)
            postMessage("Custom rule removed.")
        }
    }

    fun selectByokPreset(preset: ByokProviderPreset) {
        _byokTestResult.value = null
        scope.launch {
            container.settingsDataStore.updateSettings { current ->
                current.copy(
                    byokConfig = current.byokConfig.copy(
                        preset = preset,
                        baseUrl = preset.defaultBaseUrl,
                        modelId = preset.defaultModel
                    )
                )
            }
        }
    }

    fun updateByokConfig(transform: (ByokConfig) -> ByokConfig) {
        _byokTestResult.value = null
        scope.launch {
            container.settingsDataStore.updateSettings { current ->
                current.copy(byokConfig = transform(current.byokConfig))
            }
        }
    }

    fun testByokConnection() {
        val cfg = settingsProvider().byokConfig
        scope.launch {
            _byokTestRunning.value = true
            _byokTestResult.value = null
            try {
                _byokTestResult.value = container.byokRestAiAnalyzer.testConnection(cfg)
            } catch (e: CancellationException) {
                throw e
            } finally {
                _byokTestRunning.value = false
            }
        }
    }
}
