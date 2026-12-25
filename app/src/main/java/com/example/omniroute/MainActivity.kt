package com.example.omniroute

import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.omniroute.data.repository.OmniRouteRepository
import com.example.omniroute.ui.NavigationTab
import com.example.omniroute.ui.OmniRouteViewModel
import com.example.omniroute.ui.alerts.WebhookAlertManager
import com.example.omniroute.ui.auth.AuthScreen
import com.example.omniroute.ui.auth.signOutCleanly
import com.example.omniroute.ui.screens.*
import com.example.omniroute.ui.theme.*
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        val prefs = getSharedPreferences("omniroute_prefs", Context.MODE_PRIVATE)
        val initialAccent = OmniAccentTheme.fromId(
            prefs.getString("accent_theme", OmniAccentTheme.NEON_CYAN.id)
        )
        val initialCircuitAlertSound = prefs.getBoolean("circuit_alert_sound_enabled", false)

        setContent {
            var currentAccent by remember { mutableStateOf(initialAccent) }
            OmniRouteTheme(accentTheme = currentAccent) {
                OmniRouteAuthHost(
                    initialAccentTheme = initialAccent,
                    onAccentThemeChanged = { next ->
                        if (next != currentAccent) {
                            currentAccent = next
                            prefs.edit().putString("accent_theme", next.id).apply()
                        }
                    },
                    initialCircuitAlertSoundEnabled = initialCircuitAlertSound,
                    onCircuitAlertSoundChanged = { enabled ->
                        prefs.edit().putBoolean("circuit_alert_sound_enabled", enabled).apply()
                    }
                )
            }
        }
    }
}

@Composable
private fun OmniRouteAuthHost(
    initialAccentTheme: OmniAccentTheme,
    onAccentThemeChanged: (OmniAccentTheme) -> Unit,
    initialCircuitAlertSoundEnabled: Boolean,
    onCircuitAlertSoundChanged: (Boolean) -> Unit
) {
    val auth = remember { Firebase.auth }
    var currentUser by remember { mutableStateOf(auth.currentUser) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose {
            auth.removeAuthStateListener(listener)
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen()
    } else {
        key(user.uid) {
            val appContext = LocalContext.current.applicationContext
            val scope = rememberCoroutineScope()
            val factory = remember(user.uid) {
                viewModelFactory {
                    initializer {
                        OmniRouteViewModel(
                            repository = OmniRouteRepository(appContext),
                            webhookAlertManager = WebhookAlertManager(appContext),
                            initialAccentTheme = initialAccentTheme,
                            initialCircuitAlertSoundEnabled = initialCircuitAlertSoundEnabled
                        )
                    }
                }
            }
            val viewModel: OmniRouteViewModel = viewModel(
                key = user.uid,
                factory = factory
            )
            val activeAccent by viewModel.accentTheme.collectAsState()
            LaunchedEffect(activeAccent) {
                onAccentThemeChanged(activeAccent)
            }
            val activeCircuitAlertSound by viewModel.circuitAlertSoundEnabled.collectAsState()
            LaunchedEffect(activeCircuitAlertSound) {
                onCircuitAlertSoundChanged(activeCircuitAlertSound)
            }
            OmniRouteApp(
                viewModel = viewModel,
                userEmail = user.email,
                onSignOut = {
                    scope.launch {
                        viewModel.detachCloudSync()
                        signOutCleanly(appContext, auth)
                    }
                }
            )
        }
    }
}

@Composable
fun OmniRouteApp(
    viewModel: OmniRouteViewModel,
    userEmail: String? = null,
    onSignOut: () -> Unit = {}
) {
    val currentTab by viewModel.currentTab.collectAsState()

    if (currentTab != NavigationTab.DASHBOARD) {
        BackHandler {
            viewModel.setTab(NavigationTab.DASHBOARD)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(OmniBg)) {
        val useNavigationRail = maxWidth >= 800.dp

        if (useNavigationRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                NavigationRail(
                    containerColor = OmniSurface,
                    modifier = Modifier.testTag("side_nav_rail")
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    NavigationRailItem(
                        selected = currentTab == NavigationTab.DASHBOARD,
                        onClick = { viewModel.setTab(NavigationTab.DASHBOARD) },
                        icon = { Icon(Icons.Default.Dashboard, contentDescription = "Dashboard") },
                        label = { Text("Dashboard", fontSize = 11.sp) },
                        colors = omniRailColors(),
                        modifier = Modifier.testTag("nav_dashboard")
                    )
                    NavigationRailItem(
                        selected = currentTab == NavigationTab.USAGE,
                        onClick = { viewModel.setTab(NavigationTab.USAGE) },
                        icon = { Icon(Icons.Default.BarChart, contentDescription = "API Usage") },
                        label = { Text("Usage", fontSize = 11.sp) },
                        colors = omniRailColors(),
                        modifier = Modifier.testTag("nav_usage")
                    )
                    NavigationRailItem(
                        selected = currentTab == NavigationTab.PROVIDERS,
                        onClick = { viewModel.setTab(NavigationTab.PROVIDERS) },
                        icon = { Icon(Icons.Default.Hub, contentDescription = "Providers") },
                        label = { Text("Providers", fontSize = 11.sp) },
                        colors = omniRailColors(),
                        modifier = Modifier.testTag("nav_providers")
                    )
                    NavigationRailItem(
                        selected = currentTab == NavigationTab.COMBOS,
                        onClick = { viewModel.setTab(NavigationTab.COMBOS) },
                        icon = { Icon(Icons.AutoMirrored.Filled.AltRoute, contentDescription = "Combos") },
                        label = { Text("Combos", fontSize = 11.sp) },
                        colors = omniRailColors(),
                        modifier = Modifier.testTag("nav_combos")
                    )
                    NavigationRailItem(
                        selected = currentTab == NavigationTab.PLAYGROUND,
                        onClick = { viewModel.setTab(NavigationTab.PLAYGROUND) },
                        icon = { Icon(Icons.Default.Chat, contentDescription = "Playground") },
                        label = { Text("Playground", fontSize = 11.sp) },
                        colors = omniRailColors(),
                        modifier = Modifier.testTag("nav_playground")
                    )
                    NavigationRailItem(
                        selected = currentTab == NavigationTab.TRAFFIC,
                        onClick = { viewModel.setTab(NavigationTab.TRAFFIC) },
                        icon = { Icon(Icons.Default.Analytics, contentDescription = "Inspector") },
                        label = { Text("Inspector", fontSize = 11.sp) },
                        colors = omniRailColors(),
                        modifier = Modifier.testTag("nav_traffic")
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    NavigationRailItem(
                        selected = false,
                        onClick = onSignOut,
                        icon = { Icon(Icons.Default.Logout, contentDescription = "Sign Out") },
                        label = { Text("Log Out", fontSize = 11.sp) },
                        colors = omniRailColors(),
                        modifier = Modifier.testTag("rail_sign_out")
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(OmniBg)
                ) {
                    OmniRouteScreenContent(
                        currentTab = currentTab,
                        viewModel = viewModel,
                        userEmail = userEmail,
                        onSignOut = onSignOut
                    )
                }
            }
        } else {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = OmniBg,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(
                        containerColor = OmniSurface,
                        tonalElevation = 8.dp,
                        windowInsets = WindowInsets.navigationBars,
                        modifier = Modifier.testTag("bottom_nav_bar")
                    ) {
                        NavigationBarItem(
                            selected = currentTab == NavigationTab.DASHBOARD || currentTab == NavigationTab.TRAFFIC,
                            onClick = { viewModel.setTab(NavigationTab.DASHBOARD) },
                            icon = { Icon(Icons.Default.Dashboard, contentDescription = "Dashboard") },
                            label = { Text("Dashboard", fontSize = 11.sp) },
                            colors = omniBarColors(),
                            modifier = Modifier.testTag("nav_dashboard")
                        )

                        NavigationBarItem(
                            selected = currentTab == NavigationTab.USAGE,
                            onClick = { viewModel.setTab(NavigationTab.USAGE) },
                            icon = { Icon(Icons.Default.BarChart, contentDescription = "Usage") },
                            label = { Text("Usage", fontSize = 11.sp) },
                            colors = omniBarColors(),
                            modifier = Modifier.testTag("nav_usage")
                        )

                        NavigationBarItem(
                            selected = currentTab == NavigationTab.PROVIDERS,
                            onClick = { viewModel.setTab(NavigationTab.PROVIDERS) },
                            icon = { Icon(Icons.Default.Hub, contentDescription = "Providers") },
                            label = { Text("Providers", fontSize = 11.sp) },
                            colors = omniBarColors(),
                            modifier = Modifier.testTag("nav_providers")
                        )

                        NavigationBarItem(
                            selected = currentTab == NavigationTab.COMBOS,
                            onClick = { viewModel.setTab(NavigationTab.COMBOS) },
                            icon = { Icon(Icons.AutoMirrored.Filled.AltRoute, contentDescription = "Combos") },
                            label = { Text("Combos", fontSize = 11.sp) },
                            colors = omniBarColors(),
                            modifier = Modifier.testTag("nav_combos")
                        )

                        NavigationBarItem(
                            selected = currentTab == NavigationTab.PLAYGROUND,
                            onClick = { viewModel.setTab(NavigationTab.PLAYGROUND) },
                            icon = { Icon(Icons.Default.Chat, contentDescription = "Playground") },
                            label = { Text("Playground", fontSize = 11.sp) },
                            colors = omniBarColors(),
                            modifier = Modifier.testTag("nav_playground")
                        )
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .background(OmniBg)
                ) {
                    OmniRouteScreenContent(
                        currentTab = currentTab,
                        viewModel = viewModel,
                        userEmail = userEmail,
                        onSignOut = onSignOut
                    )
                }
            }
        }
    }
}

@Composable
private fun OmniRouteScreenContent(
    currentTab: NavigationTab,
    viewModel: OmniRouteViewModel,
    userEmail: String?,
    onSignOut: () -> Unit
) {
    when (currentTab) {
        NavigationTab.DASHBOARD -> UsageDashboardScreen(
            viewModel = viewModel,
            onOpenInspector = { viewModel.setTab(NavigationTab.TRAFFIC) },
            userEmail = userEmail,
            onSignOut = onSignOut
        )
        NavigationTab.USAGE -> DashboardScreen(
            viewModel = viewModel,
            onNavigateToPlayground = { viewModel.setTab(NavigationTab.PLAYGROUND) },
            onNavigateToUsage = { viewModel.setTab(NavigationTab.DASHBOARD) },
            userEmail = userEmail,
            onSignOut = onSignOut
        )
        NavigationTab.PROVIDERS -> ProvidersScreen(viewModel = viewModel)
        NavigationTab.COMBOS -> CombosScreen(viewModel = viewModel)
        NavigationTab.PLAYGROUND -> PlaygroundScreen(viewModel = viewModel)
        NavigationTab.TRAFFIC -> TrafficScreen(viewModel = viewModel)
    }
}

@Composable
private fun omniBarColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = OmniBg,
    selectedTextColor = MaterialTheme.colorScheme.primary,
    indicatorColor = MaterialTheme.colorScheme.primary,
    unselectedIconColor = OmniTextMuted,
    unselectedTextColor = OmniTextMuted
)

@Composable
private fun omniRailColors() = NavigationRailItemDefaults.colors(
    selectedIconColor = OmniBg,
    selectedTextColor = MaterialTheme.colorScheme.primary,
    indicatorColor = MaterialTheme.colorScheme.primary,
    unselectedIconColor = OmniTextMuted,
    unselectedTextColor = OmniTextMuted
)
