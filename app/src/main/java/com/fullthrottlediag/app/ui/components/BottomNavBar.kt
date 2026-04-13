package com.fullthrottlediag.app.ui.components

import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.fullthrottlediag.app.ui.navigation.Screen
import com.fullthrottlediag.app.ui.navigation.bottomNavItems

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FtdBottomNavBar(
    navController: NavController,
    sessionsTabBadgeCount: Int = 0,
) {
    val backstackEntry = navController.currentBackStackEntryAsState()
    val currentRoute   = backstackEntry.value?.destination?.route

    NavigationBar(tonalElevation = 0.dp) {
        bottomNavItems.forEach { item ->
            val showSessionsBadge = item.screen == Screen.Sessions && sessionsTabBadgeCount > 0
            NavigationBarItem(
                selected = currentRoute == item.screen.route,
                onClick  = {
                    if (currentRoute != item.screen.route) {
                        navController.navigate(item.screen.route) {
                            popUpTo(navController.graph.startDestinationId) { saveState = true }
                            launchSingleTop = true
                            restoreState    = true
                        }
                    }
                },
                icon = {
                    if (showSessionsBadge) {
                        BadgedBox(
                            badge = {
                                Badge {
                                    val label = if (sessionsTabBadgeCount > 9) "9+" else sessionsTabBadgeCount.toString()
                                    Text(label)
                                }
                            },
                        ) {
                            Icon(item.icon, contentDescription = item.label)
                        }
                    } else {
                        Icon(item.icon, contentDescription = item.label)
                    }
                },
                label = { Text(item.label) },
            )
        }
    }
}
