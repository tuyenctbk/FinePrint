package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.engagement.AppEngagementMetrics
import com.example.domain.engagement.AppEventRecord
import com.example.domain.engagement.AppEventType
import com.example.domain.engagement.PromptLifecycleState
import com.example.domain.engagement.SuggestionPolicyConfig
import com.example.domain.engagement.SuggestionTriggerMoment
import com.example.domain.engagement.SuggestionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private val Context.engagementDataStore by preferencesDataStore(name = "fineprint_engagement_tracking")

enum class SuggestionUserResponse {
    ACCEPTED,
    DEFERRED,
    OPTED_OUT
}

class AppEngagementStore(private val context: Context) {

    private val keyMetricsJson = stringPreferencesKey("engagement_metrics_json")
    private val keyEventsJson = stringPreferencesKey("engagement_events_json")

    val metricsFlow: Flow<AppEngagementMetrics> = context.engagementDataStore.data.map { prefs ->
        parseMetrics(prefs[keyMetricsJson].orEmpty())
    }

    val eventsFlow: Flow<List<AppEventRecord>> = context.engagementDataStore.data.map { prefs ->
        parseEvents(prefs[keyEventsJson].orEmpty())
    }

    suspend fun recordSessionStart(nowEpochMs: Long = System.currentTimeMillis()): AppEngagementMetrics {
        var updatedMetrics = AppEngagementMetrics()
        context.engagementDataStore.edit { prefs ->
            val current = parseMetrics(prefs[keyMetricsJson].orEmpty())
            val dayKey = formatDayKey(nowEpochMs)
            val isNewDay = dayKey != current.lastActiveDayKey
            val firstSeen = if (current.firstSeenEpochMs > 0L) current.firstSeenEpochMs else nowEpochMs
            updatedMetrics = current.copy(
                firstSeenEpochMs = firstSeen,
                lastSessionEpochMs = nowEpochMs,
                sessionCount = current.sessionCount + 1,
                distinctActiveDays = if (isNewDay) current.distinctActiveDays + 1 else current.distinctActiveDays,
                lastActiveDayKey = dayKey
            )
            val events = appendEventToList(
                existing = parseEvents(prefs[keyEventsJson].orEmpty()),
                record = AppEventRecord(
                    id = nextEventId(),
                    type = AppEventType.APP_SESSION_START,
                    timestampEpochMs = nowEpochMs,
                    source = "lifecycle",
                    metadata = mapOf(
                        "session" to updatedMetrics.sessionCount.toString(),
                        "active_days" to updatedMetrics.distinctActiveDays.toString()
                    )
                )
            )
            prefs[keyMetricsJson] = serializeMetrics(updatedMetrics)
            prefs[keyEventsJson] = serializeEvents(events)
        }
        return updatedMetrics
    }

    suspend fun recordEvent(
        type: AppEventType,
        source: String = "",
        metadata: Map<String, String> = emptyMap(),
        nowEpochMs: Long = System.currentTimeMillis()
    ): AppEngagementMetrics {
        var updatedMetrics = AppEngagementMetrics()
        context.engagementDataStore.edit { prefs ->
            val current = parseMetrics(prefs[keyMetricsJson].orEmpty())
            val firstSeen = if (current.firstSeenEpochMs > 0L) current.firstSeenEpochMs else nowEpochMs
            val dayKey = formatDayKey(nowEpochMs)
            val isNewDay = dayKey != current.lastActiveDayKey
            updatedMetrics = current.copy(
                firstSeenEpochMs = firstSeen,
                distinctActiveDays = if (isNewDay) current.distinctActiveDays + 1 else current.distinctActiveDays,
                lastActiveDayKey = dayKey,
                successfulScansCount = if (type == AppEventType.SCAN_COMPLETED) {
                    current.successfulScansCount + 1
                } else {
                    current.successfulScansCount
                },
                highValueActionsCount = if (type.isHighValue) {
                    current.highValueActionsCount + 1
                } else {
                    current.highValueActionsCount
                },
                recentFrictionAtEpochMs = if (type.isFriction) {
                    nowEpochMs
                } else {
                    current.recentFrictionAtEpochMs
                }
            )
            val events = appendEventToList(
                existing = parseEvents(prefs[keyEventsJson].orEmpty()),
                record = AppEventRecord(
                    id = nextEventId(),
                    type = type,
                    timestampEpochMs = nowEpochMs,
                    source = source,
                    metadata = metadata
                )
            )
            prefs[keyMetricsJson] = serializeMetrics(updatedMetrics)
            prefs[keyEventsJson] = serializeEvents(events)
        }
        return updatedMetrics
    }

    suspend fun recordSuggestionShown(
        type: SuggestionType,
        moment: SuggestionTriggerMoment,
        reason: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): AppEngagementMetrics {
        var updatedMetrics = AppEngagementMetrics()
        context.engagementDataStore.edit { prefs ->
            val current = parseMetrics(prefs[keyMetricsJson].orEmpty())
            val rollingTimestamps = (current.recentPopupTimestampsEpochMs + nowEpochMs)
                .filter { nowEpochMs - it <= 30L * DAY_MS }
                .takeLast(20)

            updatedMetrics = when (type) {
                SuggestionType.UPDATE -> {
                    val targetVersion = current.availableUpdateVersionCode
                    val showsForVersion = if (current.promptedUpdateVersionCode == targetVersion) {
                        current.promptedUpdateVersionShows + 1
                    } else {
                        1
                    }
                    current.copy(
                        lastAutoPopupShownEpochMs = nowEpochMs,
                        recentPopupTimestampsEpochMs = rollingTimestamps,
                        updateState = current.updateState.copy(
                            shownCount = current.updateState.shownCount + 1,
                            lastShownEpochMs = nowEpochMs
                        ),
                        promptedUpdateVersionCode = targetVersion,
                        promptedUpdateVersionShows = showsForVersion
                    )
                }
                SuggestionType.RATE -> current.copy(
                    lastAutoPopupShownEpochMs = nowEpochMs,
                    recentPopupTimestampsEpochMs = rollingTimestamps,
                    rateState = current.rateState.copy(
                        shownCount = current.rateState.shownCount + 1,
                        lastShownEpochMs = nowEpochMs
                    )
                )
                SuggestionType.SHARE -> current.copy(
                    lastAutoPopupShownEpochMs = nowEpochMs,
                    recentPopupTimestampsEpochMs = rollingTimestamps,
                    shareState = current.shareState.copy(
                        shownCount = current.shareState.shownCount + 1,
                        lastShownEpochMs = nowEpochMs
                    )
                )
            }

            val events = appendEventToList(
                existing = parseEvents(prefs[keyEventsJson].orEmpty()),
                record = AppEventRecord(
                    id = nextEventId(),
                    type = AppEventType.SUGGESTION_SHOWN,
                    timestampEpochMs = nowEpochMs,
                    source = moment.name.lowercase(),
                    metadata = mapOf(
                        "suggestion" to type.name.lowercase(),
                        "reason" to reason.take(100)
                    )
                )
            )
            prefs[keyMetricsJson] = serializeMetrics(updatedMetrics)
            prefs[keyEventsJson] = serializeEvents(events)
        }
        return updatedMetrics
    }

    suspend fun recordSuggestionResponse(
        type: SuggestionType,
        response: SuggestionUserResponse,
        config: SuggestionPolicyConfig = SuggestionPolicyConfig(),
        nowEpochMs: Long = System.currentTimeMillis()
    ): AppEngagementMetrics {
        var updatedMetrics = AppEngagementMetrics()
        context.engagementDataStore.edit { prefs ->
            val current = parseMetrics(prefs[keyMetricsJson].orEmpty())
            updatedMetrics = when (type) {
                SuggestionType.UPDATE -> when (response) {
                    SuggestionUserResponse.ACCEPTED -> current.copy(
                        updateState = current.updateState.copy(
                            snoozedUntilEpochMs = nowEpochMs + (7L * DAY_MS)
                        )
                    )
                    SuggestionUserResponse.DEFERRED -> {
                        val nextDefer = current.updateState.deferredCount + 1
                        val skipVersion = if (nextDefer >= config.updateMaxShowsPerVersion) {
                            current.availableUpdateVersionCode
                        } else {
                            current.skippedUpdateVersionCode
                        }
                        current.copy(
                            skippedUpdateVersionCode = skipVersion,
                            updateState = current.updateState.copy(
                                deferredCount = nextDefer,
                                snoozedUntilEpochMs = nowEpochMs + (config.updateDeferSnoozeDays * DAY_MS)
                            )
                        )
                    }
                    SuggestionUserResponse.OPTED_OUT -> current.copy(
                        skippedUpdateVersionCode = current.availableUpdateVersionCode,
                        updateState = current.updateState.copy(
                            optedOut = current.availableUpdateVersionCode <= 0
                        )
                    )
                }

                SuggestionType.RATE -> when (response) {
                    SuggestionUserResponse.ACCEPTED -> current.copy(
                        rateState = current.rateState.copy(completed = true)
                    )
                    SuggestionUserResponse.DEFERRED -> {
                        val nextDefer = current.rateState.deferredCount + 1
                        current.copy(
                            rateState = current.rateState.copy(
                                deferredCount = nextDefer,
                                snoozedUntilEpochMs = nowEpochMs + (config.rateDeferSnoozeDays * DAY_MS),
                                optedOut = nextDefer >= config.rateMaxLifetimeShows
                            )
                        )
                    }
                    SuggestionUserResponse.OPTED_OUT -> current.copy(
                        rateState = current.rateState.copy(optedOut = true)
                    )
                }

                SuggestionType.SHARE -> when (response) {
                    SuggestionUserResponse.ACCEPTED -> current.copy(
                        shareState = current.shareState.copy(completed = true)
                    )
                    SuggestionUserResponse.DEFERRED -> {
                        val nextDefer = current.shareState.deferredCount + 1
                        current.copy(
                            shareState = current.shareState.copy(
                                deferredCount = nextDefer,
                                snoozedUntilEpochMs = nowEpochMs + (config.shareDeferSnoozeDays * DAY_MS),
                                optedOut = nextDefer >= config.shareMaxLifetimeShows
                            )
                        )
                    }
                    SuggestionUserResponse.OPTED_OUT -> current.copy(
                        shareState = current.shareState.copy(optedOut = true)
                    )
                }
            }

            val eventType = when (response) {
                SuggestionUserResponse.ACCEPTED -> AppEventType.SUGGESTION_ACCEPTED
                SuggestionUserResponse.DEFERRED -> AppEventType.SUGGESTION_DEFERRED
                SuggestionUserResponse.OPTED_OUT -> AppEventType.SUGGESTION_OPTED_OUT
            }
            val events = appendEventToList(
                existing = parseEvents(prefs[keyEventsJson].orEmpty()),
                record = AppEventRecord(
                    id = nextEventId(),
                    type = eventType,
                    timestampEpochMs = nowEpochMs,
                    source = "popup",
                    metadata = mapOf("suggestion" to type.name.lowercase())
                )
            )
            prefs[keyMetricsJson] = serializeMetrics(updatedMetrics)
            prefs[keyEventsJson] = serializeEvents(events)
        }
        return updatedMetrics
    }

    suspend fun reportAvailableUpdate(
        versionCode: Int,
        versionName: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        context.engagementDataStore.edit { prefs ->
            val current = parseMetrics(prefs[keyMetricsJson].orEmpty())
            val isNewDetection = versionCode > current.availableUpdateVersionCode
            val updated = current.copy(
                availableUpdateVersionCode = versionCode,
                availableUpdateVersionName = versionName
            )
            prefs[keyMetricsJson] = serializeMetrics(updated)
            if (isNewDetection) {
                val events = appendEventToList(
                    existing = parseEvents(prefs[keyEventsJson].orEmpty()),
                    record = AppEventRecord(
                        id = nextEventId(),
                        type = AppEventType.UPDATE_AVAILABLE_DETECTED,
                        timestampEpochMs = nowEpochMs,
                        source = "update_check",
                        metadata = mapOf(
                            "version_code" to versionCode.toString(),
                            "version_name" to versionName
                        )
                    )
                )
                prefs[keyEventsJson] = serializeEvents(events)
            }
        }
    }

    suspend fun clearEventLog() {
        context.engagementDataStore.edit { prefs ->
            prefs[keyEventsJson] = "[]"
        }
    }

    suspend fun resetSuggestionCooldowns() {
        context.engagementDataStore.edit { prefs ->
            val current = parseMetrics(prefs[keyMetricsJson].orEmpty())
            val reset = current.copy(
                recentFrictionAtEpochMs = 0L,
                lastAutoPopupShownEpochMs = 0L,
                recentPopupTimestampsEpochMs = emptyList(),
                updateState = PromptLifecycleState(),
                rateState = PromptLifecycleState(),
                shareState = PromptLifecycleState(),
                skippedUpdateVersionCode = 0,
                promptedUpdateVersionCode = 0,
                promptedUpdateVersionShows = 0
            )
            prefs[keyMetricsJson] = serializeMetrics(reset)
        }
    }

    private fun appendEventToList(
        existing: List<AppEventRecord>,
        record: AppEventRecord
    ): List<AppEventRecord> = (listOf(record) + existing).take(MAX_STORED_EVENTS)

    private fun nextEventId(): String = "evt_${UUID.randomUUID().toString().take(8)}"

    private fun formatDayKey(epochMs: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(epochMs))

    private fun serializeMetrics(m: AppEngagementMetrics): String {
        return JSONObject().apply {
            put("firstSeenEpochMs", m.firstSeenEpochMs)
            put("lastSessionEpochMs", m.lastSessionEpochMs)
            put("sessionCount", m.sessionCount)
            put("distinctActiveDays", m.distinctActiveDays)
            put("lastActiveDayKey", m.lastActiveDayKey)
            put("successfulScansCount", m.successfulScansCount)
            put("highValueActionsCount", m.highValueActionsCount)
            put("recentFrictionAtEpochMs", m.recentFrictionAtEpochMs)
            put("lastAutoPopupShownEpochMs", m.lastAutoPopupShownEpochMs)
            put("recentPopupTimestampsEpochMs", JSONArray().apply {
                m.recentPopupTimestampsEpochMs.forEach { put(it) }
            })
            put("updateState", serializePromptState(m.updateState))
            put("rateState", serializePromptState(m.rateState))
            put("shareState", serializePromptState(m.shareState))
            put("availableUpdateVersionCode", m.availableUpdateVersionCode)
            put("availableUpdateVersionName", m.availableUpdateVersionName)
            put("skippedUpdateVersionCode", m.skippedUpdateVersionCode)
            put("promptedUpdateVersionCode", m.promptedUpdateVersionCode)
            put("promptedUpdateVersionShows", m.promptedUpdateVersionShows)
        }.toString()
    }

    private fun serializePromptState(p: PromptLifecycleState): JSONObject = JSONObject().apply {
        put("shownCount", p.shownCount)
        put("lastShownEpochMs", p.lastShownEpochMs)
        put("deferredCount", p.deferredCount)
        put("snoozedUntilEpochMs", p.snoozedUntilEpochMs)
        put("optedOut", p.optedOut)
        put("completed", p.completed)
    }

    private fun parseMetrics(raw: String): AppEngagementMetrics {
        if (raw.isBlank()) return AppEngagementMetrics()
        return runCatching {
            val o = JSONObject(raw)
            val tsArr = o.optJSONArray("recentPopupTimestampsEpochMs")
            val timestamps = buildList {
                if (tsArr != null) {
                    for (i in 0 until tsArr.length()) {
                        add(tsArr.optLong(i))
                    }
                }
            }
            AppEngagementMetrics(
                firstSeenEpochMs = o.optLong("firstSeenEpochMs", 0L),
                lastSessionEpochMs = o.optLong("lastSessionEpochMs", 0L),
                sessionCount = o.optInt("sessionCount", 0),
                distinctActiveDays = o.optInt("distinctActiveDays", 0),
                lastActiveDayKey = o.optString("lastActiveDayKey", ""),
                successfulScansCount = o.optInt("successfulScansCount", 0),
                highValueActionsCount = o.optInt("highValueActionsCount", 0),
                recentFrictionAtEpochMs = o.optLong("recentFrictionAtEpochMs", 0L),
                lastAutoPopupShownEpochMs = o.optLong("lastAutoPopupShownEpochMs", 0L),
                recentPopupTimestampsEpochMs = timestamps,
                updateState = parsePromptState(o.optJSONObject("updateState")),
                rateState = parsePromptState(o.optJSONObject("rateState")),
                shareState = parsePromptState(o.optJSONObject("shareState")),
                availableUpdateVersionCode = o.optInt("availableUpdateVersionCode", 0),
                availableUpdateVersionName = o.optString("availableUpdateVersionName", ""),
                skippedUpdateVersionCode = o.optInt("skippedUpdateVersionCode", 0),
                promptedUpdateVersionCode = o.optInt("promptedUpdateVersionCode", 0),
                promptedUpdateVersionShows = o.optInt("promptedUpdateVersionShows", 0)
            )
        }.getOrDefault(AppEngagementMetrics())
    }

    private fun parsePromptState(o: JSONObject?): PromptLifecycleState {
        if (o == null) return PromptLifecycleState()
        return PromptLifecycleState(
            shownCount = o.optInt("shownCount", 0),
            lastShownEpochMs = o.optLong("lastShownEpochMs", 0L),
            deferredCount = o.optInt("deferredCount", 0),
            snoozedUntilEpochMs = o.optLong("snoozedUntilEpochMs", 0L),
            optedOut = o.optBoolean("optedOut", false),
            completed = o.optBoolean("completed", false)
        )
    }

    private fun serializeEvents(list: List<AppEventRecord>): String {
        val arr = JSONArray()
        list.forEach { evt ->
            val metaObj = JSONObject().apply {
                evt.metadata.forEach { (k, v) -> put(k, v) }
            }
            arr.put(
                JSONObject().apply {
                    put("id", evt.id)
                    put("type", evt.type.name)
                    put("timestampEpochMs", evt.timestampEpochMs)
                    put("source", evt.source)
                    put("metadata", metaObj)
                }
            )
        }
        return arr.toString()
    }

    private fun parseEvents(raw: String): List<AppEventRecord> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val type = runCatching { AppEventType.valueOf(obj.optString("type")) }.getOrNull()
                    ?: return@mapNotNull null
                val metaObj = obj.optJSONObject("metadata")
                val metaMap = buildMap {
                    if (metaObj != null) {
                        val keys = metaObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            put(k, metaObj.optString(k))
                        }
                    }
                }
                AppEventRecord(
                    id = obj.optString("id", "evt_$idx"),
                    type = type,
                    timestampEpochMs = obj.optLong("timestampEpochMs", 0L),
                    source = obj.optString("source", ""),
                    metadata = metaMap
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val DAY_MS = 86_400_000L
        private const val MAX_STORED_EVENTS = 150
    }
}
