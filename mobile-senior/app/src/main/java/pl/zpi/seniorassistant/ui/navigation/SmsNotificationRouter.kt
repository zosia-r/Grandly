package pl.zpi.seniorassistant.ui.navigation

import kotlinx.coroutines.flow.MutableStateFlow

object SmsNotificationRouter {
    val pendingPhoneNumber = MutableStateFlow<String?>(null)
}
