package pl.zpi.seniorassistant.feature.start

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.result.ActivityResult
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.data.model.SmsMessage
import pl.zpi.seniorassistant.feature.start.sms.SmsBubble
import pl.zpi.seniorassistant.feature.start.sms.SmsConversationScreen

class SmsConversationScreenTest : ScreenTestBase() {

    private val messagesFlow = MutableStateFlow<List<SmsMessage>>(emptyList())
    private val loadingFlow = MutableStateFlow(false)
    private val vm = mockk<CallViewModel>(relaxed = true) {
        every { contacts } returns MutableStateFlow(emptyList())
        every { messages } returns messagesFlow
        every { isLoading } returns loadingFlow
    }

    private fun show(
        name: String = "Anna Nowak",
        number: String = "500100200",
        readSms: Boolean = true,
        onBack: () -> Unit = {}
    ) {
        if (readSms) ctx.granted += Manifest.permission.READ_SMS
        setScreen {
            SmsConversationScreen(
                contactName = name,
                contactNumber = number,
                onBackClick = onBack,
                viewModel = vm
            )
        }
        rule.waitForIdle()
    }

    private fun typeMessage(text: String) {
        rule.onNode(hasSetTextAction()).performTextInput(text)
    }

    @Test
    fun opening_showsNameAndEmptyPromptAndLoadsMessages() {
        show()

        rule.onNodeWithText("Anna Nowak").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.sms_no_messages_prompt, "Anna Nowak")).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.hint_type_message)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_dictate)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_send)).assertIsDisplayed()
        verify(exactly = 1) { vm.loadMessages("500100200") }
    }

    @Test
    fun opening_withoutReadSms_requestsPermissionAndLoadsWhenGranted() {
        registry.permissionGranted = { true }

        show(number = "600700800", readSms = false)

        assertTrue(registry.permissionRequests.contains(Manifest.permission.READ_SMS))
        verify(exactly = 1) { vm.loadMessages("600700800") }
    }

    @Test
    fun opening_withoutReadSms_deniedDoesNotLoad() {
        registry.permissionGranted = { false }

        show(number = "600700800", readSms = false)

        assertTrue(registry.permissionRequests.contains(Manifest.permission.READ_SMS))
        verify(exactly = 0) { vm.loadMessages(any()) }
    }

    @Test
    fun backButton_invokesOnBackClick() {
        var back = 0
        show(onBack = { back++ })

        rule.onNodeWithText(str(R.string.btn_back)).performClick()

        assertEquals(1, back)
    }

    @Test
    fun loading_hidesEmptyPrompt() {
        loadingFlow.value = true

        show()

        rule.onNodeWithText(str(R.string.sms_no_messages_prompt, "Anna Nowak")).assertDoesNotExist()
    }

    @Test
    fun messages_areRenderedAsBubbles() {
        messagesFlow.value = listOf(
            SmsMessage(1, "Cześć babciu", 1L, false),
            SmsMessage(2, "Hej, wnuczku", 2L, true)
        )

        show()

        rule.onNodeWithText("Cześć babciu").assertIsDisplayed()
        rule.onNodeWithText("Hej, wnuczku").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.sms_no_messages_prompt, "Anna Nowak")).assertDoesNotExist()
    }

    @Test
    fun smsBubble_rendersBodyForBothDirections() {
        setScreen {
            androidx.compose.foundation.layout.Column {
                SmsBubble(SmsMessage(1, "przychodząca", 1L, false))
                SmsBubble(SmsMessage(2, "wychodząca", 2L, true))
            }
        }

        rule.onNodeWithText("przychodząca").assertIsDisplayed()
        rule.onNodeWithText("wychodząca").assertIsDisplayed()
    }

    @Test
    fun smsBubble_click_invokesOnClick() {
        var clicks = 0
        setScreen {
            SmsBubble(SmsMessage(1, "do przeczytania", 1L, false), onClick = { clicks++ })
        }

        rule.onNodeWithText("do przeczytania").performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun smsBubble_whileSpeaking_showsBodyAndStaysClickable() {
        var clicks = 0
        setScreen {
            SmsBubble(
                SmsMessage(1, "czytana wiadomość", 1L, true),
                isSpeaking = true,
                onClick = { clicks++ }
            )
        }

        rule.onNodeWithText("czytana wiadomość").assertIsDisplayed()
        rule.onNodeWithText("czytana wiadomość").performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun contentObserver_reloadsMessagesOnlyWithReadSmsPermission() {
        show()
        val observer = ctx.observers.last()

        observer.onChange(false)
        verify(exactly = 2) { vm.loadMessages("500100200") }

        ctx.granted -= Manifest.permission.READ_SMS
        observer.onChange(false)
        verify(exactly = 2) { vm.loadMessages("500100200") }
    }

    @Test
    fun send_withBlankMessage_doesNothing() {
        ctx.granted += Manifest.permission.SEND_SMS
        show()

        typeMessage("   ")
        rule.onNodeWithText(str(R.string.btn_send)).performClick()

        verify(exactly = 0) { ctx.smsManager.sendTextMessage(any(), any(), any(), any(), any()) }
        verify(exactly = 0) { ctx.resolver.insert(any(), any()) }
    }

    @Test
    fun send_withPermission_sendsSavesAndClearsInput() {
        ctx.granted += Manifest.permission.SEND_SMS
        show()

        typeMessage("Dzień dobry")
        rule.onNodeWithText(str(R.string.btn_send)).performClick()
        rule.waitForIdle()

        verify(exactly = 1) {
            ctx.smsManager.sendTextMessage("500100200", null, "Dzień dobry", null, null)
        }
        verify(exactly = 1) { ctx.resolver.insert(any(), any()) }
        rule.onNodeWithText("Dzień dobry").assertDoesNotExist()
        rule.onNodeWithText(str(R.string.hint_type_message)).assertIsDisplayed()
    }

    @Test
    fun send_withoutPermission_requestsAndSendsWhenGranted() {
        registry.permissionGranted = { true }
        show()

        typeMessage("Hej")
        rule.onNodeWithText(str(R.string.btn_send)).performClick()
        rule.waitForIdle()

        assertTrue(registry.permissionRequests.contains(Manifest.permission.SEND_SMS))
        verify(exactly = 1) { ctx.smsManager.sendTextMessage("500100200", null, "Hej", null, null) }
        rule.onNodeWithText(str(R.string.hint_type_message)).assertIsDisplayed()
    }

    @Test
    fun send_withoutPermission_deniedKeepsTextAndDoesNotSend() {
        registry.permissionGranted = { it != Manifest.permission.SEND_SMS }
        show()

        typeMessage("Hej")
        rule.onNodeWithText(str(R.string.btn_send)).performClick()
        rule.waitForIdle()

        assertTrue(registry.permissionRequests.contains(Manifest.permission.SEND_SMS))
        verify(exactly = 0) { ctx.smsManager.sendTextMessage(any(), any(), any(), any(), any()) }
        rule.onNodeWithText("Hej").assertIsDisplayed()
    }

    private fun speechResult(text: String?) = ActivityResult(
        Activity.RESULT_OK,
        Intent().apply {
            if (text != null) putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, arrayListOf(text))
        }
    )

    @Test
    fun dictate_launchesRecognizerAndFillsEmptyInput() {
        registry.activityResult = { speechResult("dyktowany tekst") }
        show()

        rule.onNodeWithText(str(R.string.btn_dictate)).performClick()
        rule.waitForIdle()

        assertTrue(registry.intentRequests.any { it.action == RecognizerIntent.ACTION_RECOGNIZE_SPEECH })
        rule.onNodeWithText("dyktowany tekst").assertIsDisplayed()
    }

    @Test
    fun dictate_appendsToExistingText() {
        registry.activityResult = { speechResult("drugi") }
        show()
        typeMessage("pierwszy")

        rule.onNodeWithText(str(R.string.btn_dictate)).performClick()
        rule.waitForIdle()

        rule.onNodeWithText("pierwszy drugi").assertIsDisplayed()
    }

    @Test
    fun dictate_cancelledOrEmptyResult_keepsInputEmpty() {
        show()

        registry.activityResult = { ActivityResult(Activity.RESULT_CANCELED, null) }
        rule.onNodeWithText(str(R.string.btn_dictate)).performClick()
        registry.activityResult = { speechResult(null) }
        rule.onNodeWithText(str(R.string.btn_dictate)).performClick()
        registry.activityResult = { speechResult("  ") }
        rule.onNodeWithText(str(R.string.btn_dictate)).performClick()
        rule.waitForIdle()

        rule.onNodeWithText(str(R.string.hint_type_message)).assertIsDisplayed()
    }

    @Test
    fun dictate_whenRecognizerMissing_doesNotCrash() {
        show()
        registry.onLaunchHook = { if (it is Intent) throw IllegalStateException("no recognizer") }

        rule.onNodeWithText(str(R.string.btn_dictate)).performClick()
        rule.waitForIdle()

        rule.onNodeWithText(str(R.string.hint_type_message)).assertIsDisplayed()
    }
}
