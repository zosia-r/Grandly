package pl.zpi.seniorassistant.core.designsystem

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.core.navigation.NavRoute

@Composable
fun SeniorBottomBar(
    currentRoute: NavRoute,
    onNavigate: (NavRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = Color(0xFF7B1FA2),
        selectedTextColor = Color(0xFF1C1B1F),
        indicatorColor = Color(0xFFF3E5F5),
        unselectedIconColor = Color.Gray,
        unselectedTextColor = Color.Gray
    )

    NavigationBar(
        modifier = modifier,
        containerColor = Color.White
    ) {
        NavigationBarItem(
            icon = { Icon(Icons.Default.Home, contentDescription = null) },
            label = { Text(stringResource(R.string.nav_start)) },
            selected = currentRoute == NavRoute.Start,
            onClick = { onNavigate(NavRoute.Start) },
            colors = itemColors
        )
        NavigationBarItem(
            icon = { Icon(Icons.Default.Notifications, contentDescription = null) },
            label = { Text(stringResource(R.string.nav_reminders)) },
            selected = currentRoute == NavRoute.Reminders,
            onClick = { onNavigate(NavRoute.Reminders) },
            colors = itemColors
        )
        NavigationBarItem(
            icon = { Icon(Icons.Default.DateRange, contentDescription = null) },
            label = { Text(stringResource(R.string.nav_calendar)) },
            selected = currentRoute == NavRoute.Calendar,
            onClick = { onNavigate(NavRoute.Calendar) },
            colors = itemColors
        )
        NavigationBarItem(
            icon = { Icon(Icons.Default.Alarm, contentDescription = null) },
            label = { Text(stringResource(R.string.nav_alarm)) },
            selected = currentRoute == NavRoute.Alarm,
            onClick = { onNavigate(NavRoute.Alarm) },
            colors = itemColors
        )
    }
}