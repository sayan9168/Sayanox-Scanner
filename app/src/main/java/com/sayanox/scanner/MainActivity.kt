package com.sayanox.scanner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.sayanox.scanner.ui.ScannerViewModel
import com.sayanox.scanner.ui.screens.HistoryScreen
import com.sayanox.scanner.ui.screens.LanScreen
import com.sayanox.scanner.ui.screens.ScannerScreen
import com.sayanox.scanner.ui.theme.DarkBackground
import com.sayanox.scanner.ui.theme.DarkSurface
import com.sayanox.scanner.ui.theme.NeonCyan
import com.sayanox.scanner.ui.theme.SayanoxScannerTheme
import com.sayanox.scanner.ui.theme.TextMuted

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SayanoxScannerTheme {
                val navController = rememberNavController()
                val viewModel: ScannerViewModel = viewModel()
                val backStack by navController.currentBackStackEntryAsState()
                val currentRoute = backStack?.destination?.route

                val tabs = listOf(
                    Tab("scan", "SCAN", Icons.Outlined.Security),
                    Tab("lan", "LAN", Icons.Filled.Wifi),
                    Tab("history", "HISTORY", Icons.Filled.History)
                )

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = DarkBackground,
                    bottomBar = {
                        NavigationBar(containerColor = DarkSurface) {
                            tabs.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentRoute == tab.route,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo("scan") { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = NeonCyan,
                                        selectedTextColor = NeonCyan,
                                        unselectedIconColor = TextMuted,
                                        unselectedTextColor = TextMuted,
                                        indicatorColor = NeonCyan.copy(alpha = 0.12f)
                                    )
                                )
                            }
                        }
                    }
                ) { padding ->
                    NavHost(
                        navController = navController,
                        startDestination = "scan",
                        modifier = Modifier.padding(padding)
                    ) {
                        composable("scan") { ScannerScreen(viewModel) }
                        composable("lan") { LanScreen(viewModel) }
                        composable("history") { HistoryScreen(viewModel) }
                    }
                }
            }
        }
    }
}

private data class Tab(
    val route: String,
    val label: String,
    val icon: ImageVector
)
