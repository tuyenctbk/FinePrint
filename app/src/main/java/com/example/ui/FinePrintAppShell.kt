package com.example.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.local.SuggestionUserResponse
import com.example.domain.engagement.SuggestionTriggerMoment
import com.example.domain.engagement.SuggestionType
import com.example.ui.components.AutoSuggestionDialog
import com.example.ui.components.launchPlayStoreListing
import com.example.ui.components.launchShareFinePrintApp
import kotlinx.coroutines.delay

private data class TopLevelDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun FinePrintAppShell(
    viewModel: FinePrintViewModel,
    pendingNavigateToScan: Boolean = false,
    onConsumePendingNavigateToScan: () -> Unit = {},
    incomingShortcutHint: String? = null,
    onConsumeIncomingShortcut: () -> Unit = {},
    pendingOpenContractId: String? = null,
    onConsumePendingOpenContractId: () -> Unit = {}
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val contracts by viewModel.contracts.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val customRules by viewModel.customRules.collectAsStateWithLifecycle()
    val customSnippets by viewModel.customSnippets.collectAsStateWithLifecycle()
    val scanDraft by viewModel.scanDraft.collectAsStateWithLifecycle()
    val scanRunState by viewModel.scanRunState.collectAsStateWithLifecycle()
    val preFlightGate by viewModel.preFlightGate.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val pendingUndoDeleteTitle by viewModel.pendingUndoDeleteTitle.collectAsStateWithLifecycle()
    val upcomingReminders by viewModel.upcomingReminders.collectAsStateWithLifecycle()
    val qaConversations by viewModel.qaConversations.collectAsStateWithLifecycle()
    val qaLoadingContractId by viewModel.qaLoadingContractId.collectAsStateWithLifecycle()
    val engagementMetrics by viewModel.engagementMetrics.collectAsStateWithLifecycle()
    val appEvents by viewModel.appEvents.collectAsStateWithLifecycle()
    val activeAutoSuggestion by viewModel.activeAutoSuggestion.collectAsStateWithLifecycle()
    val lastSuppressionReason by viewModel.lastSuggestionSuppressionReason.collectAsStateWithLifecycle()
    val appContext = LocalContext.current

    val snackbarHostState = remember { SnackbarHostState() }
    var pendingScanActionHint by remember { mutableStateOf<String?>(null) }
    var selectedDetailContractId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(currentRoute) {
        viewModel.trackScreenView(currentRoute)
    }

    LaunchedEffect(incomingShortcutHint) {
        val hint = incomingShortcutHint
        if (hint != null) {
            pendingScanActionHint = hint
            onConsumeIncomingShortcut()
            if (currentRoute != ROUTE_SCAN) {
                navController.navigate(ROUTE_SCAN) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                }
            }
        }
    }

    LaunchedEffect(pendingNavigateToScan) {
        if (pendingNavigateToScan) {
            onConsumePendingNavigateToScan()
            if (currentRoute != ROUTE_SCAN) {
                navController.navigate(ROUTE_SCAN) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                }
            }
        }
    }

    LaunchedEffect(pendingOpenContractId) {
        val id = pendingOpenContractId
        if (!id.isNullOrBlank()) {
            onConsumePendingOpenContractId()
            selectedDetailContractId = id
            navController.navigate("analysis/$id") { launchSingleTop = true }
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    LaunchedEffect(pendingUndoDeleteTitle) {
        val title = pendingUndoDeleteTitle
        if (title != null) {
            val result = snackbarHostState.showSnackbar(
                message = "Removed \"$title\".",
                actionLabel = "Undo",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.restoreLastDeletedContract()
            } else {
                viewModel.clearPendingUndoDelete()
            }
        }
    }

    LaunchedEffect(scanRunState) {
        val completed = scanRunState as? ScanRunState.Completed
        if (completed != null) {
            val id = completed.contractId
            viewModel.consumeCompletedScan()
            navController.navigate("analysis/$id") { launchSingleTop = true }
            delay(2_500L)
            viewModel.evaluateAutoSuggestion(SuggestionTriggerMoment.POST_SCAN_COMPLETED)
        }
    }

    val destinations = remember {
        listOf(
            TopLevelDestination(
                route = ROUTE_VAULT,
                labelRes = R.string.nav_vault,
                selectedIcon = Icons.Filled.FolderCopy,
                unselectedIcon = Icons.Outlined.FolderCopy,
                testTag = "nav_tab_vault"
            ),
            TopLevelDestination(
                route = ROUTE_SCAN,
                labelRes = R.string.nav_scan,
                selectedIcon = Icons.Filled.DocumentScanner,
                unselectedIcon = Icons.Outlined.DocumentScanner,
                testTag = "nav_tab_scan"
            ),
            TopLevelDestination(
                route = ROUTE_SETTINGS,
                labelRes = R.string.nav_ai_controls,
                selectedIcon = Icons.Filled.Tune,
                unselectedIcon = Icons.Outlined.Tune,
                testTag = "nav_tab_settings"
            )
        )
    }

    val showChromeNav = currentRoute == ROUTE_VAULT || currentRoute == ROUTE_SCAN || currentRoute == ROUTE_SETTINGS

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp
        val useListDetail = maxWidth >= 840.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showChromeNav && !useNavigationRail) {
                    NavigationBar {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showChromeNav && useNavigationRail) {
                    NavigationRail {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                FinePrintNavGraph(
                    navController = navController,
                    useListDetail = useListDetail,
                    viewModel = viewModel,
                    appContext = appContext,
                    contracts = contracts,
                    reminders = upcomingReminders,
                    settings = settings,
                    customRules = customRules,
                    customSnippets = customSnippets,
                    scanDraft = scanDraft,
                    scanRunState = scanRunState,
                    preFlightGate = preFlightGate,
                    qaConversations = qaConversations,
                    qaLoadingContractId = qaLoadingContractId,
                    engagementMetrics = engagementMetrics,
                    appEvents = appEvents,
                    lastSuppressionReason = lastSuppressionReason,
                    selectedDetailContractId = selectedDetailContractId,
                    pendingScanActionHint = pendingScanActionHint,
                    onClearPendingScanActionHint = { pendingScanActionHint = null },
                    onSetPendingScanActionHint = { pendingScanActionHint = it },
                    onSelectDetailContractId = { selectedDetailContractId = it },
                    onNavigateTopLevel = ::navigateTopLevel,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    activeAutoSuggestion?.let { decision ->
        AutoSuggestionDialog(
            decision = decision,
            availableVersionName = engagementMetrics.availableUpdateVersionName,
            onAccept = {
                viewModel.respondToAutoSuggestion(SuggestionUserResponse.ACCEPTED)
                when (decision.type) {
                    SuggestionType.UPDATE,
                    SuggestionType.RATE -> {
                        if (!launchPlayStoreListing(appContext)) {
                            viewModel.postMessage("Play Store is unavailable on this device.")
                        }
                    }
                    SuggestionType.SHARE -> launchShareFinePrintApp(appContext)
                }
            },
            onDefer = { viewModel.respondToAutoSuggestion(SuggestionUserResponse.DEFERRED) },
            onOptOut = { viewModel.respondToAutoSuggestion(SuggestionUserResponse.OPTED_OUT) }
        )
    }
}
