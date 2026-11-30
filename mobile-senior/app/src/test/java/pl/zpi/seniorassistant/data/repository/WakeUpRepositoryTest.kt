package pl.zpi.seniorassistant.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pl.zpi.seniorassistant.core.network.BackendApiService
import pl.zpi.seniorassistant.core.network.WakeUpRequestDto
import pl.zpi.seniorassistant.core.network.WakeUpResponseDto
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class WakeUpRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val api = mockk<BackendApiService>()
    private val session = mockk<SeniorSession> {
        every { zoneId() } returns ZoneId.of("Europe/Warsaw")
        every { wakeUpAlertTime() } returns "09:00"
    }

    private val morning = Instant.parse("2026-11-30T07:15:00Z")

    private fun repositoryAt(instant: Instant = morning) =
        WakeUpRepository(context, api, session, Clock.fixed(instant, ZoneOffset.UTC))

    private fun response(localDate: String) =
        WakeUpResponseDto(id = "w1", seniorId = "s1", localDate = localDate, wokeUpAt = morning.toString())

    @Before
    fun setUp() {
        context.getSharedPreferences("senior_assistant_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun isEnabled_onlyWhenCaregiverSetAlertTime() {
        assertTrue(repositoryAt().isEnabled())

        every { session.wakeUpAlertTime() } returns null

        assertFalse(repositoryAt().isEnabled())
    }

    @Test
    fun isDoneToday_falseBeforeAnyCheckIn() {
        assertFalse(repositoryAt().isDoneToday())
    }

    @Test
    fun checkIn_sendsCurrentTimeAndRemembersToday() = runTest {
        val request = slot<WakeUpRequestDto>()
        coEvery { api.checkIn(capture(request)) } returns response("2026-11-30")
        val repository = repositoryAt()

        assertTrue(repository.checkIn())

        assertEquals("2026-11-30T07:15:00Z", request.captured.wokeUpAt)
        assertTrue(repository.isDoneToday())
    }

    @Test
    fun checkIn_isForgottenTheNextDay() = runTest {
        coEvery { api.checkIn(any()) } returns response("2026-11-30")
        repositoryAt().checkIn()

        assertFalse(repositoryAt(morning.plusSeconds(24 * 3600)).isDoneToday())
    }

    @Test
    fun isDoneToday_usesSeniorTimezoneNotUtc() = runTest {
        val lateEveningUtc = Instant.parse("2026-11-30T23:30:00Z")
        coEvery { api.checkIn(any()) } returns response("2026-12-01")

        val repository = repositoryAt(lateEveningUtc)
        repository.checkIn()

        assertTrue(repository.isDoneToday())
    }

    @Test
    fun checkIn_networkError_returnsFalseAndKeepsPending() = runTest {
        coEvery { api.checkIn(any()) } throws IOException("offline")
        val repository = repositoryAt()

        assertFalse(repository.checkIn())
        assertFalse(repository.isDoneToday())
    }

    @Test
    fun checkIn_cancellation_isNotSwallowed() = runTest {
        coEvery { api.checkIn(any()) } throws CancellationException("cancelled")

        val rethrown = try {
            repositoryAt().checkIn()
            false
        } catch (e: CancellationException) {
            true
        }

        assertTrue(rethrown)
    }
}
