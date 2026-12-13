package pl.zpi.seniorassistant.feature.voice

import pl.zpi.seniorassistant.data.model.VoiceAvailability
import pl.zpi.seniorassistant.data.repository.VOICE_ALWAYS_AVAILABLE_FOR_TESTING
import pl.zpi.seniorassistant.data.repository.VoiceRecordingRepository
import pl.zpi.seniorassistant.data.repository.VoiceUploadScheduler
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Test
import pl.zpi.seniorassistant.data.repository.VoiceConsentState
import pl.zpi.seniorassistant.data.repository.VoiceRepository

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceGateViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = mockk<VoiceRepository>()
    private val scheduler = mockk<VoiceUploadScheduler>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { repository.getConsentState() } returns VoiceConsentState.ACTIVE
        coEvery { repository.getAvailability() } returns null
        coEvery { repository.grantConsent() } returns true
        coEvery { repository.withdrawConsent() } returns true
        every { scheduler.clearAll() } just Runs
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() =
        VoiceGateViewModel(repository, VoiceRecordingRepository(mockk(relaxed = true), mockk(relaxed = true), scheduler))

    private fun availability(available: Boolean, reason: String?, next: String? = null) =
        VoiceAvailability(available, reason, next, null)

    @Test
    fun startsInLoadingState() = runTest(dispatcher) {
        val vm = createViewModel()

        assertEquals(VoiceGateStep.LOADING, vm.uiState.value.step)
    }

    @Test
    fun activeConsent_opensHub() = runTest(dispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()

        assertEquals(VoiceGateStep.HUB, vm.uiState.value.step)
    }

    @Test
    fun missingExpiredOrWithdrawnConsent_opensConsentScreen() = runTest(dispatcher) {
        for (state in listOf(VoiceConsentState.NONE, VoiceConsentState.EXPIRED, VoiceConsentState.WITHDRAWN)) {
            coEvery { repository.getConsentState() } returns state
            val vm = createViewModel()
            advanceUntilIdle()

            assertEquals("stan $state", VoiceGateStep.CONSENT, vm.uiState.value.step)
        }
    }

    @Test
    fun consentCheckFailure_showsLoadErrorAndRetryRecovers() = runTest(dispatcher) {
        coEvery { repository.getConsentState() } returns null
        val vm = createViewModel()
        advanceUntilIdle()
        assertEquals(VoiceGateStep.LOAD_ERROR, vm.uiState.value.step)

        coEvery { repository.getConsentState() } returns VoiceConsentState.ACTIVE
        vm.load()
        advanceUntilIdle()

        assertEquals(VoiceGateStep.HUB, vm.uiState.value.step)
    }

    @Test
    fun backendSaysNotAvailable_showsUnavailableWithNextWindow() = runTest(dispatcher) {
        assumeFalse(VOICE_ALWAYS_AVAILABLE_FOR_TESTING)
        coEvery { repository.getAvailability() } returns availability(false, "DONE", "2026-11-21T10:00:00+01:00")
        val vm = createViewModel()
        advanceUntilIdle()

        assertEquals(VoiceGateStep.UNAVAILABLE, vm.uiState.value.step)
        assertNotNull(vm.uiState.value.nextWindowText)
    }

    @Test
    fun backendSaysNotAvailable_withBrokenDate_stillShowsUnavailable() = runTest(dispatcher) {
        assumeFalse(VOICE_ALWAYS_AVAILABLE_FOR_TESTING)
        coEvery { repository.getAvailability() } returns availability(false, "NOT_YET", "to nie jest data")
        val vm = createViewModel()
        advanceUntilIdle()

        assertEquals(VoiceGateStep.UNAVAILABLE, vm.uiState.value.step)
        assertNull(vm.uiState.value.nextWindowText)
    }

    @Test
    fun backendSaysAvailable_opensHub() = runTest(dispatcher) {
        coEvery { repository.getAvailability() } returns availability(true, null)
        val vm = createViewModel()
        advanceUntilIdle()

        assertEquals(VoiceGateStep.HUB, vm.uiState.value.step)
    }

    @Test
    fun availabilityIsNotCheckedWithoutActiveConsent() = runTest(dispatcher) {
        coEvery { repository.getConsentState() } returns VoiceConsentState.NONE
        createViewModel()
        advanceUntilIdle()

        coVerify(exactly = 0) { repository.getAvailability() }
    }

    @Test
    fun testingFlag_skipsAvailabilityCheck() = runTest(dispatcher) {
        org.junit.Assume.assumeTrue(VOICE_ALWAYS_AVAILABLE_FOR_TESTING)
        coEvery { repository.getAvailability() } returns availability(false, "DONE")
        val vm = createViewModel()
        advanceUntilIdle()

        assertEquals(VoiceGateStep.HUB, vm.uiState.value.step)
        coVerify(exactly = 0) { repository.getAvailability() }
    }

    @Test
    fun accept_isIgnoredUntilCheckboxIsTicked() = runTest(dispatcher) {
        coEvery { repository.getConsentState() } returns VoiceConsentState.NONE
        val vm = createViewModel()
        advanceUntilIdle()

        vm.onAcceptClick()
        advanceUntilIdle()

        assertEquals(VoiceGateStep.CONSENT, vm.uiState.value.step)
        coVerify(exactly = 0) { repository.grantConsent() }
    }

    @Test
    fun accept_withCheckboxGrantsConsentAndStartsExercise() = runTest(dispatcher) {
        coEvery { repository.getConsentState() } returns VoiceConsentState.NONE
        val vm = createViewModel()
        advanceUntilIdle()
        vm.onConsentCheckedChange(true)

        vm.onAcceptClick()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(VoiceGateStep.EXERCISE, state.step)
        assertFalse(state.isBusy)
        assertFalse(state.actionError)
        assertEquals(1, state.exerciseRun)
        coVerify(exactly = 1) { repository.grantConsent() }
    }

    @Test
    fun accept_failureKeepsConsentScreenAndShowsError() = runTest(dispatcher) {
        coEvery { repository.getConsentState() } returns VoiceConsentState.NONE
        coEvery { repository.grantConsent() } returns false
        val vm = createViewModel()
        advanceUntilIdle()
        vm.onConsentCheckedChange(true)

        vm.onAcceptClick()
        advanceUntilIdle()

        assertEquals(VoiceGateStep.CONSENT, vm.uiState.value.step)
        assertTrue(vm.uiState.value.actionError)
        assertFalse(vm.uiState.value.isBusy)
    }

    @Test
    fun accept_doubleClickGrantsOnlyOnce() = runTest(dispatcher) {
        coEvery { repository.getConsentState() } returns VoiceConsentState.NONE
        val vm = createViewModel()
        advanceUntilIdle()
        vm.onConsentCheckedChange(true)

        vm.onAcceptClick()
        vm.onAcceptClick()
        advanceUntilIdle()

        coVerify(exactly = 1) { repository.grantConsent() }
    }

    @Test
    fun startExercise_increasesExerciseRunEachTime() = runTest(dispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.onStartExerciseClick()
        assertEquals(VoiceGateStep.EXERCISE, vm.uiState.value.step)
        assertEquals(1, vm.uiState.value.exerciseRun)

        vm.onStartExerciseClick()
        assertEquals(2, vm.uiState.value.exerciseRun)
    }

    @Test
    fun withdrawDialog_opensAndDismisses() = runTest(dispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.onWithdrawClick()
        assertTrue(vm.uiState.value.showWithdrawDialog)

        vm.onWithdrawDismiss()
        assertFalse(vm.uiState.value.showWithdrawDialog)
        coVerify(exactly = 0) { repository.withdrawConsent() }
    }

    @Test
    fun withdrawConfirm_removesConsentClearsLocalDataAndShowsNotice() = runTest(dispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()
        vm.onWithdrawClick()

        vm.onWithdrawConfirm()
        vm.uiState.first { it.step == VoiceGateStep.CONSENT }

        val state = vm.uiState.value
        assertTrue(state.withdrawnNotice)
        assertFalse(state.consentChecked)
        assertFalse(state.showWithdrawDialog)
        assertFalse(state.isBusy)
        coVerify(exactly = 1) { repository.withdrawConsent() }
        verify(exactly = 1) { scheduler.clearAll() }
    }

    @Test
    fun withdrawConfirm_failureKeepsHubAndLocalFiles() = runTest(dispatcher) {
        coEvery { repository.withdrawConsent() } returns false
        val vm = createViewModel()
        advanceUntilIdle()

        vm.onWithdrawConfirm()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(VoiceGateStep.HUB, state.step)
        assertTrue(state.actionError)
        assertFalse(state.isBusy)
        verify(exactly = 0) { scheduler.clearAll() }
    }

    @Test
    fun consentScreenAfterWithdrawal_canBeAcceptedAgain() = runTest(dispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()
        vm.onWithdrawConfirm()
        vm.uiState.first { it.step == VoiceGateStep.CONSENT }

        vm.onConsentCheckedChange(true)
        vm.onAcceptClick()
        advanceUntilIdle()

        assertEquals(VoiceGateStep.EXERCISE, vm.uiState.value.step)
        assertFalse(vm.uiState.value.withdrawnNotice)
    }
}
