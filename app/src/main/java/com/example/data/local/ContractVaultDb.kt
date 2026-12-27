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
