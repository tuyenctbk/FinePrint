package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.ContractType
import com.example.domain.model.CustomPlaybookSnippet
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.customSnippetsDataStore by preferencesDataStore(name = "fineprint_custom_snippets")

class CustomSnippetsStore(private val context: Context) {

    private val keySnippetsJson = stringPreferencesKey("custom_snippets_json")

    val snippetsFlow: Flow<List<CustomPlaybookSnippet>> = context.customSnippetsDataStore.data.map { prefs ->
        parseSnippets(prefs[keySnippetsJson].orEmpty())
    }

    suspend fun saveSnippet(snippet: CustomPlaybookSnippet) {
        context.customSnippetsDataStore.edit { prefs ->
            val current = parseSnippets(prefs[keySnippetsJson].orEmpty()).toMutableList()
            current.removeAll { it.id == snippet.id }
            current.add(0, snippet)
            prefs[keySnippetsJson] = serializeSnippets(current)
        }
    }

    suspend fun deleteSnippet(snippetId: String) {
        context.customSnippetsDataStore.edit { prefs ->
            val updated = parseSnippets(prefs[keySnippetsJson].orEmpty()).filterNot { it.id == snippetId }
            prefs[keySnippetsJson] = serializeSnippets(updated)
        }
    }

    private fun serializeSnippets(snippets: List<CustomPlaybookSnippet>): String {
        val arr = JSONArray()
        snippets.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("title", s.title)
                    put("contractType", s.contractType.name)
                    put("clauseText", s.clauseText)
                    put("note", s.note)
                }
            )
        }
        return arr.toString()
    }

    private fun parseSnippets(raw: String): List<CustomPlaybookSnippet> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val title = obj.optString("title").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val clauseText = obj.optString("clauseText").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                CustomPlaybookSnippet(
                    id = id,
                    title = title,
                    contractType = runCatching { ContractType.valueOf(obj.optString("contractType")) }
                        .getOrDefault(ContractType.OTHER),
                    clauseText = clauseText,
                    note = obj.optString("note", "")
                )
            }
        }.getOrDefault(emptyList())
    }
}
