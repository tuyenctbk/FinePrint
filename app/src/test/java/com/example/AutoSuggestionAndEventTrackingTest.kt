package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppEngagementStore
import com.example.data.local.SuggestionUserResponse
import com.example.domain.engagement.AppEngagementMetrics
import com.example.domain.engagement.AppEventType
import com.example.domain.engagement.AutoSuggestionEngine
import com.example.domain.engagement.PromptLifecycleState
import com.example.domain.engagement.SuggestionDecision
import com.example.domain.engagement.SuggestionTriggerMoment
import com.example.domain.engagement.SuggestionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AutoSuggestionAndEventTrackingTest {

    private val dayMs = 86_400_000L
    private val hourMs = 3_600_000L
    private val baseNow = 1_760_000_000_000L

    private fun matureMetrics(): AppEngagementMetrics = AppEngagementMetrics(
        firstSeenEpochMs = baseNow - 7L * dayMs,
        lastSessionEpochMs = baseNow - hourMs,
        sessionCount = 6,
        distinctActiveDays = 5,
        lastActiveDayKey = "2025-10-10",
        successfulScansCount = 6,
        highValueActionsCount = 4
    )

    @Test
    fun appStart_neverShowsAnyAutoPopup_evenWithUpdateAndMatureUser() {
        val metrics = matureMetrics().copy(
            availableUpdateVersionCode = 99,
            availableUpdateVersionName = "2.5.0"
        )
        val decision = AutoSuggestionEngine.evaluate(
            metrics = metrics,
            moment = SuggestionTriggerMoment.APP_START,
            currentVersionCode = 1,
            nowEpochMs = baseNow,
            sessionPopupAlreadyShown = false,
            hasActiveBlockingUi = false
        )
        assertTrue(decision is SuggestionDecision.Suppressed)
    }

    @Test
    fun newUser_doesNotReceiveRateOrSharePopupsTooEarly() {
        val freshUser = AppEngagementMetrics(
            firstSeenEpochMs = baseNow - 2L * hourMs,
            sessionCount = 1,
            distinctActiveDays = 1,
            successfulScansCount = 1,
            highValueActionsCount = 1
        )
        val decision = AutoSuggestionEngine.evaluate(
            metrics = freshUser,
            moment = SuggestionTriggerMoment.POST_PDF_EXPORT,
            currentVersionCode = 1,
            nowEpochMs = baseNow,
            sessionPopupAlreadyShown = false
        )
        assertTrue(decision is SuggestionDecision.Suppressed)
    }

    @Test
    fun matureUser_getsRateAtPostPdfExport_neverAtVaultIdle() {
        val metrics = matureMetrics()

        val idleDecision = AutoSuggestionEngine.evaluate(
            metrics = metrics,
            moment = SuggestionTriggerMoment.RETURN_TO_VAULT_IDLE,
            currentVersionCode = 1,
            nowEpochMs = baseNow,
            sessionPopupAlreadyShown = false
        )
        assertTrue("Rate should not fire on idle without update", idleDecision is SuggestionDecision.Suppressed)

        val exportDecision = AutoSuggestionEngine.evaluate(
            metrics = metrics,
            moment = SuggestionTriggerMoment.POST_PDF_EXPORT,
            currentVersionCode = 1,
            nowEpochMs = baseNow,
            sessionPopupAlreadyShown = false
        )
        assertTrue(exportDecision is SuggestionDecision.Show)
        assertEquals(SuggestionType.RATE, (exportDecision as SuggestionDecision.Show).type)
    }

    @Test
    fun sessionCapAndSevenDayCooldown_preventRepeatedPopups() {
        val metrics = matureMetrics()

        // 1. Session already showed a popup -> blocked immediately
        val sameSession = AutoSuggestionEngine.evaluate(
            metrics = metrics,
            moment = SuggestionTriggerMoment.POST_PDF_EXPORT,
            currentVersionCode = 1,
            nowEpochMs = baseNow,
            sessionPopupAlreadyShown = true
        )
        assertTrue(sameSession is SuggestionDecision.Suppressed)

        // 2. Global 7-day cooldown after showing Rate -> Share blocked on Day +3
        val withinCooldown = metrics.copy(
            rateState = PromptLifecycleState(completed = true),
            lastAutoPopupShownEpochMs = baseNow - 3L * dayMs,
            recentPopupTimestampsEpochMs = listOf(baseNow - 3L * dayMs)
        )
        val day3 = AutoSuggestionEngine.evaluate(
            metrics = withinCooldown,
            moment = SuggestionTriggerMoment.POST_NEGOTIATE_SHARE,
            currentVersionCode = 1,
            nowEpochMs = baseNow,
            sessionPopupAlreadyShown = false
        )
        assertTrue(day3 is SuggestionDecision.Suppressed)

        // 3. After 8 days (past 7-day global cooldown & weekly cap) -> Share eligible
        val afterCooldown = withinCooldown.copy(
            lastAutoPopupShownEpochMs = baseNow - 8L * dayMs,
            recentPopupTimestampsEpochMs = listOf(baseNow - 8L * dayMs)
        )
        val day8 = AutoSuggestionEngine.evaluate(
            metrics = afterCooldown,
            moment = SuggestionTriggerMoment.POST_NEGOTIATE_SHARE,
            currentVersionCode = 1,
            nowEpochMs = baseNow,
            sessionPopupAlreadyShown = false
        )
        assertTrue(day8 is SuggestionDecision.Show)
        assertEquals(SuggestionType.SHARE, (day8 as SuggestionDecision.Show).type)
    }

    @Test
    fun rolling30DayCap_suppressesThirdPopupInMonth() {
        val metrics = matureMetrics().copy(
            rateState = PromptLifecycleState(completed = true),
            lastAutoPopupShownEpochMs = baseNow - 8L * dayMs,
            recentPopupTimestampsEpochMs = listOf(
                baseNow - 20L * dayMs,
                baseNow - 8L * dayMs
            )
        )
        val decision = AutoSuggestionEngine.evaluate(
            metrics = metrics,
            moment = SuggestionTriggerMoment.POST_NEGOTIATE_SHARE,
            currentVersionCode = 1,
            nowEpochMs = baseNow,
            sessionPopupAlreadyShown = false
        )
        assertTrue(decision is SuggestionDecision.Suppressed)
    }

    @Test
    fun recentFriction_suppressesRateAndShareFor24Hours() {
        val withRecentFailure = matureMetrics().copy(
            recentFrictionAtEpochMs = baseNow - 2L * hourMs
        )
        val decision = AutoSuggestionEngine.evaluate(
            metrics = withRecentFailure,
            moment = SuggestionTriggerMoment.POST_PDF_EXPORT,
            currentVersionCode = 1,
            nowEpochMs = baseNow,
            sessionPopupAlreadyShown = false
        )
        assertTrue(decision is SuggestionDecision.Suppressed)
    }

    @Test
    fun updateCandidate_respectsVersionSkip_andOutranksRateWhenValid() {
        val updateReady = matureMetrics().copy(
            availableUpdateVersionCode = 5,
            availableUpdateVersionName = "1.4.0"
        )
        val shown = AutoSuggestionEngine.evaluate(
            metrics = updateReady,
            moment = SuggestionTriggerMoment.POST_PDF_EXPORT,
            currentVersionCode = 4,
            nowEpochMs = baseNow,
            sessionPopupAlreadyShown = false
        )
        assertEquals(SuggestionType.UPDATE, (shown as SuggestionDecision.Show).type)

        // If user skipped v5, Update stays suppressed and falls back to eligible Rate
        val skippedV5 = updateReady.copy(skippedUpdateVersionCode = 5)
        val afterSkip = AutoSuggestionEngine.evaluate(
            metrics = skippedV5,
            moment = SuggestionTriggerMoment.POST_PDF_EXPORT,
            currentVersionCode = 4,
            nowEpochMs = baseNow,
            sessionPopupAlreadyShown = false
        )
        assertEquals(SuggestionType.RATE, (afterSkip as SuggestionDecision.Show).type)
    }

    @Test
    fun engagementStore_persistsEventsSessionDaysAndOptOutAfterTwoDefers() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = AppEngagementStore(context)
        store.clearEventLog()
        store.resetSuggestionCooldowns()

        // Two sessions on same day -> distinctActiveDays stays 1 after 2nd session
        val day1Morning = 1_760_000_000_000L
        val day1Evening = day1Morning + 4L * hourMs
        val day2Morning = day1Morning + dayMs

        val m1 = store.recordSessionStart(nowEpochMs = day1Morning)
        val m2 = store.recordSessionStart(nowEpochMs = day1Evening)
        val m3 = store.recordSessionStart(nowEpochMs = day2Morning)

        assertEquals(m1.distinctActiveDays, m2.distinctActiveDays)
        assertEquals(m2.distinctActiveDays + 1, m3.distinctActiveDays)

        store.recordEvent(AppEventType.SCAN_COMPLETED, source = "test", nowEpochMs = day2Morning + 1000L)
        val afterScan = store.recordEvent(AppEventType.PDF_REPORT_EXPORTED, source = "test", nowEpochMs = day2Morning + 2000L)
        assertTrue(afterScan.successfulScansCount >= 1)
        assertTrue(afterScan.highValueActionsCount >= 2)

        // Two defers on Rate -> permanently optedOut
        store.recordSuggestionResponse(SuggestionType.RATE, SuggestionUserResponse.DEFERRED, nowEpochMs = day2Morning + 3000L)
        val afterSecondDefer = store.recordSuggestionResponse(
            SuggestionType.RATE,
            SuggestionUserResponse.DEFERRED,
            nowEpochMs = day2Morning + 40L * dayMs
        )
        assertTrue(afterSecondDefer.rateState.optedOut)

        val events = store.eventsFlow.first()
        assertTrue(events.any { it.type == AppEventType.SCAN_COMPLETED })
        assertTrue(events.any { it.type == AppEventType.PDF_REPORT_EXPORTED })
        assertTrue(events.any { it.type == AppEventType.SUGGESTION_DEFERRED })

        store.clearEventLog()
        val cleared = store.eventsFlow.first()
        assertFalse(cleared.any { it.type == AppEventType.SCAN_COMPLETED })
    }
}
