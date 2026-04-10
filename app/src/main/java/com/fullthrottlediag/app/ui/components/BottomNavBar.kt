package com.fullthrottlediag.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.fullthrottlediag.app.ui.navigation.Screen
import com.fullthrottlediag.app.ui.navigation.bottomNavItems
import com.fullthrottlediag.app.ui.navigation.isBottomNavItemSelected
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdMutedText

@Composable
fun FtdBottomNavBar(
    navController: NavController,
    showLiveDot: Boolean,
) {
    val backstackEntry = navController.currentBackStackEntryAsState()
    val currentRoute = backstackEntry.value?.destination?.route

    NavigationBar(tonalElevation = 0.dp) {
        bottomNavItems.forEach { item ->
            val selected = isBottomNavItemSelected(item, currentRoute)
            NavigationBarItem(
                selected = selected,
                onClick = {
                    if (!selected) {
                        val dest = when (item.screen) {
                            Screen.DtcLookup -> Screen.DtcLookup.withCode("P0300")
                            else -> item.screen.route
                        }
                        navController.navigate(dest) {
                            popUpTo(navController.graph.startDestinationId) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                },
                icon = {
                    Box {
                        Icon(item.icon, contentDescription = item.label)
                        if (item.screen == Screen.LiveData && showLiveDot) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(FtdAmber),
                            )
                        }
                    }
                },
                label = {
                    Text(
                        item.label,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.5.sp,
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = FtdAmber,
                    selectedTextColor = FtdAmber,
                    unselectedIconColor = FtdMutedText,
                    unselectedTextColor = FtdMutedText,
                    indicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                ),
            )
        }
    }
}
