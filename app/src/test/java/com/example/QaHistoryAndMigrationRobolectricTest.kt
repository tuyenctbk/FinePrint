package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FinePrintDatabase
import com.example.data.local.QaHistoryStore
import com.example.domain.qa.ContractQaAnswer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QaHistoryAndMigrationRobolectricTest {

    @Test
    fun qaHistoryStore_persistsAndClearsThreadsPerContract() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = QaHistoryStore(context)

        val firstAnswer = ContractQaAnswer(
            question = "What is the cancellation window?",
            answerText = "60 days prior notice via certified mail.",
            supportingQuotes = listOf("at least 60 days prior to the renewal date"),
            engineUsedLabel = "Offline Search",
            fallbackNotice = null,
            timestampEpochMs = 1000L
        )
        val otherContractAnswer = ContractQaAnswer(
            question = "Who owns the IP?",
            answerText = "Client owns deliverables upon payment.",
            supportingQuotes = emptyList(),
            engineUsedLabel = "Gemini Cloud",
            fallbackNotice = null,
            timestampEpochMs = 2000L
        )

        store.appendAnswer("contract_a", firstAnswer)
        store.appendAnswer("contract_b", otherContractAnswer)

        val afterAppend = store.historyMapFlow.first()
        assertEquals(1, afterAppend["contract_a"]?.size)
        assertEquals("What is the cancellation window?", afterAppend["contract_a"]?.first()?.question)
        assertEquals(1, afterAppend["contract_b"]?.size)

        store.clearHistory("contract_a")
        val afterClear = store.historyMapFlow.first()
        assertTrue(afterClear["contract_a"].isNullOrEmpty())
        assertEquals(1, afterClear["contract_b"]?.size)
    }

    @Test
    fun finePrintDatabase_migration1To2_preservesRowsWithDefaultUnpinnedState() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_vault_${System.nanoTime()}.db"

        // Create a real v1 SQLite database without the isPinned column
        val v1Helper = object : SQLiteOpenHelper(context, dbName, null, 1) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `contracts` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `rawText` TEXT NOT NULL,
                        `contractType` TEXT NOT NULL,
                        `userRole` TEXT NOT NULL,
                        `reportJson` TEXT NOT NULL,
                        `isSampleDemo` INTEGER NOT NULL,
                        `createdAtEpochMs` INTEGER NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `contracts`
                    (`id`, `title`, `rawText`, `contractType`, `userRole`, `reportJson`, `isSampleDemo`, `createdAtEpochMs`, `updatedAtEpochMs`)
                    VALUES ('v1_c1', 'Legacy Lease', 'Rent is 1800', 'LEASE', 'TENANT', '{}', 0, 100, 200)
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        v1Helper.writableDatabase.close()

        val migratedDb = Room.databaseBuilder(context, FinePrintDatabase::class.java, dbName)
            .addMigrations(FinePrintDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

        try {
            val row = migratedDb.contractDao().getById("v1_c1")
            assertNotNull("Legacy v1 row should survive migration", row)
            assertEquals("Legacy Lease", row!!.title)
            assertFalse("isPinned should default to false after v1->v2 migration", row.isPinned)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
