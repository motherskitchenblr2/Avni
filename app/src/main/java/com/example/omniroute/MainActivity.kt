package com.example.omniroute

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.omniroute.ui.NavigationTab
import com.example.omniroute.ui.OmniRouteViewModel
import com.example.omniroute.ui.screens.*
import com.example.omniroute.ui.theme.*

class MainActivity : ComponentActivity() {

    private val viewModel: OmniRouteViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OmniRouteTheme {
                OmniRouteApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun OmniRouteApp(viewModel: OmniRouteViewModel) {
    val currentTab by viewModel.currentTab.collectAsState()

    // Handle back button smoothly for secondary screens
    if (currentTab != NavigationTab.DASHBOARD) {
        BackHandler {
            if (currentTab == NavigationTab.TRAFFIC) {
                viewModel.setTab(NavigationTab.USAGE)
            } else {
                viewModel.setTab(NavigationTab.DASHBOARD)
            }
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
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(OmniBg)
                ) {
                    OmniRouteScreenContent(
                        currentTab = currentTab,
                        viewModel = viewModel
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
                            selected = currentTab == NavigationTab.DASHBOARD,
                            onClick = { viewModel.setTab(NavigationTab.DASHBOARD) },
                            icon = { Icon(Icons.Default.Dashboard, contentDescription = "Dashboard") },
                            label = { Text("Dashboard", fontSize = 11.sp) },
                            colors = omniBarColors(),
                            modifier = Modifier.testTag("nav_dashboard")
                        )

                        NavigationBarItem(
                            selected = currentTab == NavigationTab.USAGE || currentTab == NavigationTab.TRAFFIC,
                            onClick = { viewModel.setTab(NavigationTab.USAGE) },
                            icon = { Icon(Icons.Default.BarChart, contentDescription = "API Usage") },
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
                        viewModel = viewModel
                    )
                }
            }
        }
    }
}

@Composable
private fun OmniRouteScreenContent(
    currentTab: NavigationTab,
    viewModel: OmniRouteViewModel
) {
    when (currentTab) {
        NavigationTab.DASHBOARD -> DashboardScreen(
            viewModel = viewModel,
            onNavigateToPlayground = { viewModel.setTab(NavigationTab.PLAYGROUND) },
            onNavigateToUsage = { viewModel.setTab(NavigationTab.USAGE) }
        )
        NavigationTab.USAGE -> UsageDashboardScreen(
            viewModel = viewModel,
            onOpenInspector = { viewModel.setTab(NavigationTab.TRAFFIC) }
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
    selectedTextColor = OmniCyan,
    indicatorColor = OmniCyan,
    unselectedIconColor = OmniTextMuted,
    unselectedTextColor = OmniTextMuted
)

@Composable
private fun omniRailColors() = NavigationRailItemDefaults.colors(
    selectedIconColor = OmniBg,
    selectedTextColor = OmniCyan,
    indicatorColor = OmniCyan,
    unselectedIconColor = OmniTextMuted,
    unselectedTextColor = OmniTextMuted
)
