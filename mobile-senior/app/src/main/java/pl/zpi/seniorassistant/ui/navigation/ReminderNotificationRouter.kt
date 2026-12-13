package pl.zpi.seniorassistant.ui.navigation

import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import pl.zpi.seniorassistant.core.notifications.ReminderNotifications

data class PendingReminderOpen(val entityId: Long, val isEvent: Boolean)

data class ReminderOpenRoutes(val listRoute: String, val detailRoute: String)

object ReminderNotificationRouter {
    val pendingReminder = MutableStateFlow<PendingReminderOpen?>(null)

    fun consumeIntent(intent: Intent?): PendingReminderOpen? {
        if (intent == null) return null
        val entityId = intent.getLongExtra(ReminderNotifications.EXTRA_OPEN_ENTITY_ID, -1L)
        if (entityId < 0) return null
        val isEvent = intent.getBooleanExtra(ReminderNotifications.EXTRA_OPEN_IS_EVENT, false)
        intent.removeExtra(ReminderNotifications.EXTRA_OPEN_ENTITY_ID)
        intent.removeExtra(ReminderNotifications.EXTRA_OPEN_IS_EVENT)
        return PendingReminderOpen(entityId, isEvent)
    }

    fun routesFor(target: PendingReminderOpen): ReminderOpenRoutes =
        if (target.isEvent) {
            ReminderOpenRoutes(
                listRoute = NavRoute.Calendar.route,
                detailRoute = NavRoute.CalendarConfirmation.createRoute(target.entityId)
            )
        } else {
            ReminderOpenRoutes(
                listRoute = NavRoute.Reminders.route,
                detailRoute = NavRoute.ReminderConfirmation.createRoute(target.entityId)
            )
        }
}
