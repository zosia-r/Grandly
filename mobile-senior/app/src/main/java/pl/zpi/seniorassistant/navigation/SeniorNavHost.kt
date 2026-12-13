package pl.zpi.seniorassistant.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.ui.navigation.NavRoute
import pl.zpi.seniorassistant.feature.voice.VoiceEntryScreen
import pl.zpi.seniorassistant.feature.voice.VoiceReminderCard
import pl.zpi.seniorassistant.feature.calendar.AddEventScreen
import pl.zpi.seniorassistant.feature.reminders.AddReminderScreen
import pl.zpi.seniorassistant.feature.reminders.ReminderConfirmationScreen
import pl.zpi.seniorassistant.feature.reminders.RemindersScreen
import pl.zpi.seniorassistant.feature.start.CallConfirmationScreen
import pl.zpi.seniorassistant.feature.start.CallScreen
import pl.zpi.seniorassistant.feature.start.DialpadScreen
import pl.zpi.seniorassistant.feature.start.OnboardingScreen
import pl.zpi.seniorassistant.feature.start.QRScannerScreen
import pl.zpi.seniorassistant.feature.start.sms.SmsConversationScreen
import pl.zpi.seniorassistant.feature.start.sms.SmsScreen
import pl.zpi.seniorassistant.feature.start.StartScreen
import pl.zpi.seniorassistant.feature.calendar.CalendarScreen
import pl.zpi.seniorassistant.feature.calendar.CalendarConfirmationScreen
import pl.zpi.seniorassistant.feature.start.photos.PHOTO_ID_ARG
import pl.zpi.seniorassistant.feature.start.photos.PhotosCameraScreen
import pl.zpi.seniorassistant.feature.start.photos.PhotosFullscreenScreen
import pl.zpi.seniorassistant.feature.start.photos.PhotosScreen
import pl.zpi.seniorassistant.feature.start.photos.PhotosViewerScreen
import pl.zpi.seniorassistant.feature.start.photos.greetingCard.GreetingCardScreen
import java.time.LocalDate
import pl.zpi.seniorassistant.feature.start.sos.SosConfirmationScreen

@Composable
fun SeniorNavHost(
    navController: NavHostController,
    startDestination: String,
    innerPadding: PaddingValues,
    onOnboardingFinished: () -> Unit,
    onPaired: () -> Unit,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier.padding(innerPadding),
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = { ExitTransition.None }
    ) {

        composable(NavRoute.Onboarding.route) {
            ScreenPane(stringResource(R.string.pane_onboarding)) {
                OnboardingScreen(onFinishOnboarding = onOnboardingFinished)
            }
        }

        composable(NavRoute.Pairing.route) {
            ScreenPane(stringResource(R.string.pane_pairing)) {
                QRScannerScreen(onPaired = onPaired, onSkipped = onPaired)
            }
        }

        composable(NavRoute.Start.route) {
            ScreenPane(stringResource(R.string.pane_start)) {
                StartScreen(
                    onCallClick = { navController.navigate(NavRoute.Call.route) },
                    onSmsClick = { navController.navigate(NavRoute.Sms.route) },
                    onPhotosClick = { navController.navigate(NavRoute.Photos.route) },
                    onSosClick = { navController.navigate(NavRoute.SosConfirmation.route) },
                    onConnectCaregiverClick = { navController.navigate(NavRoute.Pairing.route) }
                )
            }
        }

        composable(NavRoute.Call.route) {
            ScreenPane(stringResource(R.string.pane_call)) {
                CallScreen(
                    onBackClick = { navController.popBackStack() },
                    onDialpadClick = { navController.navigate(NavRoute.Dialpad.createRoute(isSmsMode = false)) },
                    onContactClick = { name, number, contactId ->
                        navController.navigate(NavRoute.CallConfirmation.createRoute(name, number, contactId))
                    }
                )
            }
        }

        composable(NavRoute.SosConfirmation.route) {
            ScreenPane(stringResource(R.string.pane_sos)) {
                SosConfirmationScreen(
                    onDone = { navController.popBackStack() }
                )
            }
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

            ScreenPane(stringResource(R.string.pane_call_confirmation)) {
                CallConfirmationScreen(
                    contactName = decodedName,
                    contactNumber = decodedNumber,
                    onCancelClick = { navController.popBackStack() }
                )
            }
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
            ScreenPane(stringResource(R.string.pane_dialpad)) {
                DialpadScreen(
                    onBackClick = { navController.popBackStack() },
                    isSmsMode = isSmsMode
                )
            }
        }

        composable(NavRoute.Sms.route) {
            ScreenPane(stringResource(R.string.pane_sms)) {
                SmsScreen(
                    onBackClick = { navController.popBackStack() },
                    onContactClick = { contact ->
                        navController.navigate(NavRoute.SmsConversation.createRoute(contact.name, contact.number))
                    },
                    onDialpadClick = { navController.navigate(NavRoute.Dialpad.createRoute(isSmsMode = true)) }
                )
            }
        }

        composable(
            route = NavRoute.SmsConversation.route,
            arguments = listOf(
                navArgument("contactName") { type = NavType.StringType },
                navArgument("contactNumber") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val rawName = backStackEntry.arguments?.getString("contactName") ?: ""
            val rawNumber = backStackEntry.arguments?.getString("contactNumber") ?: ""

            ScreenPane(stringResource(R.string.pane_sms_conversation, android.net.Uri.decode(rawName))) {
                SmsConversationScreen(
                    contactName = android.net.Uri.decode(rawName),
                    contactNumber = android.net.Uri.decode(rawNumber),
                    onBackClick = { navController.popBackStack() }
                )
            }
        }

        composable(NavRoute.Photos.route) {
            ScreenPane(stringResource(R.string.pane_photos)) {
                PhotosScreen(
                    onBackClick = { navController.popBackStack() },
                    onPhotoClick = { photoId ->
                        navController.navigate(NavRoute.PhotosViewer.createRoute(photoId))
                    },
                    onTakePhotoClick = { navController.navigate(NavRoute.PhotosCamera.route) },
                    onCreateCardClick = { navController.navigate(NavRoute.GreetingCard.route) }
                )
            }
        }

        composable(
            route = NavRoute.PhotosViewer.route,
            arguments = listOf(navArgument(PHOTO_ID_ARG) { type = NavType.LongType })
        ) {
            ScreenPane(stringResource(R.string.pane_photos_viewer)) {
                PhotosViewerScreen(
                    onBackClick = { navController.popBackStack() },
                    onPhotoClick = { photoId ->
                        navController.navigate(NavRoute.PhotosFullscreen.createRoute(photoId))
                    },
                    onTakePhotoClick = { navController.navigate(NavRoute.PhotosCamera.route) }
                )
            }
        }

        composable(
            route = NavRoute.PhotosFullscreen.route,
            arguments = listOf(navArgument(PHOTO_ID_ARG) { type = NavType.LongType })
        ) {
            ScreenPane(stringResource(R.string.pane_photos_fullscreen)) {
                PhotosFullscreenScreen(
                    onReturnClick = { navController.popBackStack() }
                )
            }
        }

        composable(NavRoute.PhotosCamera.route) {
            ScreenPane(stringResource(R.string.pane_photos_camera)) {
                PhotosCameraScreen(
                    onCancel = { navController.popBackStack() }
                )
            }
        }

        composable(NavRoute.GreetingCard.route) {
            ScreenPane(stringResource(R.string.pane_greeting_card)) {
                GreetingCardScreen(
                    onBackClick = { navController.popBackStack() },
                    onFinished = { navController.popBackStack() }
                )
            }
        }

        composable(NavRoute.Reminders.route) {
            ScreenPane(stringResource(R.string.pane_reminders)) {
                RemindersScreen(
                    onAddNewClick = { navController.navigate(NavRoute.AddReminder.route) },
                    onReminderClick = { reminderId ->
                        navController.navigate(NavRoute.ReminderConfirmation.createRoute(reminderId))
                    },
                    topContent = {
                        VoiceReminderCard(onClick = { navController.navigate(NavRoute.VoiceExercise.route) })
                    }
                )
            }
        }

        composable(NavRoute.AddReminder.route) {
            ScreenPane(stringResource(R.string.pane_add_reminder)) {
                AddReminderScreen(
                    onBackClick = { navController.popBackStack() },
                    onReminderSaved = { navController.popBackStack() }
                )
            }
        }

        composable(
            route = NavRoute.ReminderConfirmation.route,
            arguments = listOf(navArgument("reminderId") { type = NavType.LongType })
        ) { backStackEntry ->
            val reminderId = backStackEntry.arguments?.getLong("reminderId") ?: 0L
            ScreenPane(stringResource(R.string.pane_reminder_confirmation)) {
                ReminderConfirmationScreen(
                    reminderId = reminderId,
                    onBackClick = { navController.popBackStack() },
                    onActionDone = { navController.popBackStack() }
                )
            }
        }

        composable(
            route = NavRoute.CalendarConfirmation.route,
            arguments = listOf(navArgument("eventId") { type = NavType.LongType })
        ) { backStackEntry ->
            val eventId = backStackEntry.arguments?.getLong("eventId") ?: 0L
            ScreenPane(stringResource(R.string.pane_calendar_confirmation)) {
                CalendarConfirmationScreen(
                    eventId = eventId,
                    onBackClick = { navController.popBackStack() },
                    onActionDone = { navController.popBackStack() }
                )
            }
        }

        composable(NavRoute.Calendar.route) {
            ScreenPane(stringResource(R.string.pane_calendar)) {
                CalendarScreen(
                    onAddEventClick = { navController.navigate(NavRoute.AddEvent.createRoute()) },
                    onDayClick = { date ->
                        navController.navigate(NavRoute.AddEvent.createRoute(date))
                    },
                    onEventClick = { eventId ->
                        navController.navigate(NavRoute.CalendarConfirmation.createRoute(eventId))
                    }
                )
            }
        }

        composable(
            route = NavRoute.AddEvent.route,
            arguments = listOf(
                navArgument("date") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val date = backStackEntry.arguments?.getString("date")?.let(LocalDate::parse)
            ScreenPane(stringResource(R.string.pane_add_event)) {
                AddEventScreen(
                    initialDate = date,
                    onBackClick = { navController.popBackStack() },
                    onEventSaved = { navController.popBackStack() }
                )
            }
        }

        composable(NavRoute.VoiceExercise.route) {
            ScreenPane(stringResource(R.string.pane_voice_exercise)) {
                VoiceEntryScreen(
                    onExit = {
                        navController.navigate(NavRoute.Start.route) {
                            popUpTo(NavRoute.Start.route) { inclusive = false }
                            launchSingleTop = true
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ScreenPane(title: String, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .semantics { paneTitle = title }
    ) {
        content()
    }
}
