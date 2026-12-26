package com.example.di

import android.content.Context
import com.example.data.ai.ByokRestAiAnalyzer
import com.example.data.ai.ClauseRedlineAiService
import com.example.data.ai.ContractAnalysisOrchestrator
import com.example.data.ai.ContractQaService
import com.example.data.ai.FirebaseManagedAiAnalyzer
import com.example.data.local.AppEngagementStore
import com.example.data.local.CustomRulesStore
import com.example.data.local.CustomSnippetsStore
import com.example.data.local.DeadlineReminderStore
import com.example.data.local.FinePrintDatabase
import com.example.data.local.QaHistoryStore
import com.example.data.local.SettingsDataStore
import com.example.data.local.VaultRepository
import com.example.domain.ocr.DocumentTextExtractor

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val database: FinePrintDatabase by lazy {
        FinePrintDatabase.getInstance(appContext)
    }

    val vaultRepository: VaultRepository by lazy {
        VaultRepository(database.contractDao())
    }

    val settingsDataStore: SettingsDataStore by lazy {
        SettingsDataStore(appContext)
    }

    val deadlineReminderStore: DeadlineReminderStore by lazy {
        DeadlineReminderStore(appContext)
    }

    val customRulesStore: CustomRulesStore by lazy {
        CustomRulesStore(appContext)
    }

    val customSnippetsStore: CustomSnippetsStore by lazy {
        CustomSnippetsStore(appContext)
    }

    val qaHistoryStore: QaHistoryStore by lazy {
        QaHistoryStore(appContext)
    }

    val engagementStore: AppEngagementStore by lazy {
        AppEngagementStore(appContext)
    }

    val documentTextExtractor: DocumentTextExtractor by lazy {
        DocumentTextExtractor(appContext)
    }

    val managedCloudAnalyzer: FirebaseManagedAiAnalyzer by lazy {
        FirebaseManagedAiAnalyzer()
    }

    val byokRestAiAnalyzer: ByokRestAiAnalyzer by lazy {
        ByokRestAiAnalyzer()
    }

    val contractQaService: ContractQaService by lazy {
        ContractQaService(
            context = appContext,
            managedCloudAnalyzer = managedCloudAnalyzer,
            byokAnalyzer = byokRestAiAnalyzer
        )
    }

    val clauseRedlineAiService: ClauseRedlineAiService by lazy {
        ClauseRedlineAiService(
            context = appContext,
            managedCloudAnalyzer = managedCloudAnalyzer,
            byokAnalyzer = byokRestAiAnalyzer
        )
    }

    val orchestrator: ContractAnalysisOrchestrator by lazy {
        ContractAnalysisOrchestrator(
            context = appContext,
            managedCloudAnalyzer = managedCloudAnalyzer,
            byokAnalyzer = byokRestAiAnalyzer
        )
    }
}
