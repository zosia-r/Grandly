package pl.zpi.seniorassistant

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dagger.hilt.android.AndroidEntryPoint
import pl.zpi.seniorassistant.core.designsystem.SeniorBottomBar
import pl.zpi.seniorassistant.core.designsystem.SeniorTopBar
import pl.zpi.seniorassistant.core.navigation.NavRoute
import pl.zpi.seniorassistant.core.navigation.SeniorNavHost
import pl.zpi.seniorassistant.core.utils.SmsNotificationRouter
import pl.zpi.seniorassistant.feature.start.OnboardingScreen
import androidx.compose.runtime.setValue

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleSmsIntent(intent)
        setContent {
            // TODO our theme
            MainLayout()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleSmsIntent(intent)
    }

    private fun handleSmsIntent(intent: Intent?) {
        val smsNumber = intent?.getStringExtra("EXTRA_SMS_NUMBER")
        if (!smsNumber.isNullOrBlank()) {
            SmsNotificationRouter.pendingPhoneNumber.value = smsNumber
            intent.removeExtra("EXTRA_SMS_NUMBER")
        }
    }
}

@Composable
fun MainLayout() {

    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("senior_assistant_prefs", Context.MODE_PRIVATE)
    }

    var isOnboardingCompleted by remember {
        mutableStateOf(prefs.getBoolean("onboarding_completed", false))
    }

    if (!isOnboardingCompleted) {
        OnboardingScreen(
            onFinishOnboarding = {
                prefs.edit().putBoolean("onboarding_completed", true).apply()
                isOnboardingCompleted = true
            }
        )
        return
    }

    val navController = rememberNavController()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRouteString = navBackStackEntry?.destination?.route

    val pendingSmsNumber by SmsNotificationRouter.pendingPhoneNumber.collectAsState()

    LaunchedEffect(pendingSmsNumber, currentRouteString) {
        if (pendingSmsNumber != null && currentRouteString != null) {
            if (currentRouteString != NavRoute.Sms.route) {
                navController.navigate(NavRoute.Sms.route) {
                    launchSingleTop = true
                }
            }
        }
    }

    val currentNavRoute = when (currentRouteString) {
        NavRoute.Start.route -> NavRoute.Start
        NavRoute.Reminders.route -> NavRoute.Reminders
        NavRoute.Calendar.route -> NavRoute.Calendar
        NavRoute.Alarm.route -> NavRoute.Alarm
        else -> NavRoute.Start
    }

    Scaffold(
        containerColor = Color(0xFFF7F2FA),
        topBar = { SeniorTopBar() },
        bottomBar = {
            SeniorBottomBar(
                currentRoute = currentNavRoute,
                onNavigate = { route ->
                    if (route == NavRoute.Start) {
                        navController.navigate(route.route) {
                            popUpTo(navController.graph.startDestinationId) {
                                inclusive = true
                            }
                            launchSingleTop = true
                        }
                    } else {
                        navController.navigate(route.route) {
                            popUpTo(navController.graph.startDestinationId) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        SeniorNavHost(
            navController = navController,
            innerPadding = innerPadding
        )
    }
}