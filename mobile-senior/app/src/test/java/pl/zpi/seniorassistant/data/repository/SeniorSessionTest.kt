package pl.zpi.seniorassistant.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class SeniorSessionTest {

    private lateinit var context: Context
    private lateinit var firebaseAuth: FirebaseAuth
    private lateinit var session: SeniorSession

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("senior_assistant_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()

        firebaseAuth = mockk()
        session = SeniorSession(context, firebaseAuth)
    }

    @Test
    fun seniorId_noSignedInUser_returnsNull() {
        every { firebaseAuth.currentUser } returns null

        assertNull(session.seniorId())
    }

    @Test
    fun seniorId_signedInUser_returnsUidWithoutSeniorPrefix() {
        val user = mockk<FirebaseUser>()
        every { user.uid } returns "senior:3f2b7c1e"
        every { firebaseAuth.currentUser } returns user

        assertEquals("3f2b7c1e", session.seniorId())
    }

    @Test
    fun seniorId_uidWithoutPrefix_isReturnedUnchanged() {
        val user = mockk<FirebaseUser>()
        every { user.uid } returns "3f2b7c1e"
        every { firebaseAuth.currentUser } returns user

        assertEquals("3f2b7c1e", session.seniorId())
    }

    @Test
    fun zoneId_nothingSaved_fallsBackToPhoneZone() {
        assertEquals(ZoneId.systemDefault(), session.zoneId())
    }

    @Test
    fun zoneId_afterSaveTimezone_returnsSavedZone() {
        session.saveTimezone("Europe/Warsaw")

        assertEquals(ZoneId.of("Europe/Warsaw"), session.zoneId())
    }

    @Test
    fun zoneId_savedZoneSurvivesNewSessionInstance() {
        session.saveTimezone("America/New_York")

        val another = SeniorSession(context, firebaseAuth)

        assertEquals(ZoneId.of("America/New_York"), another.zoneId())
    }

    @Test
    fun zoneId_invalidSavedName_fallsBackToPhoneZone() {
        session.saveTimezone("Not/AZone")

        assertEquals(ZoneId.systemDefault(), session.zoneId())
    }

    @Test
    fun clear_removesSavedZone() {
        session.saveTimezone("Europe/Warsaw")

        session.clear()

        assertEquals(ZoneId.systemDefault(), session.zoneId())
    }

    @Test
    fun zoneChangedSinceLastFetch_nothingDownloadedYet_isFalse() {
        session.saveTimezone("Europe/Warsaw")

        assertFalse(session.zoneChangedSinceLastFetch())
    }

    @Test
    fun zoneChangedSinceLastFetch_zoneUnchanged_isFalse() {
        session.saveTimezone("Europe/Warsaw")
        session.rememberFetchZone()

        assertFalse(session.zoneChangedSinceLastFetch())
    }

    @Test
    fun zoneChangedSinceLastFetch_zoneChangedAfterTheDownload_isTrue() {
        session.saveTimezone("Europe/Warsaw")
        session.rememberFetchZone()

        session.saveTimezone("America/New_York")

        assertTrue(session.zoneChangedSinceLastFetch())
    }

    @Test
    fun rememberFetchZone_afterAChange_startsFromScratch() {
        session.saveTimezone("Europe/Warsaw")
        session.rememberFetchZone()
        session.saveTimezone("America/New_York")

        session.rememberFetchZone()

        assertFalse(session.zoneChangedSinceLastFetch())
    }

    @Test
    fun rememberFetchZone_survivesNewSessionInstance() {
        session.saveTimezone("Europe/Warsaw")
        session.rememberFetchZone()

        val another = SeniorSession(context, firebaseAuth)
        another.saveTimezone("Asia/Tokyo")

        assertTrue(another.zoneChangedSinceLastFetch())
    }

    @Test
    fun clear_forgetsWhichZoneTheRowsWereDownloadedIn() {
        session.saveTimezone("Europe/Warsaw")
        session.rememberFetchZone()
        session.saveTimezone("America/New_York")

        session.clear()

        assertFalse(session.zoneChangedSinceLastFetch())
    }
}

