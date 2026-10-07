package pl.zpi.seniorassistant.core.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import pl.zpi.seniorassistant.feature.start.CallScreen
import pl.zpi.seniorassistant.feature.start.DialpadScreen
import pl.zpi.seniorassistant.feature.start.SmsScreen
import pl.zpi.seniorassistant.feature.start.StartScreen

@Composable
fun SeniorNavHost(
    navController: NavHostController,
    innerPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = NavRoute.Start.route,
        modifier = modifier.padding(innerPadding),
        enterTransition = { fadeIn() },
        exitTransition = { fadeOut() },
        popEnterTransition = { fadeIn() },
        popExitTransition = { fadeOut() }
    ) {

        composable(NavRoute.Start.route) {
            StartScreen(
                onCallClick = { navController.navigate(NavRoute.Call.route) },
<<<<<<< HEAD
                onSmsClick = { /* TODO */ },
=======
                onSmsClick = { navController.navigate(NavRoute.Sms.route) },
>>>>>>> refs/rewritten/chore-frontend-merge-main-into-feat-web-ui-and-resolve-conflicts
                onPhotosClick = { /* TODO */ }
            )
        }

        composable(NavRoute.Call.route) {
            CallScreen(
                onBackClick = { navController.popBackStack() },
                onDialpadClick = { navController.navigate(NavRoute.Dialpad.route) }
            )
        }

        composable(NavRoute.Dialpad.route) {
            DialpadScreen(
                onBackClick = { navController.popBackStack() }
            )
        }

<<<<<<< HEAD
=======
        composable(NavRoute.Sms.route) {
            SmsScreen(
                onBackClick = { navController.popBackStack() }
            )
        }

>>>>>>> refs/rewritten/chore-frontend-merge-main-into-feat-web-ui-and-resolve-conflicts
        composable(NavRoute.Reminders.route) { Text("Przypomnienia", modifier = Modifier.padding(innerPadding)) }
        composable(NavRoute.Calendar.route) { Text("Kalendarz", modifier = Modifier.padding(innerPadding)) }
        composable(NavRoute.Alarm.route) { Text("Alarm", modifier = Modifier.padding(innerPadding)) }
    }
}