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
        assertEquals("onboarding", NavRoute.Onboarding.route)
        assertEquals("pairing", NavRoute.Pairing.route)
        assertEquals("start", NavRoute.Start.route)
        assertEquals("call", NavRoute.Call.route)
        assertEquals("sms", NavRoute.Sms.route)
        assertEquals("reminders", NavRoute.Reminders.route)
        assertEquals("add_reminder", NavRoute.AddReminder.route)
        assertEquals("calendar", NavRoute.Calendar.route)
        assertEquals("add_event?date={date}", NavRoute.AddEvent.route)
        assertEquals("voice_exercise", NavRoute.VoiceExercise.route)
    }

    @Test
    fun addEvent_createRoute_withAndWithoutDate() {
        assertEquals("add_event", NavRoute.AddEvent.createRoute())
        assertEquals(
            "add_event?date=2026-11-10",
            NavRoute.AddEvent.createRoute(java.time.LocalDate.of(2026, 11, 10))
        )
    }

    @Test
    fun photos_routeString() {
        assertEquals("photos", NavRoute.Photos.route)
    }

    @Test
    fun smsConversation_createRoute_encodesNameAndNumber() {
        assertEquals(
            "sms_conversation/Jan%20Kowalski/%2B48%20500%20100%20200",
            NavRoute.SmsConversation.createRoute("Jan Kowalski", "+48 500 100 200")
        )
        assertEquals("sms_conversation/Anna/123", NavRoute.SmsConversation.createRoute("Anna", "123"))
    }

    @Test
    fun photosRoutes_formatIndexInPath() {
        assertEquals("photos_viewer/2", NavRoute.PhotosViewer.createRoute(2L))
        assertEquals("photos_fullscreen/17", NavRoute.PhotosFullscreen.createRoute(17L))
        assertEquals("photos_camera", NavRoute.PhotosCamera.route)
    }

    @Test
    fun greetingCard_routeString() {
        assertEquals("greeting_card", NavRoute.GreetingCard.route)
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
