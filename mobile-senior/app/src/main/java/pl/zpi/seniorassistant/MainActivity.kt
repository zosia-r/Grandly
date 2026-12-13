package pl.zpi.seniorassistant

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dagger.hilt.android.AndroidEntryPoint
import pl.zpi.seniorassistant.ui.designsystem.SeniorBottomBar
import pl.zpi.seniorassistant.ui.navigation.NavRoute
import pl.zpi.seniorassistant.navigation.SeniorNavHost
import pl.zpi.seniorassistant.ui.navigation.ReminderNotificationRouter
import pl.zpi.seniorassistant.ui.navigation.SmsNotificationRouter
import pl.zpi.seniorassistant.core.notifications.MessageNotifier
import pl.zpi.seniorassistant.ui.theme.SeniorAssistantTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleSmsIntent(intent)
        handleReminderIntent(intent)
        setContent {
            SeniorAssistantTheme {
                MainLayout()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleSmsIntent(intent)
        handleReminderIntent(intent)
    }

    private fun handleReminderIntent(intent: Intent?) {
        ReminderNotificationRouter.consumeIntent(intent)?.let {
            ReminderNotificationRouter.pendingReminder.value = it
        }
    }

    private fun handleSmsIntent(intent: Intent?) {
        val smsNumber = intent?.getStringExtra(MessageNotifier.EXTRA_SMS_NUMBER)
        if (!smsNumber.isNullOrBlank()) {
            SmsNotificationRouter.pendingPhoneNumber.value = smsNumber
            intent.removeExtra(MessageNotifier.EXTRA_SMS_NUMBER)
        }
    }
}

private fun isAuthRoute(route: String?): Boolean =
    route == NavRoute.Onboarding.route || route == NavRoute.Pairing.route

@Composable
fun MainLayout(viewModel: MainViewModel = hiltViewModel()) {

    val navController = rememberNavController()

    val startDestination = viewModel.startDestination

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRouteString = navBackStackEntry?.destination?.route

    LaunchedEffect(navController) {
        viewModel.signedOut().collect {
            val route = navController.currentDestination?.route
            if (route != null && !isAuthRoute(route)) {
                navController.navigate(NavRoute.Pairing.route) {
                    popUpTo(navController.graph.id) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
    }

    val pendingSmsNumber by SmsNotificationRouter.pendingPhoneNumber.collectAsState()

    LaunchedEffect(pendingSmsNumber, currentRouteString) {
        if (pendingSmsNumber != null && currentRouteString != null && !isAuthRoute(currentRouteString)) {
            if (currentRouteString != NavRoute.Sms.route) {
                navController.navigate(NavRoute.Sms.route) {
                    popUpTo(NavRoute.Sms.route)
                    launchSingleTop = true
                }
            }
        }
    }

    val pendingReminder by ReminderNotificationRouter.pendingReminder.collectAsState()

    LaunchedEffect(pendingReminder, currentRouteString) {
        val target = pendingReminder ?: return@LaunchedEffect
        if (currentRouteString == null || isAuthRoute(currentRouteString)) return@LaunchedEffect
        ReminderNotificationRouter.pendingReminder.value = null

        val routes = ReminderNotificationRouter.routesFor(target)
        navController.navigate(routes.listRoute) {
            popUpTo(NavRoute.Start.route) { inclusive = false }
            launchSingleTop = true
        }
        navController.navigate(routes.detailRoute)
    }

    val currentNavRoute = when (currentRouteString) {
        NavRoute.Start.route -> NavRoute.Start
        NavRoute.Reminders.route -> NavRoute.Reminders
        NavRoute.Calendar.route -> NavRoute.Calendar
        else -> null
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (currentNavRoute != null) {
                SeniorBottomBar(
                    currentRoute = currentNavRoute,
                    onNavigate = { route ->
                        if (route != currentNavRoute) {
                            navController.navigate(route.route) {
                                popUpTo(NavRoute.Start.route) { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        SeniorNavHost(
            navController = navController,
            startDestination = startDestination,
            innerPadding = innerPadding,
            onOnboardingFinished = {
                val next = viewModel.onOnboardingFinished()
                navController.navigate(next) {
                    popUpTo(NavRoute.Onboarding.route) { inclusive = true }
                }
            },
            onPaired = {
                navController.navigate(NavRoute.Start.route) {
                    popUpTo(NavRoute.Pairing.route) { inclusive = true }
                    launchSingleTop = true
                }
            }
        )
    }
}
