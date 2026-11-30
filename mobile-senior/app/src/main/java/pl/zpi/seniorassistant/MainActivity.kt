package pl.zpi.seniorassistant

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.AndroidEntryPoint
import pl.zpi.seniorassistant.core.designsystem.SeniorBottomBar
import pl.zpi.seniorassistant.core.navigation.NavRoute
import pl.zpi.seniorassistant.core.navigation.SeniorNavHost
import pl.zpi.seniorassistant.core.notifications.ReminderNotificationRouter
import pl.zpi.seniorassistant.core.notifications.SmsNotificationRouter
import pl.zpi.seniorassistant.data.repository.SeniorSession
import pl.zpi.seniorassistant.ui.theme.SeniorAssistantTheme
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var firebaseAuth: FirebaseAuth

    @Inject
    lateinit var session: SeniorSession

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleSmsIntent(intent)
        handleReminderIntent(intent)
        setContent {
            SeniorAssistantTheme {
                MainLayout(firebaseAuth, session)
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
        val smsNumber = intent?.getStringExtra("EXTRA_SMS_NUMBER")
        if (!smsNumber.isNullOrBlank()) {
            SmsNotificationRouter.pendingPhoneNumber.value = smsNumber
            intent.removeExtra("EXTRA_SMS_NUMBER")
        }
    }
}

private fun isAuthRoute(route: String?): Boolean =
    route == NavRoute.Onboarding.route || route == NavRoute.Pairing.route

private fun needsPairing(firebaseAuth: FirebaseAuth, session: SeniorSession): Boolean {
    val user = firebaseAuth.currentUser ?: return true
    return user.isAnonymous && !session.isStandalone()
}

@Composable
fun MainLayout(firebaseAuth: FirebaseAuth, session: SeniorSession) {

    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("senior_assistant_prefs", Context.MODE_PRIVATE)
    }

    val navController = rememberNavController()

    val startDestination = remember {
        when {
            !prefs.getBoolean("onboarding_completed", false) -> NavRoute.Onboarding.route
            needsPairing(firebaseAuth, session) -> NavRoute.Pairing.route
            else -> NavRoute.Start.route
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRouteString = navBackStackEntry?.destination?.route

    DisposableEffect(firebaseAuth, navController) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            val route = navController.currentDestination?.route
            if (auth.currentUser == null && route != null && !isAuthRoute(route)) {
                navController.navigate(NavRoute.Pairing.route) {
                    popUpTo(navController.graph.id) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
        firebaseAuth.addAuthStateListener(listener)
        onDispose { firebaseAuth.removeAuthStateListener(listener) }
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
                prefs.edit().putBoolean("onboarding_completed", true).apply()
                val next = if (needsPairing(firebaseAuth, session)) {
                    NavRoute.Pairing.route
                } else {
                    NavRoute.Start.route
                }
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
