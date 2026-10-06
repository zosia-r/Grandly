package pl.zpi.seniorassistant.core.navigation

sealed class NavRoute(val route: String) {
    object Start : NavRoute("start")
    object Call : NavRoute("call")
    object Dialpad : NavRoute("dialpad")
    object Sms : NavRoute("sms")
    object Reminders : NavRoute("reminders")
    object Calendar : NavRoute("calendar")
    object Alarm : NavRoute("alarm")
}