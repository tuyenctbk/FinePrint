package com.example

import com.example.data.local.SavedContract
import com.example.domain.backup.EncryptedVaultBackup
import com.example.domain.model.ContractLifecycleStatus
import com.example.domain.model.ContractReport
import com.example.domain.model.ContractType
import com.example.domain.model.OverallRiskLevel
import com.example.domain.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EncryptedVaultBackupRobolectricTest {

    @Test
    fun encryptedVaultBackup_roundTripsLifecycleStatusAndRejectsWrongPassphrase() {
        val original = SavedContract(
            id = "bk1",
            title = "Signed Studio Lease",
            rawText = "Monthly rent is \$2,100.",
            contractType = ContractType.LEASE,
            userRole = UserRole.TENANT,
            report = ContractReport(
                overallRiskLevel = OverallRiskLevel.LOW,
                detectedType = ContractType.LEASE,
                plainEnglishSummary = "Clean lease draft.",
                findings = emptyList(),
                entities = emptyList(),
                engineUsedLabel = "Rules",
                lifecycleStatus = ContractLifecycleStatus.SIGNED
            ),
            isSampleDemo = false,
            createdAtEpochMs = 100L,
            updatedAtEpochMs = 200L,
            isPinned = true
        )

        val encrypted = EncryptedVaultBackup.encryptContracts(listOf(original), "strongPass!1")
        assertFalse("Ciphertext should not leak title in plaintext", encrypted.contains("Signed Studio Lease"))

        val restoredResult = EncryptedVaultBackup.decryptContracts(encrypted, "strongPass!1")
        assertTrue("Valid passphrase should decrypt successfully", restoredResult.isSuccess)
        val restored = restoredResult.getOrThrow()
        assertEquals(1, restored.size)
        assertEquals("Signed Studio Lease", restored[0].title)
        assertEquals(ContractLifecycleStatus.SIGNED, restored[0].report.lifecycleStatus)
        assertTrue("Pinned state should round-trip through encrypted backup", restored[0].isPinned)

        val wrongResult = EncryptedVaultBackup.decryptContracts(encrypted, "wrongPassword")
        assertTrue("Wrong passphrase should fail decryption", wrongResult.isFailure)
    }

    @Test(expected = IllegalArgumentException::class)
    fun encryptedVaultBackup_rejectsShortPassphrase() {
        EncryptedVaultBackup.encryptContracts(emptyList(), "123")
    }
}
