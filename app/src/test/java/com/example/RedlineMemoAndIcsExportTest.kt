package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DemoContractSamples
import com.example.data.local.SavedContract
import com.example.domain.diff.ContractDiffEngine
import com.example.domain.diff.RedlineMemoExporter
import com.example.domain.diff.RedlineMemoOptions
import com.example.domain.export.IcsCalendarExporter
import com.example.domain.model.ContractType
import com.example.domain.model.EntityKind
import com.example.domain.model.ExtractedEntity
import com.example.domain.model.RiskSensitivity
import com.example.domain.model.UserRole
import com.example.domain.rules.DeterministicRulesEngine
import com.example.ui.screens.scan.hasClipboardTextReady
import com.example.ui.screens.scan.readClipboardPlainText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RedlineMemoAndIcsExportTest {

    @Test
    fun redlineMemoExporter_buildsStructuredMemoWithPiiRedactionAndDiffs() {
        val rawA = DemoContractSamples.RESIDENTIAL_LEASE +
            "\nContact tenant@example.com or 415-555-0182 for keys."
        val rawB = rawA
            .replace("automatic 12-month renewal", "month-to-month after term upon mutual written consent")
            .replace("non-refundable", "refundable within 21 days")

        val reportA = DeterministicRulesEngine.analyze(
            rawText = rawA,
            requestedType = ContractType.LEASE,
            userRole = UserRole.TENANT,
            sensitivity = RiskSensitivity.BALANCED
        )
        val reportB = DeterministicRulesEngine.analyze(
            rawText = rawB,
            requestedType = ContractType.LEASE,
            userRole = UserRole.TENANT,
            sensitivity = RiskSensitivity.BALANCED
        )

        val contractA = SavedContract(
            id = "a",
            title = "Apartment Lease v1",
            rawText = rawA,
            contractType = ContractType.LEASE,
            userRole = UserRole.TENANT,
            report = reportA,
            isSampleDemo = false,
            createdAtEpochMs = 1_700_000_000_000L,
            updatedAtEpochMs = 1_700_000_000_000L
        )
        val contractB = contractA.copy(
            id = "b",
            title = "Apartment Lease v2",
            rawText = rawB,
            report = reportB,
            updatedAtEpochMs = 1_700_000_100_000L
        )

        val comparison = ContractDiffEngine.compare(contractA, contractB)
        val redactedMemo = RedlineMemoExporter.buildMemo(
            comparison = comparison,
            options = RedlineMemoOptions(redactPii = true, includeClauseChanges = true, includeTextDiffs = true)
        )

        assertTrue(redactedMemo.contains("REDLINE COMPARISON MEMO"))
        assertTrue(redactedMemo.contains("Apartment Lease v1"))
        assertTrue(redactedMemo.contains("Apartment Lease v2"))
        assertTrue(redactedMemo.contains("LINE-BY-LINE WORDING DIFF"))
        assertTrue(redactedMemo.contains("not legal advice"))
        assertFalse("PII email must be masked when redactPii=true", redactedMemo.contains("tenant@example.com"))
        assertFalse("PII phone must be masked when redactPii=true", redactedMemo.contains("415-555-0182"))

        val diffDisabledMemo = RedlineMemoExporter.buildMemo(
            comparison = comparison,
            options = RedlineMemoOptions(redactPii = false, includeClauseChanges = true, includeTextDiffs = false)
        )
        assertFalse(diffDisabledMemo.contains("LINE-BY-LINE WORDING DIFF"))
    }

    @Test
    fun icsCalendarExporter_parsesDatesAndFormatsValidRfc5545Event() {
        val anchorMs = 1_760_000_000_000L // Oct 2025
        val utcFmt = SimpleDateFormat("yyyyMMdd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

        val isoTarget = IcsCalendarExporter.parseTargetDateEpochMs("2027-02-14", "", anchorMs)
        assertEquals("20270214", utcFmt.format(Date(isoTarget)))

        val slashTarget = IcsCalendarExporter.parseTargetDateEpochMs("03/15/2027", "", anchorMs)
        assertEquals("20270315", utcFmt.format(Date(slashTarget)))

        val namedTarget = IcsCalendarExporter.parseTargetDateEpochMs("Jan 20, 2027", "", anchorMs)
        assertEquals("20270120", utcFmt.format(Date(namedTarget)))

        val relTarget = IcsCalendarExporter.parseTargetDateEpochMs("45 days", "", anchorMs)
        assertEquals(anchorMs + (45L * 86_400_000L), relTarget)

        val entity = ExtractedEntity(
            label = "Cancellation Notice, Window",
            value = "2027-02-14",
            kind = EntityKind.DEADLINE,
            contextSnippet = "Must cancel before 2027-02-14; otherwise renews."
        )
        val ics = IcsCalendarExporter.buildIcsContent(
            contractTitle = "Metro Gym Membership",
            entity = entity,
            eventDateEpochMs = isoTarget,
            nowEpochMs = anchorMs,
            uid = "test-uid-123"
        )

        assertTrue(ics.contains("BEGIN:VCALENDAR\r\n"))
        assertTrue(ics.contains("BEGIN:VEVENT\r\n"))
        assertTrue(ics.contains("DTSTART;VALUE=DATE:20270214\r\n"))
        assertTrue(ics.contains("DTEND;VALUE=DATE:20270215\r\n"))
        assertTrue(ics.contains("SUMMARY:FinePrint Deadline: Cancellation Notice\\, Window (Metro Gym Membership)\r\n"))
        assertTrue(ics.contains("TRIGGER:-P3D\r\n"))
        assertTrue(ics.contains("END:VCALENDAR\r\n"))
    }

    @Test
    fun clipboardHelpers_detectAndReadPlainTextSafely() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cm = context.getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("Contract", "Tenant shall pay rent on the first of each month."))

        assertTrue(hasClipboardTextReady(context))
        assertEquals("Tenant shall pay rent on the first of each month.", readClipboardPlainText(context))
    }
}
