package com.fullthrottlediag.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.fullthrottlediag.app.BuildConfig
import com.fullthrottlediag.app.core.model.ShopFeatures
import com.fullthrottlediag.app.ui.navigation.Screen
import com.fullthrottlediag.app.ui.navigation.bottomNavItemsFor
import com.fullthrottlediag.app.ui.theme.FtdCyan
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray900
import com.fullthrottlediag.app.ui.theme.FtdGray950

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FtdBottomNavBar(
    navController: NavController,
    sessionsTabBadgeCount: Int = 0,
    shopFeatures: ShopFeatures = ShopFeatures(),
) {
    val backstackEntry = navController.currentBackStackEntryAsState()
    val currentRoute   = backstackEntry.value?.destination?.route
    val items = bottomNavItemsFor(shopFeatures)

    Column {
        NavigationBar(
            tonalElevation = 0.dp,
            containerColor = FtdGray900,
            windowInsets = WindowInsets(0),
        ) {
            items.forEach { item ->
                val selected = currentRoute == item.screen.route
                val showSessionsBadge = item.screen == Screen.Sessions && sessionsTabBadgeCount > 0
                NavigationBarItem(
                    selected = selected,
                    onClick  = {
                        if (currentRoute != item.screen.route) {
                            navController.navigate(item.screen.route) {
                                if (item.screen == Screen.Dashboard) {
                                    popUpTo(0) { inclusive = true }
                                } else {
                                    popUpTo(navController.graph.startDestinationId) { saveState = true }
                                    restoreState = true
                                }
                                launchSingleTop = true
                            }
                        }
                    },
                    icon = {
                        val iconContent: @Composable () -> Unit = {
                            if (item.iconRes != null) {
                                Icon(
                                    painter = painterResource(id = item.iconRes),
                                    contentDescription = item.label,
                                    modifier = Modifier.size(24.dp),
                                )
                            } else if (item.icon != null) {
                                Icon(item.icon, contentDescription = item.label)
                            }
                        }
                        if (showSessionsBadge) {
                            BadgedBox(
                                badge = {
                                    Badge(containerColor = FtdCyan, contentColor = FtdGray950) {
                                        val label = if (sessionsTabBadgeCount > 9) "9+" else sessionsTabBadgeCount.toString()
                                        Text(label)
                                    }
                                },
                            ) {
                                iconContent()
                            }
                        } else {
                            iconContent()
                        }
                    },
                    label = { Text(item.label) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = FtdCyan,
                        selectedTextColor = FtdCyan,
                        unselectedIconColor = FtdGray400,
                        unselectedTextColor = FtdGray400,
                        indicatorColor = FtdCyan.copy(alpha = 0.12f),
                    ),
                )
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            color = FtdGray950,
        ) {
            Text(
                text = "build ${BuildConfig.BUILD_NUMBER}",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp),
                textAlign = TextAlign.Center,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = FtdGray400.copy(alpha = 0.65f),
            )
        }
    }
}
