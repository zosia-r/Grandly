package pl.zpi.seniorassistant.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pl.zpi.seniorassistant.feature.voice.VOICE_ALWAYS_AVAILABLE_FOR_TESTING
import pl.zpi.seniorassistant.feature.voice.VoiceAvailabilityDto
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import io.mockk.every

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class VoiceReminderRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val voiceRepository = mockk<VoiceRepository>()

    private val session = mockk<SeniorSession> {
        every { isStandalone() } returns false
    }

    private val saturday = LocalDate.of(2026, 11, 14)

    private fun clockAt(date: LocalDate): Clock =
        Clock.fixed(date.atTime(10, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC)

    private fun repositoryAt(date: LocalDate) =
        VoiceReminderRepository(context, clockAt(date), voiceRepository, session)

    private fun availability(available: Boolean, reason: String? = null) =
        VoiceAvailabilityDto(available, reason, null, null)

    @Before
    fun setUp() {
        context.getSharedPreferences("senior_assistant_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun testingFlag_makesReminderAlwaysDueWithoutAskingBackend() = runTest {
        assumeTrue(VOICE_ALWAYS_AVAILABLE_FOR_TESTING)

        assertTrue(repositoryAt(saturday).isDue())
    }

    @Test
    fun backendAvailable_isDue() = runTest {
        assumeFalse(VOICE_ALWAYS_AVAILABLE_FOR_TESTING)
        coEvery { voiceRepository.getAvailability() } returns availability(true)

        assertTrue(repositoryAt(saturday).isDue())
    }

    @Test
    fun backendNoConsent_isDueSoSeniorCanGrantIt() = runTest {
        assumeFalse(VOICE_ALWAYS_AVAILABLE_FOR_TESTING)
        coEvery { voiceRepository.getAvailability() } returns availability(false, "NO_CONSENT")

        assertTrue(repositoryAt(saturday).isDue())
    }

    @Test
    fun backendDoneOrNotYet_isNotDue() = runTest {
        assumeFalse(VOICE_ALWAYS_AVAILABLE_FOR_TESTING)

        coEvery { voiceRepository.getAvailability() } returns availability(false, "DONE")
        assertFalse(repositoryAt(saturday).isDue())

        coEvery { voiceRepository.getAvailability() } returns availability(false, "NOT_YET")
        assertFalse(repositoryAt(saturday).isDue())
    }

    @Test
    fun backendUnavailable_neverCompleted_isDueLocally() = runTest {
        assumeFalse(VOICE_ALWAYS_AVAILABLE_FOR_TESTING)
        coEvery { voiceRepository.getAvailability() } returns null

        assertTrue(repositoryAt(saturday).isDue())
    }

    @Test
    fun backendUnavailable_completedThisWeek_isNotDueUntilNextSaturday() = runTest {
        assumeFalse(VOICE_ALWAYS_AVAILABLE_FOR_TESTING)
        coEvery { voiceRepository.getAvailability() } returns null

        repositoryAt(saturday).markCompleted()

        assertFalse(repositoryAt(saturday).isDue())
        assertFalse(repositoryAt(saturday.plusDays(3)).isDue())
        assertFalse(repositoryAt(saturday.plusDays(6)).isDue())
        assertTrue(repositoryAt(saturday.plusDays(7)).isDue())
    }

    @Test
    fun backendUnavailable_completedOnWednesday_countsForThatSaturdaysPeriod() = runTest {
        assumeFalse(VOICE_ALWAYS_AVAILABLE_FOR_TESTING)
        coEvery { voiceRepository.getAvailability() } returns null

        repositoryAt(saturday.plusDays(4)).markCompleted()

        assertFalse(repositoryAt(saturday.plusDays(5)).isDue())
        assertTrue(repositoryAt(saturday.plusDays(7)).isDue())
    }

    @Test
    fun standalone_isNeverDue() = runTest {
        every { session.isStandalone() } returns true

        assertFalse(repositoryAt(saturday).isDue())
    }

}
