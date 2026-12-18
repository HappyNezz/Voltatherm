package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.ThermalAiViewModel
import com.example.ai.configureAppCheck
import com.example.auth.authStateFlow
import com.example.cloud.CloudAlertEvent
import com.example.cloud.CloudAlertPreferences
import com.example.cloud.CloudSyncViewModel
import com.example.cloud.CloudTelemetryRepository
import com.example.cloud.CloudTelemetrySnapshot
import com.example.cloud.CloudUiState
import com.example.ui.VoltThermViewModel
import com.example.ui.screens.AiAdvisorScreen
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HealthScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.MonitorScreen
import com.example.ui.theme.VoltThermTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

const val ROUTE_MONITOR = "monitor"
const val ROUTE_HEALTH = "health"
const val ROUTE_AI = "ai"
const val ROUTE_HISTORY = "history"
const val ROUTE_ALERTS = "alerts"

private data class NavDestinationItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val Destinations = listOf(
    NavDestinationItem(
        route = ROUTE_MONITOR,
        labelRes = R.string.nav_monitor,
        selectedIcon = Icons.Rounded.Thermostat,
        unselectedIcon = Icons.Outlined.Thermostat,
        testTag = "nav_monitor",
    ),
    NavDestinationItem(
        route = ROUTE_HEALTH,
        labelRes = R.string.nav_health,
        selectedIcon = Icons.Rounded.BatteryChargingFull,
        unselectedIcon = Icons.Outlined.BatteryChargingFull,
        testTag = "nav_health",
    ),
    NavDestinationItem(
        route = ROUTE_AI,
        labelRes = R.string.nav_ai,
        selectedIcon = Icons.Rounded.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_ai",
    ),
    NavDestinationItem(
        route = ROUTE_HISTORY,
        labelRes = R.string.nav_history,
        selectedIcon = Icons.Rounded.History,
        unselectedIcon = Icons.Outlined.History,
        testTag = "nav_history",
    ),
    NavDestinationItem(
        route = ROUTE_ALERTS,
        labelRes = R.string.nav_alerts,
        selectedIcon = Icons.Rounded.Notifications,
        unselectedIcon = Icons.Outlined.Notifications,
        testTag = "nav_alerts",
    ),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            VoltThermTheme {
                val authFlow = remember {
                    Firebase.auth
                        .authStateFlow()
                        .distinctUntilChanged { old, new -> old?.uid == new?.uid }
                }
                val currentUser by authFlow.collectAsStateWithLifecycle(
                    initialValue = Firebase.auth.currentUser,
                )

                val app = LocalContext.current.applicationContext as VoltThermApp
                val viewModel: VoltThermViewModel = viewModel(
                    factory = VoltThermViewModel.Factory(app),
                )
                val settingsLoaded by viewModel.settingsLoaded.collectAsStateWithLifecycle()
                val rootUiState by viewModel.uiState.collectAsStateWithLifecycle()

                val signedInUser = currentUser
                when {
                    signedInUser != null -> {
                        val uid = signedInUser.uid
                        key(uid) {
                            val fallbackDisplayName = stringResource(R.string.account_signed_in_fallback)
                            val aiViewModel: ThermalAiViewModel = viewModel(key = uid)
                            val cloudViewModel: CloudSyncViewModel = viewModel(
                                key = uid,
                                factory = viewModelFactory {
                                    initializer {
                                        val application = checkNotNull(
                                            this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                                        )
                                        val dbId = application.getString(R.string.firestore_database_id)
                                        val db = FirebaseFirestore.getInstance(dbId)
                                        CloudSyncViewModel(
                                            repository = CloudTelemetryRepository(db),
                                            currentUserId = uid,
                                            userDisplayName = signedInUser.displayName ?: fallbackDisplayName,
                                            userEmail = signedInUser.email,
                                        )
                                    }
                                },
                            )
                            VoltThermRootScreen(
                                viewModel = viewModel,
                                aiViewModel = aiViewModel,
                                cloudViewModel = cloudViewModel,
                                isSignedIn = true,
                                userDisplayName = signedInUser.displayName ?: fallbackDisplayName,
                                userEmail = signedInUser.email,
                            )
                        }
                    }
                    !settingsLoaded -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                        )
                    }
                    rootUiState.settings.guestModeEnabled -> {
                        key("guest") {
                            val aiViewModel: ThermalAiViewModel = viewModel(key = "guest")
                            VoltThermRootScreen(
                                viewModel = viewModel,
                                aiViewModel = aiViewModel,
                                cloudViewModel = null,
                                isSignedIn = false,
                                userDisplayName = "",
                                userEmail = null,
                            )
                        }
                    }
                    else -> {
                        AuthScreen(
                            onAuthSuccess = {},
                            onContinueWithoutSignIn = { viewModel.setGuestModeEnabled(true) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VoltThermRootScreen(
    viewModel: VoltThermViewModel,
    aiViewModel: ThermalAiViewModel,
    cloudViewModel: CloudSyncViewModel?,
    isSignedIn: Boolean,
    userDisplayName: String,
    userEmail: String?,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val diagnosticState by aiViewModel.diagnosticState.collectAsStateWithLifecycle()
    val chatMessages by aiViewModel.chatMessages.collectAsStateWithLifecycle()
    val chatStreamState by aiViewModel.chatStreamState.collectAsStateWithLifecycle()

    val cloudSnapshots: CloudUiState<List<CloudTelemetrySnapshot>> = if (cloudViewModel != null) {
        cloudViewModel.cloudSnapshots.collectAsStateWithLifecycle().value
    } else {
        CloudUiState.Loading
    }
    val cloudAlertEvents: CloudUiState<List<CloudAlertEvent>> = if (cloudViewModel != null) {
        cloudViewModel.cloudAlertEvents.collectAsStateWithLifecycle().value
    } else {
        CloudUiState.Loading
    }
    val cloudPreferences: CloudUiState<CloudAlertPreferences?> = if (cloudViewModel != null) {
        cloudViewModel.cloudPreferences.collectAsStateWithLifecycle().value
    } else {
        CloudUiState.Loading
    }
    val cloudSyncMessage: String? = if (cloudViewModel != null) {
        cloudViewModel.syncMessage.collectAsStateWithLifecycle().value
    } else {
        null
    }
    val isCloudSyncing: Boolean = if (cloudViewModel != null) {
        cloudViewModel.isSyncing.collectAsStateWithLifecycle().value
    } else {
        false
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_MONITOR
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var lastPulsedAlertIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val lastSyncedAlertTimes = remember { mutableMapOf<String, Long>() }
    LaunchedEffect(uiState.visibleAlerts, uiState.settings.hapticPulseEnabled, cloudViewModel) {
        val currentIds = uiState.visibleAlerts.map { it.id }.toSet()
        val hasNewAlert = currentIds.any { it !in lastPulsedAlertIds }
        if (hasNewAlert && uiState.settings.hapticPulseEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        lastPulsedAlertIds = currentIds

        if (cloudViewModel != null) {
            val newlyTriggered = uiState.visibleAlerts.filter { alert ->
                val lastSynced = lastSyncedAlertTimes[alert.id] ?: 0L
                alert.triggeredAtMillis - lastSynced >= 60_000L
            }
            if (newlyTriggered.isNotEmpty()) {
                newlyTriggered.forEach { alert ->
                    lastSyncedAlertTimes[alert.id] = alert.triggeredAtMillis
                    cloudViewModel.syncAlertEvent(alert)
                }
            }
        }
    }

    LaunchedEffect(cloudSyncMessage, cloudViewModel) {
        val msg = cloudSyncMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        cloudViewModel?.clearSyncMessage()
    }

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush),
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        Destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(navController, dest.route) },
                                icon = {
                                    NavIconWithBadge(
                                        dest = dest,
                                        selected = selected,
                                        activeAlertCount = uiState.activeAlertCount,
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        Destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(navController, dest.route) },
                                icon = {
                                    NavIconWithBadge(
                                        dest = dest,
                                        selected = selected,
                                        activeAlertCount = uiState.activeAlertCount,
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_MONITOR,
                    ) {
                        composable(ROUTE_MONITOR) {
                            MonitorScreen(
                                uiState = uiState,
                                onToggleMonitoring = viewModel::toggleMonitoring,
                                onRefreshNow = viewModel::refreshNow,
                                onToggleUnit = viewModel::toggleUnit,
                                onDismissAlert = viewModel::dismissAlert,
                            )
                        }
                        composable(ROUTE_HEALTH) {
                            HealthScreen(uiState = uiState)
                        }
                        composable(ROUTE_AI) {
                            AiAdvisorScreen(
                                uiState = uiState,
                                diagnosticState = diagnosticState,
                                chatMessages = chatMessages,
                                chatStreamState = chatStreamState,
                                onRunDiagnosis = {
                                    aiViewModel.analyzeLiveTelemetry(
                                        snapshot = uiState.snapshot,
                                        settings = uiState.settings,
                                        activeAlerts = uiState.visibleAlerts,
                                        sessionMinTempC = uiState.sessionMinTempC,
                                        sessionMaxTempC = uiState.sessionMaxTempC,
                                    )
                                },
                                onSendMessage = { question ->
                                    aiViewModel.sendChatMessage(
                                        userText = question,
                                        snapshot = uiState.snapshot,
                                        settings = uiState.settings,
                                        activeAlerts = uiState.visibleAlerts,
                                        sessionMinTempC = uiState.sessionMinTempC,
                                        sessionMaxTempC = uiState.sessionMaxTempC,
                                    )
                                },
                                onClearChat = aiViewModel::clearChat,
                            )
                        }
                        composable(ROUTE_HISTORY) {
                            HistoryScreen(
                                uiState = uiState,
                                isSignedIn = isSignedIn,
                                cloudSnapshots = cloudSnapshots,
                                cloudAlertEvents = cloudAlertEvents,
                                isCloudSyncing = isCloudSyncing,
                                onRecordSampleNow = viewModel::recordSampleNow,
                                onClearRecords = viewModel::clearHistoryRecords,
                                onClearAlerts = viewModel::clearAlertEvents,
                                onBackupSnapshotToCloud = { note ->
                                    cloudViewModel?.saveSnapshotToCloud(uiState.snapshot, note)
                                },
                                onUpdateCloudSnapshotNote = { id, note ->
                                    cloudViewModel?.updateSnapshotNote(id, note)
                                },
                                onDeleteCloudSnapshot = { id ->
                                    cloudViewModel?.deleteCloudSnapshot(id)
                                },
                                onAcknowledgeCloudAlert = { id ->
                                    cloudViewModel?.acknowledgeCloudAlert(id)
                                },
                                onShowMessage = { msg ->
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(msg)
                                    }
                                },
                            )
                        }
                        composable(ROUTE_ALERTS) {
                            AlertsScreen(
                                uiState = uiState,
                                isSignedIn = isSignedIn,
                                userDisplayName = userDisplayName,
                                userEmail = userEmail,
                                cloudPreferences = cloudPreferences,
                                hasNotificationPermission = viewModel::hasNotificationPermission,
                                onSetUnit = viewModel::setUnit,
                                onSetHighTempRule = viewModel::setHighTempRule,
                                onSetCriticalTempRule = viewModel::setCriticalTempRule,
                                onSetLowBatteryRule = viewModel::setLowBatteryRule,
                                onSetChargeLimitRule = viewModel::setChargeLimitRule,
                                onSetHealthFaultAlert = viewModel::setHealthFaultAlertEnabled,
                                onSetThermalThrottleAlert = viewModel::setThermalThrottleAlertEnabled,
                                onSetSystemNotifications = viewModel::setSystemNotificationsEnabled,
                                onSetHapticPulse = viewModel::setHapticPulseEnabled,
                                onSetBackgroundGuard = viewModel::setBackgroundGuardEnabled,
                                onSendTestNotification = viewModel::sendTestAlertNotification,
                                onSyncRulesToCloud = {
                                    cloudViewModel?.syncPreferences(uiState.settings)
                                },
                                onApplyCloudRules = viewModel::applyCloudPreferences,
                                onSignedOut = { viewModel.setGuestModeEnabled(false) },
                                onShowMessage = { msg ->
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(msg)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavIconWithBadge(
    dest: NavDestinationItem,
    selected: Boolean,
    activeAlertCount: Int,
) {
    val icon = if (selected) dest.selectedIcon else dest.unselectedIcon
    val label = stringResource(dest.labelRes)
    if (dest.route == ROUTE_ALERTS && activeAlertCount > 0) {
        BadgedBox(
            badge = {
                Badge { Text(activeAlertCount.toString()) }
            },
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = label)
    }
}

private fun navigateTopLevel(navController: NavHostController, route: String) {
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
