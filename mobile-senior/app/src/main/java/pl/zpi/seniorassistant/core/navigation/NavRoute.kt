package pl.zpi.seniorassistant.core.navigation

import java.time.LocalDate

sealed class NavRoute(val route: String) {
    object Onboarding : NavRoute("onboarding")
    object Pairing : NavRoute("pairing")
    object Start : NavRoute("start")
    object Call : NavRoute("call")
    object Dialpad : NavRoute("dialpad?isSmsMode={isSmsMode}") {
        fun createRoute(isSmsMode: Boolean = false): String = "dialpad?isSmsMode=$isSmsMode"
    }
    object Sms : NavRoute("sms")
    object SmsConversation : NavRoute("sms_conversation/{contactName}/{contactNumber}") {
        fun createRoute(name: String, number: String): String {
            val safeName = android.net.Uri.encode(name)
            val safeNumber = android.net.Uri.encode(number)
            return "sms_conversation/$safeName/$safeNumber"
        }
    }
    object Photos : NavRoute("photos")
    object PhotosViewer : NavRoute("photos_viewer/{photoId}") {
        fun createRoute(photoId: Long): String = "photos_viewer/$photoId"
    }
    object PhotosFullscreen : NavRoute("photos_fullscreen/{photoId}") {
        fun createRoute(photoId: Long): String = "photos_fullscreen/$photoId"
    }
    object PhotosCamera : NavRoute("photos_camera")
    object GreetingCard : NavRoute("greeting_card")
    object SosConfirmation: NavRoute("sos_confirmation")
    object Reminders : NavRoute("reminders")
    object AddReminder : NavRoute("add_reminder")
    object Calendar : NavRoute("calendar")
    object AddEvent : NavRoute("add_event?date={date}") {
        fun createRoute(date: LocalDate? = null): String =
            if (date == null) "add_event" else "add_event?date=$date"
    }
    object VoiceExercise : NavRoute("voice_exercise")

    object ReminderConfirmation : NavRoute("reminder_confirmation/{reminderId}") {
        fun createRoute(reminderId: Long): String = "reminder_confirmation/$reminderId"
    }

    object CalendarConfirmation : NavRoute("calendar_confirmation/{eventId}") {
        fun createRoute(eventId: Long): String = "calendar_confirmation/$eventId"
    }

    object CallConfirmation : NavRoute("call_confirmation/{contactName}/{contactNumber}?contactId={contactId}") {
        fun createRoute(name: String, number: String, contactId: Long = 0L): String {
            val safeName = android.net.Uri.encode(name)
            val safeNumber = android.net.Uri.encode(number)
            return "call_confirmation/$safeName/$safeNumber?contactId=$contactId"
        }
    }
}