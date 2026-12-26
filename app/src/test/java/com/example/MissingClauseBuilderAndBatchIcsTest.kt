package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DeadlineReminder
import com.example.domain.export.IcsCalendarExporter
import com.example.domain.model.ClauseFinding
import com.example.domain.model.FindingSeverity
import com.example.domain.model.FindingSource
import com.example.domain.model.UserRole
import com.example.domain.redline.ClauseRedlineEngine
import com.example.domain.redline.ContractRevisionEngine
import com.example.ui.mergeScanDraftText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MissingClauseBuilderAndBatchIcsTest {

    private fun sampleMissingFinding(
        id: String,
        title: String,
        pushback: String = "Add explicit terms."
    ) = ClauseFinding(
        id = id,
        title = title,
        severity = FindingSeverity.MISSING_CLAUSE,
        category = "Missing Protection",
        plainEnglishExplanation = "Missing safeguard.",
        whyItMatters = "Matters before signing.",
        exactQuote = "",
        quoteVerified = false,
        suggestedPushback = pushback,
        source = FindingSource.DETERMINISTIC_RULE
    )

    @Test
    fun `missing safeguard generator produces specific protective clauses for each missing type`() {
        val lateFeeMissing = sampleMissingFinding("missing_late_fee", "No Late-Payment Protection for Contractor")
        val lateFeeClause = ClauseRedlineEngine.generateRedline(lateFeeMissing, UserRole.FREELANCER)
        assertTrue(lateFeeClause.fairRewrite.contains("1.5%"))
        assertTrue(lateFeeClause.fairRewrite.contains("pause services", ignoreCase = true))

        val depositMissing = sampleMissingFinding("missing_deposit_return", "No Clear Security Deposit Return Timeline")
        val depositClause = ClauseRedlineEngine.generateRedline(depositMissing, UserRole.TENANT)
        assertTrue(depositClause.fairRewrite.contains("twenty-one (21) days"))

        val ipMissing = sampleMissingFinding("missing_prior_ip_schedule", "No Prior Inventions / Side-Project Schedule")
        val ipClause = ClauseRedlineEngine.generateRedline(ipMissing, UserRole.EMPLOYEE)
        assertTrue(ipClause.fairRewrite.contains("Exhibit A"))
    }

    @Test
    fun `appending second missing safeguard reuses existing addenda section without duplicating header`() {
        val first = sampleMissingFinding("missing_deposit_return", "No Clear Security Deposit Return Timeline")
        val second = sampleMissingFinding("missing_entry_notice", "No Advance Notice Rule for Landlord Entry")

        val v2 = ContractRevisionEngine.buildRevisedDraft(
            originalText = "Monthly rent is $2,000 due on the 1st.",
            contractTitle = "Oak Lease",
            userRole = UserRole.TENANT,
            findingsToApply = listOf(first)
        )
        assertTrue(v2.revisedText.contains("--- PROPOSED PROTECTIVE ADDENDA ---"))
        assertTrue(v2.revisedText.contains("1. No Clear Security Deposit Return Timeline"))

        val v3 = ContractRevisionEngine.buildRevisedDraft(
            originalText = v2.revisedText,
            contractTitle = v2.suggestedTitle,
            userRole = UserRole.TENANT,
            findingsToApply = listOf(second)
        )
        assertEquals("Oak Lease (v3)", v3.suggestedTitle)
        assertEquals(1, "--- PROPOSED PROTECTIVE ADDENDA ---".toRegex().findAll(v3.revisedText).count())
        assertTrue(v3.revisedText.contains("2. No Advance Notice Rule for Landlord Entry"))
    }

    @Test
    fun `mergeScanDraftText cleanly appends extra pages without erasing initial draft`() {
        val replaced = mergeScanDraftText("Old Page 1", "New Page 1", append = false)
        assertEquals("New Page 1", replaced)

        val appended = mergeScanDraftText("Page 1 clauses.", "Page 2 arbitration notice.", append = true)
        assertTrue(appended.startsWith("Page 1 clauses."))
        assertTrue(appended.contains("--- Appended Page / File ---"))
        assertTrue(appended.endsWith("Page 2 arbitration notice."))
    }

    @Test
    fun `batch ICS builder outputs sorted multi-event calendar with VALARM`() {
        val now = 1_767_225_600_000L // Jan 1, 2026 UTC
        val r1 = DeadlineReminder(
            id = "r_later",
            contractId = "c2",
            contractTitle = "Gym Membership",
            label = "Annual Fee Opt-Out",
            valueText = "Email cancel@gym.test",
            triggerAtEpochMs = now + (20L * 86_400_000L)
        )
        val r2 = DeadlineReminder(
            id = "r_sooner",
            contractId = "c1",
            contractTitle = "Oak Lease",
            label = "Renewal Notice",
            valueText = "30 days written notice",
            triggerAtEpochMs = now + (5L * 86_400_000L)
        )

        val ics = IcsCalendarExporter.buildBatchIcsContent(listOf(r1, r2), nowEpochMs = now)
        assertTrue(ics.contains("BEGIN:VCALENDAR"))
        assertEquals(2, "BEGIN:VEVENT".toRegex().findAll(ics).count())
        assertEquals(2, "BEGIN:VALARM".toRegex().findAll(ics).count())
        assertTrue(ics.indexOf("r_sooner@fineprint.local") < ics.indexOf("r_later@fineprint.local"))
        assertFalse(ics.contains("UID:@"))
    }

    @Test
    fun `batch ICS exporter writes shared calendar file in Robolectric context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val rem = DeadlineReminder(
            id = "custom_1",
            contractId = "general",
            contractTitle = "General Reminder",
            label = "Domain Renewal",
            valueText = "Verify rate before auto-renew",
            triggerAtEpochMs = System.currentTimeMillis() + (14L * 86_400_000L)
        )
        val result = IcsCalendarExporter.exportBatchToCacheAndShare(context, listOf(rem))
        assertTrue(result.isSuccess)
        val outFile = File(File(context.cacheDir, "shared"), "fineprint_all_deadlines.ics")
        assertTrue(outFile.exists())
        val content = outFile.readText()
        assertTrue(content.contains("Domain Renewal"))
    }
}
