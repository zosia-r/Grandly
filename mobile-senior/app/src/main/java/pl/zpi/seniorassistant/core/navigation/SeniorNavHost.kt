package pl.zpi.seniorassistant.core.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import pl.zpi.seniorassistant.feature.calendar.AddEventScreen
import pl.zpi.seniorassistant.feature.reminders.AddReminderScreen
import pl.zpi.seniorassistant.feature.reminders.ReminderConfirmationScreen
import pl.zpi.seniorassistant.feature.reminders.RemindersScreen
import pl.zpi.seniorassistant.feature.start.CallConfirmationScreen
import pl.zpi.seniorassistant.feature.start.CallScreen
import pl.zpi.seniorassistant.feature.start.DialpadScreen
import pl.zpi.seniorassistant.feature.start.sms.SmsScreen
import pl.zpi.seniorassistant.feature.start.StartScreen
import pl.zpi.seniorassistant.feature.calendar.CalendarScreen
import pl.zpi.seniorassistant.feature.start.photos.PhotosScreen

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
                onSmsClick = { navController.navigate(NavRoute.Sms.route) },
                onPhotosClick = { navController.navigate(NavRoute.Photos.route) }
            )
        }

        composable(NavRoute.Call.route) {
            CallScreen(
                onBackClick = { navController.popBackStack() },
                onDialpadClick = { navController.navigate(NavRoute.Dialpad.createRoute(isSmsMode = false)) },
                onContactClick = { name, number, contactId ->
                    navController.navigate(NavRoute.CallConfirmation.createRoute(name, number, contactId))
                }
            )
        }

        composable(
            route = NavRoute.CallConfirmation.route,
            arguments = listOf(
                navArgument("contactName") { type = NavType.StringType },
                navArgument("contactNumber") { type = NavType.StringType },
                navArgument("contactId") {
                    type = NavType.LongType
                    defaultValue = 0L
                }
            )
        ) { backStackEntry ->
            val rawName = backStackEntry.arguments?.getString("contactName") ?: ""
            val rawNumber = backStackEntry.arguments?.getString("contactNumber") ?: ""

            val decodedName = android.net.Uri.decode(rawName)
            val decodedNumber = android.net.Uri.decode(rawNumber)

            CallConfirmationScreen(
                contactName = decodedName,
                contactNumber = decodedNumber,
                onCancelClick = { navController.popBackStack() }
            )
        }

        composable(
            route = NavRoute.Dialpad.route,
            arguments = listOf(
                navArgument("isSmsMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val isSmsMode = backStackEntry.arguments?.getBoolean("isSmsMode") ?: false
            DialpadScreen(
                onBackClick = { navController.popBackStack() },
                isSmsMode = isSmsMode
            )
        }

        composable(NavRoute.Sms.route) {
            SmsScreen(
                onBackClick = { navController.popBackStack() },
                onDialpadClick = { navController.navigate(NavRoute.Dialpad.createRoute(isSmsMode = true)) }
            )
        }

        composable(NavRoute.Photos.route) {
            PhotosScreen(
                onBackClick = { navController.popBackStack() }
            )
        }

        composable(NavRoute.Reminders.route) {
            RemindersScreen(
                onAddNewClick = { navController.navigate(NavRoute.AddReminder.route) },
                onReminderClick = { reminderId ->
                    navController.navigate(NavRoute.ReminderConfirmation.createRoute(reminderId))
                }
            )
        }

        composable(NavRoute.AddReminder.route) {
            AddReminderScreen(
                onBackClick = { navController.popBackStack() },
                onReminderSaved = { navController.popBackStack() }
            )
        }

        composable(
            route = NavRoute.ReminderConfirmation.route,
            arguments = listOf(navArgument("reminderId") { type = NavType.LongType })
        ) { backStackEntry ->
            val reminderId = backStackEntry.arguments?.getLong("reminderId") ?: 0L
            ReminderConfirmationScreen(
                reminderId = reminderId,
                onBackClick = { navController.popBackStack() },
                onActionDone = { navController.popBackStack() }
            )
        }

        composable(NavRoute.Calendar.route) {
            CalendarScreen(
                onAddEventClick = { navController.navigate(NavRoute.AddEvent.route) }
            )
        }

        composable(NavRoute.AddEvent.route) {
            AddEventScreen(
                onBackClick = { navController.popBackStack() },
                onEventSaved = { navController.popBackStack() }
            )
        }

        composable(NavRoute.Alarm.route) { Text("Alarm", modifier = Modifier.padding(innerPadding)) }
    }
}