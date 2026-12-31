package com.example

import com.example.review.InAppReviewAndShareManager

import androidx.activity.result.contract.ActivityResultContracts
import com.example.update.InAppUpdateController
import com.example.update.InAppUpdateHost

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ai.configureAppCheck
import com.example.domain.model.AppThemeMode
import com.example.domain.notifications.EXTRA_CONTRACT_ID
import com.example.ui.FinePrintAppShell
import com.example.ui.FinePrintViewModel
import com.example.ui.components.VaultLockScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.theme.FinePrintTheme

private const val LOCK_TIMEOUT_MS = 2_000L
private const val KEY_VAULT_LOCKED = "key_vault_locked"
private const val KEY_LOCK_INITIALIZED = "key_lock_initialized"
private const val KEY_BACKGROUNDED_AT_MS = "key_backgrounded_at_ms"

class MainActivity : FragmentActivity() {
    private lateinit var inAppReviewAndShareManager: InAppReviewAndShareManager

    private lateinit var inAppUpdateController: InAppUpdateController

    private val inAppUpdateLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        inAppUpdateController.handleActivityResult(result.resultCode)
    }


    private lateinit var viewModel: FinePrintViewModel
    private val isVaultLocked = mutableStateOf(false)
    private var hasInitializedLock = false
    private var backgroundedAtMs: Long = 0L
    private val pendingLaunchShortcut = mutableStateOf<String?>(null)
    private val pendingNavigateToScan = mutableStateOf(false)
    private val pendingOpenContractId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        inAppReviewAndShareManager = InAppReviewAndShareManager(this).also {
            it.recordAppLaunch()
        }
        inAppUpdateController = InAppUpdateController(this).also {
            it.attach(inAppUpdateLauncher)
        }
        inAppUpdateController.checkForUpdates(manual = false, autoLaunchFlow = true)
        // STEP 1 (MANDATORY): Configure Firebase App Check with launch Intent before any UI or ViewModel
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        val appContainer = (application as FinePrintApplication).appContainer
        viewModel = ViewModelProvider(this, FinePrintViewModel.Factory(appContainer))[FinePrintViewModel::class.java]

        splashScreen.setKeepOnScreenCondition { !viewModel.hasLoadedSettings.value }

        if (savedInstanceState != null) {
            isVaultLocked.value = savedInstanceState.getBoolean(KEY_VAULT_LOCKED, false)
            hasInitializedLock = savedInstanceState.getBoolean(KEY_LOCK_INITIALIZED, false)
            backgroundedAtMs = savedInstanceState.getLong(KEY_BACKGROUNDED_AT_MS, 0L)
        }

        if (handleIncomingShareIntent(intent)) {
            pendingNavigateToScan.value = true
        }
        if (handleShortcutIntent(intent)) {
            pendingNavigateToScan.value = true
        }
        handleNotificationContractIntent(intent)

        setContent {
            InAppUpdateHost(controller = inAppUpdateController) {

            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val hasLoadedSettings by viewModel.hasLoadedSettings.collectAsStateWithLifecycle()

            LaunchedEffect(settings.blockScreenshotsEnabled) {
                if (settings.blockScreenshotsEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            LaunchedEffect(hasLoadedSettings, settings.biometricLockEnabled) {
                if (hasLoadedSettings && !hasInitializedLock) {
                    if (settings.biometricLockEnabled) {
                        isVaultLocked.value = true
                    }
                    hasInitializedLock = true
                }
            }

            val darkTheme = when (settings.themeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            FinePrintTheme(darkTheme = darkTheme) {
                when {
                    !hasLoadedSettings -> {
                        Box(modifier = Modifier.fillMaxSize())
                    }
                    settings.biometricLockEnabled && isVaultLocked.value -> {
                        VaultLockScreen(onUnlocked = { isVaultLocked.value = false })
                    }
                    !settings.onboardingCompleted -> {
                        OnboardingScreen(
                            initialRole = settings.defaultRole,
                            onFinish = { chosenRole -> viewModel.completeOnboarding(chosenRole) }
                        )
                    }
                    else -> {
                        FinePrintAppShell(
                            viewModel = viewModel,
                            pendingNavigateToScan = pendingNavigateToScan.value,
                            onConsumePendingNavigateToScan = { pendingNavigateToScan.value = false },
                            incomingShortcutHint = pendingLaunchShortcut.value,
                            onConsumeIncomingShortcut = { pendingLaunchShortcut.value = null },
                            pendingOpenContractId = pendingOpenContractId.value,
                            onConsumePendingOpenContractId = { pendingOpenContractId.value = null }
                        )
                    }
                }
            }
        
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_VAULT_LOCKED, isVaultLocked.value)
        outState.putBoolean(KEY_LOCK_INITIALIZED, hasInitializedLock)
        outState.putLong(KEY_BACKGROUNDED_AT_MS, backgroundedAtMs)
    }

    override fun onStart() {
        super.onStart()
        if (::inAppUpdateController.isInitialized) inAppUpdateController.onStart()
        if (
            ::viewModel.isInitialized &&
            viewModel.settings.value.biometricLockEnabled &&
            backgroundedAtMs > 0L
        ) {
            val elapsed = SystemClock.elapsedRealtime() - backgroundedAtMs
            if (elapsed > LOCK_TIMEOUT_MS) {
                isVaultLocked.value = true
            }
            backgroundedAtMs = 0L
        }
    }

    override fun onStop() {
        if (::inAppUpdateController.isInitialized) inAppUpdateController.onStop()
        super.onStop()
        if (
            !isChangingConfigurations &&
            ::viewModel.isInitialized &&
            viewModel.settings.value.biometricLockEnabled
        ) {
            backgroundedAtMs = SystemClock.elapsedRealtime()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (handleIncomingShareIntent(intent)) {
            pendingNavigateToScan.value = true
        }
        if (handleShortcutIntent(intent)) {
            pendingNavigateToScan.value = true
        }
        handleNotificationContractIntent(intent)
    }

    private fun handleNotificationContractIntent(intent: Intent?) {
        val contractId = intent?.getStringExtra(EXTRA_CONTRACT_ID)?.takeIf {
            it.isNotBlank() && it != "general"
        } ?: return
        pendingOpenContractId.value = contractId
        intent.removeExtra(EXTRA_CONTRACT_ID)
    }

    private fun handleShortcutIntent(intent: Intent?): Boolean {
        val shortcut = intent?.getStringExtra("fineprint_shortcut")?.takeIf {
            it == "camera" || it == "pdf" || it == "paste"
        } ?: return false
        viewModel.resetScanDraft()
        pendingLaunchShortcut.value = shortcut
        intent.removeExtra("fineprint_shortcut")
        return true
    }

    private fun handleIncomingShareIntent(intent: Intent?): Boolean {
        if (intent?.action != Intent.ACTION_SEND) return false
        val mime = intent.type.orEmpty()
        return when {
            mime == "text/plain" -> {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (!sharedText.isNullOrBlank()) {
                    viewModel.importSharedPlainText(sharedText)
                    true
                } else false
            }
            mime == "application/pdf" || mime.startsWith("image/") -> {
                val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (uri != null) {
                    viewModel.resetScanDraft()
                    viewModel.importFromUri(uri, "Shared Contract")
                    true
                } else false
            }
            else -> false
        }
    }

    override fun onResume() {
        super.onResume()
        if (::inAppUpdateController.isInitialized) inAppUpdateController.resumeStalledUpdateIfNeeded()
    }

    override fun onDestroy() {
        if (::inAppUpdateController.isInitialized) inAppUpdateController.onDestroy()
        super.onDestroy()
    }
}
