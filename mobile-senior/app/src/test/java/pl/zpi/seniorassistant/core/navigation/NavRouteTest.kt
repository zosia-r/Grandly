package pl.zpi.seniorassistant.core.navigation

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class NavRouteTest {

    @Test
    fun navRoute_staticRouteStrings() {
        assertEquals("start", NavRoute.Start.route)
        assertEquals("call", NavRoute.Call.route)
        assertEquals("sms", NavRoute.Sms.route)
        assertEquals("reminders", NavRoute.Reminders.route)
        assertEquals("add_reminder", NavRoute.AddReminder.route)
        assertEquals("calendar", NavRoute.Calendar.route)
        assertEquals("add_event", NavRoute.AddEvent.route)
        assertEquals("alarm", NavRoute.Alarm.route)
    }

    @Test
    fun photos_routeString() {
        assertEquals("photos", NavRoute.Photos.route)
    }

    @Test
    fun dialpad_createRoute_defaultAndCustomSmsMode() {
        assertEquals("dialpad?isSmsMode=false", NavRoute.Dialpad.createRoute())
        assertEquals("dialpad?isSmsMode=false", NavRoute.Dialpad.createRoute(isSmsMode = false))
        assertEquals("dialpad?isSmsMode=true", NavRoute.Dialpad.createRoute(isSmsMode = true))
    }

    @Test
    fun reminderConfirmation_createRoute_formatsIdInPath() {
        assertEquals("reminder_confirmation/42", NavRoute.ReminderConfirmation.createRoute(42L))
        assertEquals("reminder_confirmation/100", NavRoute.ReminderConfirmation.createRoute(100L))
    }

    @Test
    fun callConfirmation_createRoute_encodesNameAndNumberAndQueryId() {
        val route1 = NavRoute.CallConfirmation.createRoute("Jan Kowalski", "+48 500 100 200", 5L)
        assertEquals("call_confirmation/Jan%20Kowalski/%2B48%20500%20100%20200?contactId=5", route1)

        val route2 = NavRoute.CallConfirmation.createRoute("Anna", "123")
        assertEquals("call_confirmation/Anna/123?contactId=0", route2)
    }
}
