package pl.zpi.seniorassistant.core.navigation

sealed class NavRoute(val route: String) {
    object Start : NavRoute("start")
    object Call : NavRoute("call")
    object Dialpad : NavRoute("dialpad?isSmsMode={isSmsMode}") {
        fun createRoute(isSmsMode: Boolean = false): String = "dialpad?isSmsMode=$isSmsMode"
    }
    object Sms : NavRoute("sms")
    object Photos : NavRoute("photos")
    object Reminders : NavRoute("reminders")
    object AddReminder : NavRoute("add_reminder")
    object Calendar : NavRoute("calendar")
    object AddEvent : NavRoute("add_event")
    object Alarm : NavRoute("alarm")

    object ReminderConfirmation : NavRoute("reminder_confirmation/{reminderId}") {
        fun createRoute(reminderId: Long): String = "reminder_confirmation/$reminderId"
    }

    object CallConfirmation : NavRoute("call_confirmation/{contactName}/{contactNumber}?contactId={contactId}") {
        fun createRoute(name: String, number: String, contactId: Long = 0L): String {
            val safeName = android.net.Uri.encode(name)
            val safeNumber = android.net.Uri.encode(number)
            return "call_confirmation/$safeName/$safeNumber?contactId=$contactId"
        }
    }
}