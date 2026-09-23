package pl.zpi.seniorassistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dagger.hilt.android.AndroidEntryPoint
import pl.zpi.seniorassistant.core.designsystem.SeniorBottomBar
import pl.zpi.seniorassistant.core.designsystem.SeniorTopBar
import pl.zpi.seniorassistant.core.navigation.NavRoute
import pl.zpi.seniorassistant.core.navigation.SeniorNavHost

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            // TODO our theme
            MainLayout()
        }
    }
}

@Composable
fun MainLayout() {
    val navController = rememberNavController()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRouteString = navBackStackEntry?.destination?.route

    val currentNavRoute = when (currentRouteString) {
        NavRoute.Start.route -> NavRoute.Start
        NavRoute.Reminders.route -> NavRoute.Reminders
        NavRoute.Calendar.route -> NavRoute.Calendar
        NavRoute.Alarm.route -> NavRoute.Alarm
        else -> NavRoute.Start
    }

    Scaffold(
        containerColor = Color(0xFFF5F5F5),
        topBar = { SeniorTopBar() },
        bottomBar = {
            SeniorBottomBar(
                currentRoute = currentNavRoute,
                onNavigate = { route ->
                    navController.navigate(route.route) {
                        popUpTo(navController.graph.startDestinationId) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }
    ) { innerPadding ->
        // Wywołujemy nasz czysty komponent nawigacyjny
        SeniorNavHost(
            navController = navController,
            innerPadding = innerPadding
        )
    }
}