package pl.zpi.seniorassistant.feature.start.sos

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import pl.zpi.seniorassistant.data.repository.SosRepository

@OptIn(ExperimentalCoroutinesApi::class)
class SosViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = mockk<SosRepository>(relaxed = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { repository.refreshCaregiverPhone() } returns Unit
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun startsIdleWithCachedPhoneInfo() = runTest(dispatcher) {
        every { repository.caregiverPhone() } returns "500100200"

        val vm = SosViewModel(repository)

        assertEquals(SosState.IDLE, vm.state.value)
        assertTrue(vm.hasCaregiverPhone.value)
    }

    @Test
    fun init_refreshesPhoneFromBackend() = runTest(dispatcher) {
        every { repository.caregiverPhone() } returns null
        val vm = SosViewModel(repository)
        assertFalse(vm.hasCaregiverPhone.value)

        every { repository.caregiverPhone() } returns "500100200"
        advanceUntilIdle()

        coVerify(atLeast = 1) { repository.refreshCaregiverPhone() }
        assertTrue(vm.hasCaregiverPhone.value)
    }

    @Test
    fun sendSos_withPhone_callsCaregiverAndReportsSent() = runTest(dispatcher) {
        every { repository.caregiverPhone() } returns "500100200"
        every { repository.sendSms() } returns true
        coEvery { repository.sendSos() } returns true
        val vm = SosViewModel(repository)
        val called = mutableListOf<String>()

        vm.sendSos { called += it }
        assertEquals(SosState.SENDING, vm.state.value)
        advanceUntilIdle()

        assertEquals(listOf("500100200"), called)
        assertEquals(SosState.SENT, vm.state.value)
    }

    @Test
    fun sendSos_onlySmsSucceeds_isStillSent() = runTest(dispatcher) {
        every { repository.caregiverPhone() } returns "500100200"
        every { repository.sendSms() } returns true
        coEvery { repository.sendSos() } returns false
        val vm = SosViewModel(repository)

        vm.sendSos {}
        advanceUntilIdle()

        assertEquals(SosState.SENT, vm.state.value)
    }

    @Test
    fun sendSos_withoutPhone_sendsPushOnlyAndDoesNotCall() = runTest(dispatcher) {
        every { repository.caregiverPhone() } returns null
        every { repository.sendSms() } returns false
        coEvery { repository.sendSos() } returns true
        val vm = SosViewModel(repository)
        val called = mutableListOf<String>()

        vm.sendSos { called += it }
        advanceUntilIdle()

        assertTrue(called.isEmpty())
        assertFalse(vm.hasCaregiverPhone.value)
        assertEquals(SosState.SENT, vm.state.value)
    }

    @Test
    fun sendSos_bothChannelsFail_reportsFailed() = runTest(dispatcher) {
        every { repository.caregiverPhone() } returns "500100200"
        every { repository.sendSms() } returns false
        coEvery { repository.sendSos() } returns false
        val vm = SosViewModel(repository)

        vm.sendSos {}
        advanceUntilIdle()

        assertEquals(SosState.FAILED, vm.state.value)
    }

    @Test
    fun sendSos_whileSending_isIgnored() = runTest(dispatcher) {
        every { repository.caregiverPhone() } returns "500100200"
        every { repository.sendSms() } returns true
        coEvery { repository.sendSos() } returns true
        val vm = SosViewModel(repository)

        vm.sendSos {}
        vm.sendSos {}
        advanceUntilIdle()

        verify(exactly = 1) { repository.sendSms() }
        coVerify(exactly = 1) { repository.sendSos() }
    }

    @Test
    fun sendSos_afterFailure_canBeRetried() = runTest(dispatcher) {
        every { repository.caregiverPhone() } returns null
        every { repository.sendSms() } returns false
        coEvery { repository.sendSos() } returnsMany listOf(false, true)
        val vm = SosViewModel(repository)

        vm.sendSos {}
        advanceUntilIdle()
        assertEquals(SosState.FAILED, vm.state.value)

        vm.sendSos {}
        advanceUntilIdle()
        assertEquals(SosState.SENT, vm.state.value)
    }

    @Test
    fun sendSos_slowPhoneRefresh_doesNotBlockTheAlarmForLong() = runTest(dispatcher) {
        coEvery { repository.refreshCaregiverPhone() } coAnswers { awaitCancellation() }
        every { repository.caregiverPhone() } returns "500100200"
        every { repository.sendSms() } returns true
        coEvery { repository.sendSos() } returns true
        val vm = SosViewModel(repository)

        vm.sendSos {}
        advanceTimeBy(2_000)
        assertEquals(SosState.SENDING, vm.state.value)

        advanceTimeBy(1_500)
        advanceUntilIdle()
        assertEquals(SosState.SENT, vm.state.value)
    }

    @Test
    fun reset_returnsToIdle() = runTest(dispatcher) {
        every { repository.caregiverPhone() } returns null
        coEvery { repository.sendSos() } returns false
        val vm = SosViewModel(repository)
        vm.sendSos {}
        advanceUntilIdle()

        vm.reset()

        assertEquals(SosState.IDLE, vm.state.value)
    }
}
