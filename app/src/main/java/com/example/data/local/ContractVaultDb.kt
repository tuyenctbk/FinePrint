package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.domain.model.ClauseTriageStatus
import com.example.domain.model.ContractLifecycleStatus
import com.example.domain.model.ContractReport
import com.example.domain.model.ContractType
import com.example.domain.model.RiskSensitivity
import com.example.domain.model.UserRole
import com.example.domain.privacy.LocalPiiRedactor
import com.example.domain.rules.DeterministicRulesEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "contracts")
data class ContractEntity(
    @PrimaryKey val id: String,
    val title: String,
    val rawText: String,
    val contractType: String,
    val userRole: String,
    val reportJson: String,
    val isSampleDemo: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val isPinned: Boolean = false
)

data class SavedContract(
    val id: String,
    val title: String,
    val rawText: String,
    val contractType: ContractType,
    val userRole: UserRole,
    val report: ContractReport,
    val isSampleDemo: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val isPinned: Boolean = false
)

@Dao
interface ContractDao {
    @Query("SELECT * FROM contracts ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<ContractEntity>>

    @Query("SELECT * FROM contracts WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<ContractEntity?>

    @Query("SELECT * FROM contracts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ContractEntity?

    @Query("SELECT COUNT(*) FROM contracts")
    suspend fun countAll(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ContractEntity)

    @Query("DELETE FROM contracts WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(entities = [ContractEntity::class], version = 2, exportSchema = false)
abstract class FinePrintDatabase : RoomDatabase() {
    abstract fun contractDao(): ContractDao

    companion object {
        @Volatile
        private var INSTANCE: FinePrintDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE contracts ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): FinePrintDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FinePrintDatabase::class.java,
                    "fineprint_local_vault.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

class VaultRepository(private val dao: ContractDao) {

    val allContracts: Flow<List<SavedContract>> = dao.observeAll().map { list ->
        list.mapNotNull { it.toDomainOrNull() }
    }

    fun observeContract(id: String): Flow<SavedContract?> = dao.observeById(id).map { it?.toDomainOrNull() }

    suspend fun saveContract(contract: SavedContract) {
        dao.upsert(
            ContractEntity(
                id = contract.id,
                title = contract.title,
                rawText = contract.rawText,
                contractType = contract.contractType.name,
                userRole = contract.userRole.name,
                reportJson = ReportJsonSerializer.toJson(contract.report),
                isSampleDemo = contract.isSampleDemo,
                createdAtEpochMs = contract.createdAtEpochMs,
                updatedAtEpochMs = System.currentTimeMillis(),
                isPinned = contract.isPinned
            )
        )
    }

    suspend fun getContract(id: String): SavedContract? = dao.getById(id)?.toDomainOrNull()

    suspend fun deleteContract(id: String) {
        dao.deleteById(id)
    }

    suspend fun renameContract(contract: SavedContract, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        saveContract(
            contract.copy(
                title = clean,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun togglePin(contract: SavedContract) {
        saveContract(
            contract.copy(
                isPinned = !contract.isPinned,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun flagFindingInContract(contract: SavedContract, findingId: String) {
        val updatedFindings = contract.report.findings.map { f ->
            if (f.id == findingId) f.copy(isFlaggedByUser = true) else f
        }
        saveContract(contract.copy(report = contract.report.copy(findings = updatedFindings)))
    }

    suspend fun updateFindingTriage(
        contract: SavedContract,
        findingId: String,
        newStatus: ClauseTriageStatus
    ) {
        val updatedFindings = contract.report.findings.map { f ->
            if (f.id == findingId) f.copy(triageStatus = newStatus) else f
        }
        saveContract(
            contract.copy(
                report = contract.report.copy(findings = updatedFindings),
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateFindingNote(
        contract: SavedContract,
        findingId: String,
        note: String
    ) {
        val updatedFindings = contract.report.findings.map { f ->
            if (f.id == findingId) f.copy(userNote = note.trim()) else f
        }
        saveContract(
            contract.copy(
                report = contract.report.copy(findings = updatedFindings),
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateLifecycleStatus(
        contract: SavedContract,
        newStatus: ContractLifecycleStatus
    ) {
        saveContract(
            contract.copy(
                report = contract.report.copy(lifecycleStatus = newStatus),
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    /**
     * Seeds realistic bundled demo contracts on first run so users (and Play reviewers)
     * can test red-flag highlights, PII redaction, AI deep scan, and fallback modes immediately.
     */
    suspend fun seedDemoContractsIfEmpty() {
        if (dao.countAll() > 0) return

        val now = System.currentTimeMillis()
        val demos = listOf(
            Triple(
                "demo_gym_contract",
                "Apex Fitness 24-Month Membership",
                DemoContractSamples.GYM_MEMBERSHIP
            ) to Pair(ContractType.GYM, UserRole.MEMBER_BUYER),
            Triple(
                "demo_freelance_sow",
                "NovaCorp Freelance & IP Agreement",
                DemoContractSamples.FREELANCE_AGREEMENT
            ) to Pair(ContractType.FREELANCE, UserRole.FREELANCER),
            Triple(
                "demo_apartment_lease",
                "Oakwood Apartments Residential Lease",
                DemoContractSamples.RESIDENTIAL_LEASE
            ) to Pair(ContractType.LEASE, UserRole.TENANT)
        )

        demos.forEachIndexed { index, (info, meta) ->
            val (id, title, text) = info
            val (type, role) = meta
            val redaction = LocalPiiRedactor.redact(text)
            val report = DeterministicRulesEngine.analyze(
                rawText = text,
                requestedType = type,
                userRole = role,
                sensitivity = RiskSensitivity.BALANCED,
                redactedCount = redaction.items.size
            )
            saveContract(
                SavedContract(
                    id = id,
                    title = title,
                    rawText = text,
                    contractType = type,
                    userRole = role,
                    report = report,
                    isSampleDemo = true,
                    createdAtEpochMs = now - (index * 60_000L),
                    updatedAtEpochMs = now - (index * 60_000L)
                )
            )
        }
    }

    private fun ContractEntity.toDomainOrNull(): SavedContract? = runCatching {
        SavedContract(
            id = id,
            title = title,
            rawText = rawText,
            contractType = runCatching { ContractType.valueOf(contractType) }.getOrDefault(ContractType.OTHER),
            userRole = runCatching { UserRole.valueOf(userRole) }.getOrDefault(UserRole.MEMBER_BUYER),
            report = ReportJsonSerializer.fromJson(reportJson),
            isSampleDemo = isSampleDemo,
            createdAtEpochMs = createdAtEpochMs,
            updatedAtEpochMs = updatedAtEpochMs,
            isPinned = isPinned
        )
    }.getOrNull()
}

object DemoContractSamples {
    val GYM_MEMBERSHIP = """
APEX FITNESS CLUB — 24-MONTH PREMIER MEMBERSHIP AGREEMENT
Member: Alex Morgan | Email: alex.morgan@example.com | Phone: (555) 234-8910
Address: 420 Cedar Avenue, Apt 4B | Account No: 9988112233

1. DUES & FEES: Member agrees to pay $69.00/month plus a non-refundable initiation fee of $99.00 and an annual enhancement fee of $79.00 billed every October 1, 2026. Apex Fitness reserves the right to increase fees or dues at its sole discretion with 15 days notice.

2. AUTOMATIC RENEWAL & CANCELLATION: This agreement begins November 1, 2026 and shall automatically renew for successive 12 months terms unless Member delivers written cancellation notice via certified mail at least 60 days prior to the renewal date. Email or phone cancellations are not valid.

3. EARLY EXIT PENALTY: Terminating prior to the end of the commitment triggers an early termination fee equal to 50% of the remaining balance of the contract (up to $828.00). No refunds under any circumstances.

4. WAIVER & DISPUTES: Member waives all claims for negligence or injury on club premises and agrees to binding arbitration and a class-action waiver for all disputes.
    """.trimIndent()

    val FREELANCE_AGREEMENT = """
NOVACORP DIGITAL LLC — INDEPENDENT CONTRACTOR SERVICES AGREEMENT
Contractor: Jordan Lee | Email: jordan.dev@example.com | SSN: 123-45-6789

1. SCOPE & REVISIONS: Contractor will deliver the mobile app redesign for a fixed fee of $6,500.00. Contractor agrees to provide unlimited revisions and additional work as requested at no extra cost until Client's sole satisfaction prior to payment.

2. PAYMENT TERMS: Approved invoices shall be paid on Net 90 terms, and paid only upon Client's receipt of funds from Client's end customer.

3. INTELLECTUAL PROPERTY: All deliverables, source code, and pre-existing tools or libraries used in connection with this project are deemed a work made for hire, and Contractor grants Client irrevocable, perpetual, worldwide ownership of all right, title, and interest in all intellectual property created during the term.

4. NON-COMPETE & LIABILITY: Contractor shall not directly or indirectly engage or provide services to any similar business for 24 months after termination. Contractor agrees to indemnify, defend, and hold harmless Client with unlimited liability for any claim related to the deliverables. Client may terminate this agreement at any time without cause and with no refund or further liability.
    """.trimIndent()

    val RESIDENTIAL_LEASE = """
OAKWOOD APARTMENTS — 12-MONTH RESIDENTIAL LEASE AGREEMENT
Tenant: Taylor Chen | Phone: 415-555-0194 | Address: 785 Oakwood Drive, Unit 302

1. RENT & DEPOSITS: Monthly rent is $2,350.00 due on the 1st of each month, with a $2,350.00 security deposit and a mandatory cleaning fee of $450.00 (non-refundable). Late rent incurs a 10% late fee after 3 days.

2. RENEWAL: Lease term ends August 31, 2027 and will automatically renew for an additional year unless Tenant provides 60 days written notice before expiration. Early vacating requires paying an early termination fee of $4,700.00 plus remaining balance of the lease.

3. REPAIRS & ACCESS: Tenant accepts the unit in as-is condition with no warranty. Tenant is solely responsible for all plumbing, appliance, and HVAC repairs over $50. Landlord may enter the premises at any time without notice for inspections or showings.

4. DEPOSIT FORFEITURE: Any minor scuffing or missed notice window results in the security deposit being automatically forfeited in full, and Landlord may deduct normal wear and tear at its sole discretion.
    """.trimIndent()
}
