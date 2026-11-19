package pl.zpi.seniorassistant.feature.voice

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.feature.start.ScreenTestBase

class VoiceEntryScreenTest : ScreenTestBase() {

    private fun viewModel(state: VoiceGateUiState) = mockk<VoiceGateViewModel>(relaxed = true) {
        every { uiState } returns MutableStateFlow(state)
    }

    private fun show(vm: VoiceGateViewModel, onExit: () -> Unit = {}) {
        setScreen { VoiceEntryScreen(onExit = onExit, viewModel = vm) }
    }

    @Test
    fun consentScreen_showsAllInformationAndCheckbox() {
        show(viewModel(VoiceGateUiState(step = VoiceGateStep.CONSENT)))

        rule.onNodeWithText(str(R.string.voice_consent_title)).assertExists()
        rule.onNodeWithText(str(R.string.voice_consent_not_diagnostic)).assertExists()
        rule.onNodeWithText(str(R.string.voice_consent_what)).assertExists()
        rule.onNodeWithText(str(R.string.voice_consent_who)).assertExists()
        rule.onNodeWithText(str(R.string.voice_consent_how_long)).assertExists()
        rule.onNodeWithText(str(R.string.voice_consent_voluntary)).assertExists()
        rule.onNodeWithText(str(R.string.voice_consent_checkbox)).assertExists()
    }

    @Test
    fun consentScreen_acceptIsDisabledUntilCheckboxIsTicked() {
        show(viewModel(VoiceGateUiState(step = VoiceGateStep.CONSENT, consentChecked = false)))

        rule.onNodeWithText(str(R.string.voice_consent_accept)).assertIsNotEnabled()
    }

    @Test
    fun consentScreen_acceptIsEnabledAfterCheckboxIsTicked() {
        show(viewModel(VoiceGateUiState(step = VoiceGateStep.CONSENT, consentChecked = true)))

        rule.onNodeWithText(str(R.string.voice_consent_accept)).assertIsEnabled()
    }

    @Test
    fun consentScreen_acceptIsDisabledWhileBusy() {
        show(viewModel(VoiceGateUiState(step = VoiceGateStep.CONSENT, consentChecked = true, isBusy = true)))

        rule.onNodeWithText(str(R.string.voice_consent_accept)).assertIsNotEnabled()
    }

    @Test
    fun consentScreen_clickingCheckboxTextTogglesConsent() {
        val vm = viewModel(VoiceGateUiState(step = VoiceGateStep.CONSENT))
        show(vm)

        clickText(str(R.string.voice_consent_checkbox))

        verify(exactly = 1) { vm.onConsentCheckedChange(true) }
    }

    @Test
    fun consentScreen_acceptCallsViewModel() {
        val vm = viewModel(VoiceGateUiState(step = VoiceGateStep.CONSENT, consentChecked = true))
        show(vm)

        clickText(str(R.string.voice_consent_accept))

        verify(exactly = 1) { vm.onAcceptClick() }
    }

    @Test
    fun consentScreen_declineLeavesTheExerciseWithoutGrantingConsent() {
        val vm = viewModel(VoiceGateUiState(step = VoiceGateStep.CONSENT))
        var exits = 0
        show(vm) { exits++ }

        clickText(str(R.string.voice_consent_decline))

        assertEquals(1, exits)
        verify(exactly = 0) { vm.onAcceptClick() }
    }

    @Test
    fun consentScreen_afterWithdrawalShowsConfirmation() {
        show(viewModel(VoiceGateUiState(step = VoiceGateStep.CONSENT, withdrawnNotice = true)))

        rule.onNodeWithText(str(R.string.voice_consent_withdrawn_notice)).assertExists()
    }

    @Test
    fun consentScreen_withoutWithdrawalHidesConfirmation() {
        show(viewModel(VoiceGateUiState(step = VoiceGateStep.CONSENT, withdrawnNotice = false)))

        rule.onNodeWithText(str(R.string.voice_consent_withdrawn_notice)).assertDoesNotExist()
    }

    @Test
    fun consentScreen_showsErrorAfterFailedGrant() {
        show(viewModel(VoiceGateUiState(step = VoiceGateStep.CONSENT, consentChecked = true, actionError = true)))

        rule.onNodeWithText(str(R.string.voice_action_error)).assertExists()
    }

    @Test
    fun hub_startButtonStartsExercise() {
        val vm = viewModel(VoiceGateUiState(step = VoiceGateStep.HUB))
        show(vm)

        clickText(str(R.string.voice_hub_start))

        verify(exactly = 1) { vm.onStartExerciseClick() }
    }

    @Test
    fun hub_withdrawButtonOpensConfirmationQuestion() {
        val vm = viewModel(VoiceGateUiState(step = VoiceGateStep.HUB))
        show(vm)

        clickText(str(R.string.voice_withdraw))

        verify(exactly = 1) { vm.onWithdrawClick() }
        verify(exactly = 0) { vm.onWithdrawConfirm() }
    }

    @Test
    fun hub_withdrawDialogOffersConfirmAndCancel() {
        val vm = viewModel(VoiceGateUiState(step = VoiceGateStep.HUB, showWithdrawDialog = true))
        show(vm)

        rule.onNodeWithText(str(R.string.voice_withdraw_dialog_title)).assertExists()
        rule.onNodeWithText(str(R.string.voice_withdraw_dialog_text)).assertExists()

        clickText(str(R.string.voice_withdraw_confirm))
        verify(exactly = 1) { vm.onWithdrawConfirm() }
    }

    @Test
    fun hub_withdrawDialogCanBeCancelled() {
        val vm = viewModel(VoiceGateUiState(step = VoiceGateStep.HUB, showWithdrawDialog = true))
        show(vm)

        clickText(str(R.string.voice_cancel))

        verify(exactly = 1) { vm.onWithdrawDismiss() }
        verify(exactly = 0) { vm.onWithdrawConfirm() }
    }

    @Test
    fun hub_withoutDialogStateHidesDialog() {
        show(viewModel(VoiceGateUiState(step = VoiceGateStep.HUB, showWithdrawDialog = false)))

        rule.onNodeWithText(str(R.string.voice_withdraw_dialog_title)).assertDoesNotExist()
    }

    @Test
    fun loadError_showsMessageAndRetryReloads() {
        val vm = viewModel(VoiceGateUiState(step = VoiceGateStep.LOAD_ERROR))
        show(vm)

        rule.onNodeWithText(str(R.string.voice_load_error)).assertExists()
        clickText(str(R.string.voice_reload))

        verify(exactly = 1) { vm.load() }
    }

    @Test
    fun unavailable_showsMessageWithNextDateAndGoesBack() {
        var exits = 0
        val vm = viewModel(
            VoiceGateUiState(step = VoiceGateStep.UNAVAILABLE, nextWindowText = "21 lis 2026, 10:00")
        )
        show(vm) { exits++ }

        rule.onNodeWithText(str(R.string.voice_unavailable)).assertExists()
        rule.onNodeWithText(str(R.string.voice_unavailable_next, "21 lis 2026, 10:00")).assertExists()
        clickText(str(R.string.voice_back_home))

        assertEquals(1, exits)
    }

    @Test
    fun unavailable_withoutNextDateHidesTheDateLine() {
        show(viewModel(VoiceGateUiState(step = VoiceGateStep.UNAVAILABLE, nextWindowText = null)))

        rule.onNodeWithText(str(R.string.voice_unavailable)).assertExists()
        rule.onNodeWithText(str(R.string.voice_unavailable_next, "")).assertDoesNotExist()
    }
}
