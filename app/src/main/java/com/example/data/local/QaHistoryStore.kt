package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.qa.ContractQaAnswer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.qaHistoryDataStore by preferencesDataStore(name = "fineprint_qa_history")

class QaHistoryStore(private val context: Context) {

    private val keyHistoryJson = stringPreferencesKey("qa_history_json")

    val historyMapFlow: Flow<Map<String, List<ContractQaAnswer>>> = context.qaHistoryDataStore.data.map { prefs ->
        parseMap(prefs[keyHistoryJson].orEmpty())
    }

    suspend fun appendAnswer(contractId: String, answer: ContractQaAnswer) {
        context.qaHistoryDataStore.edit { prefs ->
            val map = parseMap(prefs[keyHistoryJson].orEmpty()).toMutableMap()
            val updated = (map[contractId].orEmpty() + answer).takeLast(30)
            map[contractId] = updated
            prefs[keyHistoryJson] = serializeMap(map)
        }
    }

    suspend fun clearHistory(contractId: String) {
        context.qaHistoryDataStore.edit { prefs ->
            val map = parseMap(prefs[keyHistoryJson].orEmpty()).toMutableMap()
            map.remove(contractId)
            prefs[keyHistoryJson] = serializeMap(map)
        }
    }

    private fun serializeMap(map: Map<String, List<ContractQaAnswer>>): String {
        val root = JSONObject()
        map.forEach { (contractId, items) ->
            val arr = JSONArray()
            items.forEach { qa ->
                val quotesArr = JSONArray().apply {
                    qa.supportingQuotes.forEach { put(it) }
                }
                arr.put(
                    JSONObject().apply {
                        put("question", qa.question)
                        put("answerText", qa.answerText)
                        put("supportingQuotes", quotesArr)
                        put("engineUsedLabel", qa.engineUsedLabel)
                        if (qa.fallbackNotice != null) {
                            put("fallbackNotice", qa.fallbackNotice)
                        }
                        put("timestampEpochMs", qa.timestampEpochMs)
                    }
                )
            }
            root.put(contractId, arr)
        }
        return root.toString()
    }

    private fun parseMap(raw: String): Map<String, List<ContractQaAnswer>> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val result = mutableMapOf<String, List<ContractQaAnswer>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val contractId = keys.next()
                val arr = root.optJSONArray(contractId) ?: continue
                val list = (0 until arr.length()).mapNotNull { idx ->
                    val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                    val quotesArr = obj.optJSONArray("supportingQuotes")
                    val quotes = buildList {
                        if (quotesArr != null) {
                            for (qIdx in 0 until quotesArr.length()) {
                                val q = quotesArr.optString(qIdx)
                                if (q.isNotBlank()) add(q)
                            }
                        }
                    }
                    ContractQaAnswer(
                        question = obj.optString("question", ""),
                        answerText = obj.optString("answerText", ""),
                        supportingQuotes = quotes,
                        engineUsedLabel = obj.optString("engineUsedLabel", "Offline Search"),
                        fallbackNotice = obj.optString("fallbackNotice").takeIf { it.isNotBlank() },
                        timestampEpochMs = obj.optLong("timestampEpochMs", 0L)
                    )
                }
                if (list.isNotEmpty()) {
                    result[contractId] = list
                }
            }
            result.toMap()
        }.getOrDefault(emptyMap())
    }
}
