package pl.zpi.seniorassistant.core.notifications

import pl.zpi.seniorassistant.data.alarm.ReminderScheduler
import pl.zpi.seniorassistant.receiver.ReminderNotificationReceiver
import pl.zpi.seniorassistant.ui.navigation.PendingReminderOpen
import pl.zpi.seniorassistant.ui.navigation.ReminderNotificationRouter
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import pl.zpi.seniorassistant.ui.navigation.NavRoute
import pl.zpi.seniorassistant.data.database.ReminderEntity

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class ReminderNotificationRoutingTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun routesFor_reminder_opensReminderDetailsOverTheRemindersList() {
        val routes = ReminderNotificationRouter.routesFor(PendingReminderOpen(entityId = 5L, isEvent = false))

        assertEquals(NavRoute.Reminders.route, routes.listRoute)
        assertEquals(NavRoute.ReminderConfirmation.createRoute(5L), routes.detailRoute)
    }

    @Test
    fun routesFor_event_opensEventDetailsOverTheCalendar() {
        val routes = ReminderNotificationRouter.routesFor(PendingReminderOpen(entityId = 9L, isEvent = true))

        assertEquals(NavRoute.Calendar.route, routes.listRoute)
        assertEquals(NavRoute.CalendarConfirmation.createRoute(9L), routes.detailRoute)
    }

    @Test
    fun consumeIntent_readsTargetAndRemovesExtras() {
        val intent = Intent()
            .putExtra(ReminderNotifications.EXTRA_OPEN_ENTITY_ID, 12L)
            .putExtra(ReminderNotifications.EXTRA_OPEN_IS_EVENT, true)

        val target = ReminderNotificationRouter.consumeIntent(intent)

        assertEquals(PendingReminderOpen(12L, isEvent = true), target)
        assertFalse(intent.hasExtra(ReminderNotifications.EXTRA_OPEN_ENTITY_ID))
        assertFalse(intent.hasExtra(ReminderNotifications.EXTRA_OPEN_IS_EVENT))
        assertNull(ReminderNotificationRouter.consumeIntent(intent))
    }

    @Test
    fun consumeIntent_withoutReminderExtras_returnsNull() {
        assertNull(ReminderNotificationRouter.consumeIntent(null))
        assertNull(ReminderNotificationRouter.consumeIntent(Intent().putExtra("EXTRA_SMS_NUMBER", "500100200")))
    }

    private fun receive(entityId: Long?, category: String): Intent {
        val intent = Intent(context, ReminderNotificationReceiver::class.java)
            .putExtra(ReminderNotifications.EXTRA_REMINDER_ID, 77L)
            .putExtra(ReminderNotifications.EXTRA_TITLE, "Leki")
            .putExtra(ReminderNotifications.EXTRA_CATEGORY, category)
            .putExtra(ReminderNotifications.EXTRA_TIME_LABEL, "08:00")
        if (entityId != null) intent.putExtra(ReminderNotifications.EXTRA_ENTITY_ID, entityId)

        ReminderNotificationReceiver().onReceive(context, intent)

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = shadowOf(manager).allNotifications.last()
        return shadowOf(notification.contentIntent).savedIntent
    }

    @Test
    fun notificationClick_forReminder_carriesReminderId() {
        val opened = receive(entityId = 42L, category = "MEDICATION")

        assertEquals(42L, opened.getLongExtra(ReminderNotifications.EXTRA_OPEN_ENTITY_ID, -1L))
        assertFalse(opened.getBooleanExtra(ReminderNotifications.EXTRA_OPEN_IS_EVENT, true))
    }

    @Test
    fun notificationClick_forEvent_isMarkedAsEvent() {
        val opened = receive(entityId = 43L, category = "DOCTOR")

        assertEquals(43L, opened.getLongExtra(ReminderNotifications.EXTRA_OPEN_ENTITY_ID, -1L))
        assertTrue(opened.getBooleanExtra(ReminderNotifications.EXTRA_OPEN_IS_EVENT, false))
    }

    @Test
    fun notificationClick_fromAlarmWithoutReminderId_opensTheAppWithoutTarget() {
        val opened = receive(entityId = null, category = "MEDICATION")

        assertFalse(opened.hasExtra(ReminderNotifications.EXTRA_OPEN_ENTITY_ID))
    }

    @Test
    fun scheduledAlarm_carriesTheDatabaseIdOfTheReminder() {
        val reminder = ReminderEntity(
            id = 31L,
            remoteId = "r31",
            originalScheduledAt = "2099-01-01T06:00:00Z",
            scheduledAt = "2099-01-01T06:00:00Z",
            status = "PENDING",
            title = "Leki",
            categoryName = "MEDICATION",
            timeLabel = "07:00",
            date = "2099-01-01",
            isDone = false,
            pendingDelete = false,
            allDay = false
        )

        ReminderScheduler.syncAlarms(context, listOf(reminder))

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val alarm = shadowOf(alarmManager).peekNextScheduledAlarm()
        assertNotNull(alarm)
        val scheduled = shadowOf(alarm!!.operation).savedIntent
        assertEquals(31L, scheduled.getLongExtra(ReminderNotifications.EXTRA_ENTITY_ID, -1L))
    }
}
