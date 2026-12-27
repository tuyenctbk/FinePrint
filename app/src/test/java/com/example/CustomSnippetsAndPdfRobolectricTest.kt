package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CustomSnippetsStore
import com.example.data.local.TestContractSamples
import com.example.data.local.SavedContract
import com.example.domain.export.PdfAuditReportExporter
import com.example.domain.model.ClauseTriageStatus
import com.example.domain.model.ContractType
import com.example.domain.model.CustomPlaybookSnippet
import com.example.domain.model.RiskSensitivity
import com.example.domain.model.UserRole
import com.example.domain.readiness.ReadinessVerdict
import com.example.domain.rules.DeterministicRulesEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CustomSnippetsAndPdfRobolectricTest {

    @Test
    fun customSnippetsStore_savesPersistsAndDeletesSnippets() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = CustomSnippetsStore(context)

        val snippetA = CustomPlaybookSnippet(
            id = "snip_lease_1",
            title = "24-Hour Entry Notice",
            contractType = ContractType.LEASE,
            clauseText = "Landlord shall give 24 hours email notice prior to entry.",
            note = "Always require"
        )
        val snippetB = CustomPlaybookSnippet(
            id = "snip_sow_1",
            title = "Net 15 Invoicing",
            contractType = ContractType.FREELANCE,
            clauseText = "Undisputed invoices are due Net 15.",
            note = ""
        )

        store.saveSnippet(snippetA)
        store.saveSnippet(snippetB)

        val saved = store.snippetsFlow.first()
        assertTrue(saved.any { it.id == "snip_lease_1" && it.contractType == ContractType.LEASE })
        assertTrue(saved.any { it.id == "snip_sow_1" && it.clauseText.contains("Net 15") })

        store.deleteSnippet("snip_lease_1")
        val remaining = store.snippetsFlow.first()
        assertFalse(remaining.any { it.id == "snip_lease_1" })
        assertTrue(remaining.any { it.id == "snip_sow_1" })
    }

    @Test
    fun pdfAuditReportExporter_buildsReadinessRedactedContentAndFairRewrites() {
        val raw = TestContractSamples.RESIDENTIAL_LEASE
        val baseReport = DeterministicRulesEngine.analyze(
            rawText = raw,
            requestedType = ContractType.LEASE,
            userRole = UserRole.TENANT,
            sensitivity = RiskSensitivity.BALANCED
        )
        val annotatedFindings = baseReport.findings.mapIndexed { idx, finding ->
            if (idx == 0) {
                finding.copy(
                    userNote = "Call Taylor at 415-555-0194 before signing.",
                    triageStatus = ClauseTriageStatus.NEGOTIATING
                )
            } else {
                finding
            }
        }
        val contract = SavedContract(
            id = "pdf_test_lease",
            title = "Oakwood Residential Lease",
            rawText = raw,
            contractType = ContractType.LEASE,
            userRole = UserRole.TENANT,
            report = baseReport.copy(findings = annotatedFindings),
            isSampleDemo = false,
            createdAtEpochMs = 1_700_000_000_000L,
            updatedAtEpochMs = 1_700_000_000_000L
        )

        val withRewrites = PdfAuditReportExporter.buildReportContent(
            contract = contract,
            redactPii = true,
            includeTriageNotes = true,
            includeFairRewrites = true
        )
        assertEquals(ReadinessVerdict.DO_NOT_SIGN, withRewrites.readiness.verdict)
        assertTrue(withRewrites.readiness.score < 60)
        assertTrue("Expected fair rewrites when enabled", withRewrites.findings.any { it.fairRewrite != null })
        val firstNote = withRewrites.findings.first().personalNote
        assertNotNull(firstNote)
        assertFalse("Phone in triage note should be redacted", firstNote!!.contains("415-555-0194"))

        val withoutRewritesOrNotes = PdfAuditReportExporter.buildReportContent(
            contract = contract,
            redactPii = false,
            includeTriageNotes = false,
            includeFairRewrites = false
        )
        assertTrue(withoutRewritesOrNotes.findings.all { it.fairRewrite == null })
        assertTrue(withoutRewritesOrNotes.findings.all { it.personalNote == null })
    }
}
