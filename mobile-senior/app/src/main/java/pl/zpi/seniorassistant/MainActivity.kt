package pl.zpi.seniorassistant

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.AndroidEntryPoint
import pl.zpi.seniorassistant.core.designsystem.SeniorBottomBar
import pl.zpi.seniorassistant.core.designsystem.SeniorTopBar
import pl.zpi.seniorassistant.core.navigation.NavRoute
import pl.zpi.seniorassistant.core.navigation.SeniorNavHost
import pl.zpi.seniorassistant.core.notifications.SmsNotificationRouter
import pl.zpi.seniorassistant.feature.start.OnboardingScreen
import pl.zpi.seniorassistant.feature.start.QRScannerScreen
import pl.zpi.seniorassistant.ui.theme.SeniorAssistantTheme
import androidx.compose.runtime.setValue
import javax.inject.Inject
import androidx.compose.material3.MaterialTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var firebaseAuth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleSmsIntent(intent)
        setContent {
            SeniorAssistantTheme {
                MainLayout(firebaseAuth)
            }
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
fun MainLayout(firebaseAuth: FirebaseAuth) {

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

    // Paired = signed in to Firebase as the senior; Firebase keeps the session across restarts
    var isPaired by remember {
        mutableStateOf(firebaseAuth.currentUser != null)
    }

    // Back to the scanner when the session ends.
    DisposableEffect(firebaseAuth) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            if (auth.currentUser == null) isPaired = false
        }
        firebaseAuth.addAuthStateListener(listener)
        onDispose { firebaseAuth.removeAuthStateListener(listener) }
    }

    if (!isPaired) {
        QRScannerScreen(
            onPaired = { isPaired = true }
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
        containerColor = MaterialTheme.colorScheme.background,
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