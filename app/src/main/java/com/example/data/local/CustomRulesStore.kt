package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.CustomRedFlagRule
import com.example.domain.model.FindingSeverity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.customRulesDataStore by preferencesDataStore(name = "fineprint_custom_rules")

class CustomRulesStore(private val context: Context) {

    private val keyRulesJson = stringPreferencesKey("custom_rules_json")

    val rulesFlow: Flow<List<CustomRedFlagRule>> = context.customRulesDataStore.data.map { prefs ->
        parseRules(prefs[keyRulesJson].orEmpty())
    }

    suspend fun saveRule(rule: CustomRedFlagRule) {
        context.customRulesDataStore.edit { prefs ->
            val current = parseRules(prefs[keyRulesJson].orEmpty()).toMutableList()
            current.removeAll { it.id == rule.id }
            current.add(0, rule)
            prefs[keyRulesJson] = serializeRules(current)
        }
    }

    suspend fun toggleRule(ruleId: String, enabled: Boolean) {
        context.customRulesDataStore.edit { prefs ->
            val updated = parseRules(prefs[keyRulesJson].orEmpty()).map { r ->
                if (r.id == ruleId) r.copy(enabled = enabled) else r
            }
            prefs[keyRulesJson] = serializeRules(updated)
        }
    }

    suspend fun deleteRule(ruleId: String) {
        context.customRulesDataStore.edit { prefs ->
            val updated = parseRules(prefs[keyRulesJson].orEmpty()).filterNot { it.id == ruleId }
            prefs[keyRulesJson] = serializeRules(updated)
        }
    }

    private fun serializeRules(rules: List<CustomRedFlagRule>): String {
        val arr = JSONArray()
        rules.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("title", r.title)
                    put("keywordsCsv", r.keywordsCsv)
                    put("severity", r.severity.name)
                    put("suggestedPushback", r.suggestedPushback)
                    put("enabled", r.enabled)
                }
            )
        }
        return arr.toString()
    }

    private fun parseRules(raw: String): List<CustomRedFlagRule> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                CustomRedFlagRule(
                    id = id,
                    title = obj.optString("title", "Custom Rule"),
                    keywordsCsv = obj.optString("keywordsCsv", ""),
                    severity = runCatching { FindingSeverity.valueOf(obj.optString("severity")) }
                        .getOrDefault(FindingSeverity.RED_FLAG),
                    suggestedPushback = obj.optString("suggestedPushback", ""),
                    enabled = obj.optBoolean("enabled", true)
                )
            }
        }.getOrDefault(emptyList())
    }
}
