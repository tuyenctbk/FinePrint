package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.deadlinesDataStore by preferencesDataStore(name = "fineprint_deadlines")

data class DeadlineReminder(
    val id: String,
    val contractId: String,
    val contractTitle: String,
    val label: String,
    val valueText: String,
    val triggerAtEpochMs: Long,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

class DeadlineReminderStore(private val context: Context) {

    private val keyRemindersJson = stringPreferencesKey("deadline_reminders_json")

    val remindersFlow: Flow<List<DeadlineReminder>> = context.deadlinesDataStore.data.map { prefs ->
        val raw = prefs[keyRemindersJson].orEmpty()
        parseReminders(raw).sortedBy { it.triggerAtEpochMs }
    }

    suspend fun addOrUpdate(reminder: DeadlineReminder) {
        context.deadlinesDataStore.edit { prefs ->
            val current = parseReminders(prefs[keyRemindersJson].orEmpty()).toMutableList()
            current.removeAll { it.id == reminder.id }
            current.add(reminder)
            prefs[keyRemindersJson] = serializeReminders(current)
        }
    }

    suspend fun remove(reminderId: String) {
        context.deadlinesDataStore.edit { prefs ->
            val updated = parseReminders(prefs[keyRemindersJson].orEmpty())
                .filterNot { it.id == reminderId }
            prefs[keyRemindersJson] = serializeReminders(updated)
        }
    }

    private fun serializeReminders(list: List<DeadlineReminder>): String {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("contractId", r.contractId)
                    put("contractTitle", r.contractTitle)
                    put("label", r.label)
                    put("valueText", r.valueText)
                    put("triggerAtEpochMs", r.triggerAtEpochMs)
                    put("createdAtEpochMs", r.createdAtEpochMs)
                }
            )
        }
        return arr.toString()
    }

    private fun parseReminders(raw: String): List<DeadlineReminder> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                DeadlineReminder(
                    id = obj.optString("id"),
                    contractId = obj.optString("contractId"),
                    contractTitle = obj.optString("contractTitle"),
                    label = obj.optString("label"),
                    valueText = obj.optString("valueText"),
                    triggerAtEpochMs = obj.optLong("triggerAtEpochMs"),
                    createdAtEpochMs = obj.optLong("createdAtEpochMs")
                ).takeIf { it.id.isNotBlank() }
            }
        }.getOrDefault(emptyList())
    }
}
