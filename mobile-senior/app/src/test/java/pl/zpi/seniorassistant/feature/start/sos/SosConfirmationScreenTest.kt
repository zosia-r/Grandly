package pl.zpi.seniorassistant.feature.start.sos

import android.Manifest
import android.content.Intent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.and
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.feature.start.ScreenTestBase

class SosConfirmationScreenTest : ScreenTestBase() {

    private val stateFlow = MutableStateFlow(SosState.IDLE)
    private val phoneFlow = MutableStateFlow(true)
    private val vm = mockk<SosViewModel>(relaxed = true) {
        every { state } returns stateFlow
        every { hasCaregiverPhone } returns phoneFlow
    }
    private var doneCalls = 0

    private val liveRegion = SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)

    private fun show(state: SosState = SosState.IDLE, hasPhone: Boolean = true) {
        stateFlow.value = state
        phoneFlow.value = hasPhone
        rule.mainClock.autoAdvance = false
        setScreen { SosConfirmationScreen(onDone = { doneCalls++ }, viewModel = vm) }
        rule.mainClock.advanceTimeByFrame()
    }

    @Test
    fun idle_showsQuestionCountdownAndBothButtons() {
        show()

        rule.onNodeWithText(str(R.string.sos_confirm_message)).assertExists()
        rule.onNodeWithText(str(R.string.sos_auto_send_countdown, 10)).assertExists()
        rule.onNodeWithText(str(R.string.btn_send_sos)).assertExists()
        rule.onNodeWithText(str(R.string.btn_cancel)).assertExists()
    }

    @Test
    fun countdown_isAnnouncedByScreenReader() {
        show()

        rule.onNode(hasText(str(R.string.sos_auto_send_countdown, 10)) and liveRegion).assertExists()
    }

    @Test
    fun countdown_ticksDownEverySecond() {
        show()

        rule.mainClock.advanceTimeBy(3_000)

        rule.onNodeWithText(str(R.string.sos_auto_send_countdown, 7)).assertExists()
    }

    @Test
    fun countdown_sendsSosAutomaticallyAfterTenSeconds() {
        show()

        rule.mainClock.advanceTimeBy(9_000)
        verify(exactly = 0) { vm.sendSos(any()) }

        rule.mainClock.advanceTimeBy(1_500)
        verify(exactly = 1) { vm.sendSos(any()) }
    }

    @Test
    fun cancel_closesScreenWithoutSending() {
        show()

        rule.onNodeWithText(str(R.string.btn_cancel)).performClick()

        assertEquals(1, doneCalls)
        verify(exactly = 0) { vm.sendSos(any()) }
    }

    @Test
    fun sendButton_sendsSosImmediately() {
        show()

        rule.onNodeWithText(str(R.string.btn_send_sos)).performClick()

        verify(exactly = 1) { vm.sendSos(any()) }
    }

    @Test
    fun withCallPermission_caregiverIsCalledDirectly() {
        ctx.granted += Manifest.permission.CALL_PHONE
        val onCall = slot<(String) -> Unit>()
        every { vm.sendSos(capture(onCall)) } returns Unit
        show()

        rule.onNodeWithText(str(R.string.btn_send_sos)).performClick()
        onCall.captured("500100200")

        assertEquals(Intent.ACTION_CALL, ctx.startedIntents.last().action)
        assertEquals("tel:500100200", ctx.startedIntents.last().data.toString())
    }

    @Test
    fun withoutCallPermission_dialerIsOpenedInstead() {
        val onCall = slot<(String) -> Unit>()
        every { vm.sendSos(capture(onCall)) } returns Unit
        show()

        rule.onNodeWithText(str(R.string.btn_send_sos)).performClick()
        onCall.captured("500100200")

        assertEquals(Intent.ACTION_DIAL, ctx.startedIntents.last().action)
    }

    @Test
    fun withCaregiverPhone_explainsSmsAndCall() {
        show(hasPhone = true)

        rule.onNodeWithText(str(R.string.sos_confirm_details)).assertExists()
        rule.onNodeWithText(str(R.string.sos_confirm_details_push_only)).assertDoesNotExist()
    }

    @Test
    fun withoutCaregiverPhone_explainsPushOnly() {
        show(hasPhone = false)

        rule.onNodeWithText(str(R.string.sos_confirm_details_push_only)).assertExists()
        rule.onNodeWithText(str(R.string.sos_confirm_details)).assertDoesNotExist()
    }

    @Test
    fun details_areNotPresentedAsAnError() {
        show()

        rule.onNode(liveRegion and hasAnyDescendant(hasText(str(R.string.sos_confirm_details))))
            .assertDoesNotExist()
    }

    @Test
    fun sending_disablesSendButtonAndStopsCountdown() {
        show(state = SosState.SENDING)

        rule.onNodeWithText(str(R.string.btn_send_sos)).assertIsNotEnabled()
        rule.onNodeWithText(str(R.string.sos_auto_send_countdown, 10)).assertDoesNotExist()
        rule.mainClock.advanceTimeBy(11_000)
        verify(exactly = 0) { vm.sendSos(any()) }
    }

    @Test
    fun failed_showsAnnouncedErrorAndAllowsRetry() {
        show(state = SosState.FAILED)

        rule.onNode(liveRegion and hasAnyDescendant(hasText(str(R.string.sos_failed_message)))).assertExists()
        rule.onNodeWithText(str(R.string.btn_send_sos)).performClick()
        verify(exactly = 1) { vm.sendSos(any()) }
    }

    @Test
    fun sent_showsConfirmationAndClosesAfterTwoSeconds() {
        show(state = SosState.SENT)

        rule.onNode(hasText(str(R.string.sos_sent_message)) and liveRegion).assertExists()
        rule.onNodeWithText(str(R.string.btn_send_sos)).assertDoesNotExist()
        assertEquals(0, doneCalls)

        rule.mainClock.advanceTimeBy(2_500)

        assertEquals(1, doneCalls)
    }
}
