package pl.zpi.seniorassistant.feature.reminders

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import pl.zpi.seniorassistant.data.repository.WakeUpRepository

@OptIn(ExperimentalCoroutinesApi::class)
class WakeUpViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = mockk<WakeUpRepository>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun repositoryState(enabled: Boolean, doneToday: Boolean) {
        every { repository.isEnabled() } returns enabled
        every { repository.isDoneToday() } returns doneToday
    }

    @Test
    fun pending_whenEnabledAndNotDoneToday() {
        repositoryState(enabled = true, doneToday = false)

        assertTrue(WakeUpViewModel(repository).isPending.value)
    }

    @Test
    fun notPending_whenAlreadyDoneToday() {
        repositoryState(enabled = true, doneToday = true)

        assertFalse(WakeUpViewModel(repository).isPending.value)
    }

    @Test
    fun notPending_whenCaregiverDidNotEnableIt() {
        repositoryState(enabled = false, doneToday = false)

        assertFalse(WakeUpViewModel(repository).isPending.value)
    }

    @Test
    fun refresh_picksUpNewDay() {
        repositoryState(enabled = true, doneToday = true)
        val vm = WakeUpViewModel(repository)

        repositoryState(enabled = true, doneToday = false)
        vm.refresh()

        assertTrue(vm.isPending.value)
    }

    @Test
    fun checkIn_success_hidesCard() = runTest(dispatcher) {
        repositoryState(enabled = true, doneToday = false)
        coEvery { repository.checkIn() } returns true
        val vm = WakeUpViewModel(repository)

        vm.checkIn()
        advanceUntilIdle()

        assertFalse(vm.isPending.value)
        assertFalse(vm.isSending.value)
    }

    @Test
    fun checkIn_failure_keepsCardSoSeniorCanRetry() = runTest(dispatcher) {
        repositoryState(enabled = true, doneToday = false)
        coEvery { repository.checkIn() } returns false
        val vm = WakeUpViewModel(repository)

        vm.checkIn()
        advanceUntilIdle()

        assertTrue(vm.isPending.value)
        assertFalse(vm.isSending.value)
    }

    @Test
    fun checkIn_isSendingWhileRequestIsInProgress() = runTest(dispatcher) {
        repositoryState(enabled = true, doneToday = false)
        val answer = CompletableDeferred<Boolean>()
        coEvery { repository.checkIn() } coAnswers { answer.await() }
        val vm = WakeUpViewModel(repository)

        vm.checkIn()
        advanceUntilIdle()
        assertTrue(vm.isSending.value)

        answer.complete(true)
        advanceUntilIdle()
        assertFalse(vm.isSending.value)
    }

    @Test
    fun checkIn_doubleTap_sendsOnlyOnce() = runTest(dispatcher) {
        repositoryState(enabled = true, doneToday = false)
        val answer = CompletableDeferred<Boolean>()
        coEvery { repository.checkIn() } coAnswers { answer.await() }
        val vm = WakeUpViewModel(repository)

        vm.checkIn()
        advanceUntilIdle()
        vm.checkIn()
        answer.complete(true)
        advanceUntilIdle()

        coVerify(exactly = 1) { repository.checkIn() }
    }
}
