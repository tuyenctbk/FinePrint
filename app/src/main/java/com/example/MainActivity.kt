package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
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
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ai.configureAppCheck
import com.example.di.AppContainer
import com.example.domain.model.AppThemeMode
import com.example.ui.FinePrintAppShell
import com.example.ui.FinePrintViewModel
import com.example.ui.components.VaultLockScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.theme.FinePrintTheme

class MainActivity : FragmentActivity() {

    private lateinit var appContainer: AppContainer
    private lateinit var viewModel: FinePrintViewModel
    private val isVaultLocked = mutableStateOf(false)
    private var hasInitializedLock = false
    private val pendingLaunchShortcut = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1 (MANDATORY): Configure Firebase App Check with launch Intent before any UI or ViewModel
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        appContainer = AppContainer(applicationContext)
        viewModel = ViewModelProvider(this, FinePrintViewModel.Factory(appContainer))[FinePrintViewModel::class.java]

        val sharedIntentHandled = handleIncomingShareIntent(intent)
        val shortcutHandled = handleShortcutIntent(intent)

        setContent {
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
                            startOnScan = sharedIntentHandled || shortcutHandled,
                            incomingShortcutHint = pendingLaunchShortcut.value,
                            onConsumeIncomingShortcut = { pendingLaunchShortcut.value = null }
                        )
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (::viewModel.isInitialized && viewModel.settings.value.biometricLockEnabled) {
            isVaultLocked.value = true
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingShareIntent(intent)
        handleShortcutIntent(intent)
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
}
