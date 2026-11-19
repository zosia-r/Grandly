package pl.zpi.seniorassistant.feature.voice

import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import pl.zpi.seniorassistant.data.repository.VoiceReminderRepository

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceReminderViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = mockk<VoiceReminderRepository>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialValueFollowsTestingFlag() = runTest(dispatcher) {
        coEvery { repository.isDue() } returns false
        val vm = VoiceReminderViewModel(repository)

        assertEquals(VOICE_ALWAYS_AVAILABLE_FOR_TESTING, vm.isDue.value)
    }

    @Test
    fun init_loadsDueStateFromRepository() = runTest(dispatcher) {
        coEvery { repository.isDue() } returns true
        val vm = VoiceReminderViewModel(repository)
        advanceUntilIdle()

        assertEquals(true, vm.isDue.value)
    }

    @Test
    fun refresh_picksUpChangedState() = runTest(dispatcher) {
        coEvery { repository.isDue() } returns true
        val vm = VoiceReminderViewModel(repository)
        advanceUntilIdle()
        assertEquals(true, vm.isDue.value)

        coEvery { repository.isDue() } returns false
        vm.refresh()
        advanceUntilIdle()

        assertEquals(false, vm.isDue.value)
    }
}
