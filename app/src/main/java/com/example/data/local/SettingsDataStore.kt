package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AiPrivacySettings
import com.example.domain.model.AppThemeMode
import com.example.domain.model.ByokConfig
import com.example.domain.model.ByokProviderPreset
import com.example.domain.model.ExecutionMode
import com.example.domain.model.FallbackPolicy
import com.example.domain.model.RiskSensitivity
import com.example.domain.model.UserRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.finePrintPrefs: DataStore<Preferences> by preferencesDataStore(name = "fineprint_ai_privacy_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val EXECUTION_MODE = stringPreferencesKey("execution_mode")
        val FALLBACK_POLICY = stringPreferencesKey("fallback_policy")
        val REDACT_PII = booleanPreferencesKey("redact_pii_before_cloud")
        val INSPECT_BEFORE_CLOUD = booleanPreferencesKey("inspect_before_cloud")
        val CLOUD_CONSENT = booleanPreferencesKey("cloud_consent_granted")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock_enabled")
        val BLOCK_SCREENSHOTS = booleanPreferencesKey("block_screenshots_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val DEFAULT_ROLE = stringPreferencesKey("default_role")
        val DEFAULT_SENSITIVITY = stringPreferencesKey("default_sensitivity")
        val OUTPUT_LANGUAGE = stringPreferencesKey("output_language")
        val CUSTOM_WATCHLIST = stringPreferencesKey("custom_watchlist")
        val BYOK_PRESET = stringPreferencesKey("byok_preset")
        val BYOK_BASE_URL = stringPreferencesKey("byok_base_url")
        val BYOK_MODEL_ID = stringPreferencesKey("byok_model_id")
        val BYOK_API_KEY_ENC = stringPreferencesKey("byok_api_key_enc")
        val BYOK_TEMP = floatPreferencesKey("byok_temp")
        val BYOK_TIMEOUT_SEC = intPreferencesKey("byok_timeout_sec")
    }

    val settingsFlow: Flow<AiPrivacySettings> = context.finePrintPrefs.data.map { prefs ->
        val preset = prefs[Keys.BYOK_PRESET]
            ?.let { runCatching { ByokProviderPreset.valueOf(it) }.getOrNull() }
            ?: ByokProviderPreset.OPENAI

        val encryptedKey = prefs[Keys.BYOK_API_KEY_ENC].orEmpty()
        val decryptedKey = if (encryptedKey.isNotEmpty()) KeystoreCrypto.decrypt(encryptedKey) else ""

        AiPrivacySettings(
            executionMode = prefs[Keys.EXECUTION_MODE]
                ?.let { runCatching { ExecutionMode.valueOf(it) }.getOrNull() }
                ?: ExecutionMode.AUTO_SMART_HYBRID,
            fallbackPolicy = prefs[Keys.FALLBACK_POLICY]
                ?.let { runCatching { FallbackPolicy.valueOf(it) }.getOrNull() }
                ?: FallbackPolicy.ASK_USER,
            redactPiiBeforeCloud = prefs[Keys.REDACT_PII] ?: true,
            inspectBeforeCloudSend = prefs[Keys.INSPECT_BEFORE_CLOUD] ?: false,
            cloudConsentGranted = prefs[Keys.CLOUD_CONSENT] ?: false,
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
            blockScreenshotsEnabled = prefs[Keys.BLOCK_SCREENSHOTS] ?: false,
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
                ?: AppThemeMode.SYSTEM,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            defaultRole = prefs[Keys.DEFAULT_ROLE]
                ?.let { runCatching { UserRole.valueOf(it) }.getOrNull() }
                ?: UserRole.MEMBER_BUYER,
            defaultSensitivity = prefs[Keys.DEFAULT_SENSITIVITY]
                ?.let { runCatching { RiskSensitivity.valueOf(it) }.getOrNull() }
                ?: RiskSensitivity.BALANCED,
            outputLanguage = prefs[Keys.OUTPUT_LANGUAGE] ?: "English",
            customWatchlist = prefs[Keys.CUSTOM_WATCHLIST] ?: "",
            byokConfig = ByokConfig(
                preset = preset,
                baseUrl = prefs[Keys.BYOK_BASE_URL] ?: preset.defaultBaseUrl,
                modelId = prefs[Keys.BYOK_MODEL_ID] ?: preset.defaultModel,
                apiKey = decryptedKey,
                temperature = prefs[Keys.BYOK_TEMP] ?: 0.1f,
                timeoutSeconds = prefs[Keys.BYOK_TIMEOUT_SEC] ?: 35
            )
        )
    }

    suspend fun updateSettings(transform: (AiPrivacySettings) -> AiPrivacySettings) {
        context.finePrintPrefs.edit { prefs ->
            val currentPreset = prefs[Keys.BYOK_PRESET]
                ?.let { runCatching { ByokProviderPreset.valueOf(it) }.getOrNull() }
                ?: ByokProviderPreset.OPENAI
            val currentKey = prefs[Keys.BYOK_API_KEY_ENC]?.takeIf { it.isNotEmpty() }
                ?.let { KeystoreCrypto.decrypt(it) } ?: ""

            val current = AiPrivacySettings(
                executionMode = prefs[Keys.EXECUTION_MODE]
                    ?.let { runCatching { ExecutionMode.valueOf(it) }.getOrNull() }
                    ?: ExecutionMode.AUTO_SMART_HYBRID,
                fallbackPolicy = prefs[Keys.FALLBACK_POLICY]
                    ?.let { runCatching { FallbackPolicy.valueOf(it) }.getOrNull() }
                    ?: FallbackPolicy.ASK_USER,
                redactPiiBeforeCloud = prefs[Keys.REDACT_PII] ?: true,
                inspectBeforeCloudSend = prefs[Keys.INSPECT_BEFORE_CLOUD] ?: false,
                cloudConsentGranted = prefs[Keys.CLOUD_CONSENT] ?: false,
                biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
                blockScreenshotsEnabled = prefs[Keys.BLOCK_SCREENSHOTS] ?: false,
                themeMode = prefs[Keys.THEME_MODE]
                    ?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
                    ?: AppThemeMode.SYSTEM,
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
                defaultRole = prefs[Keys.DEFAULT_ROLE]
                    ?.let { runCatching { UserRole.valueOf(it) }.getOrNull() }
                    ?: UserRole.MEMBER_BUYER,
                defaultSensitivity = prefs[Keys.DEFAULT_SENSITIVITY]
                    ?.let { runCatching { RiskSensitivity.valueOf(it) }.getOrNull() }
                    ?: RiskSensitivity.BALANCED,
                outputLanguage = prefs[Keys.OUTPUT_LANGUAGE] ?: "English",
                customWatchlist = prefs[Keys.CUSTOM_WATCHLIST] ?: "",
                byokConfig = ByokConfig(
                    preset = currentPreset,
                    baseUrl = prefs[Keys.BYOK_BASE_URL] ?: currentPreset.defaultBaseUrl,
                    modelId = prefs[Keys.BYOK_MODEL_ID] ?: currentPreset.defaultModel,
                    apiKey = currentKey,
                    temperature = prefs[Keys.BYOK_TEMP] ?: 0.1f,
                    timeoutSeconds = prefs[Keys.BYOK_TIMEOUT_SEC] ?: 35
                )
            )

            val updated = transform(current)
            prefs[Keys.EXECUTION_MODE] = updated.executionMode.name
            prefs[Keys.FALLBACK_POLICY] = updated.fallbackPolicy.name
            prefs[Keys.REDACT_PII] = updated.redactPiiBeforeCloud
            prefs[Keys.INSPECT_BEFORE_CLOUD] = updated.inspectBeforeCloudSend
            prefs[Keys.CLOUD_CONSENT] = updated.cloudConsentGranted
            prefs[Keys.BIOMETRIC_LOCK] = updated.biometricLockEnabled
            prefs[Keys.BLOCK_SCREENSHOTS] = updated.blockScreenshotsEnabled
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.ONBOARDING_COMPLETED] = updated.onboardingCompleted
            prefs[Keys.DEFAULT_ROLE] = updated.defaultRole.name
            prefs[Keys.DEFAULT_SENSITIVITY] = updated.defaultSensitivity.name
            prefs[Keys.OUTPUT_LANGUAGE] = updated.outputLanguage
            prefs[Keys.CUSTOM_WATCHLIST] = updated.customWatchlist
            prefs[Keys.BYOK_PRESET] = updated.byokConfig.preset.name
            prefs[Keys.BYOK_BASE_URL] = updated.byokConfig.baseUrl
            prefs[Keys.BYOK_MODEL_ID] = updated.byokConfig.modelId
            prefs[Keys.BYOK_API_KEY_ENC] = if (updated.byokConfig.apiKey.isBlank()) {
                ""
            } else {
                KeystoreCrypto.encrypt(updated.byokConfig.apiKey)
            }
            prefs[Keys.BYOK_TEMP] = updated.byokConfig.temperature
            prefs[Keys.BYOK_TIMEOUT_SEC] = updated.byokConfig.timeoutSeconds
        }
    }
}
