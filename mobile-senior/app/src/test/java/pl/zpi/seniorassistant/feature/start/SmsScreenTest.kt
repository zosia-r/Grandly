package pl.zpi.seniorassistant.feature.start

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.provider.Telephony
import android.speech.RecognizerIntent
import androidx.activity.result.ActivityResult
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.core.notifications.SmsNotificationRouter
import pl.zpi.seniorassistant.data.model.SeniorContact
import pl.zpi.seniorassistant.data.model.SmsMessage
import pl.zpi.seniorassistant.feature.start.sms.SmsBubble
import pl.zpi.seniorassistant.feature.start.sms.SmsScreen

class SmsScreenTest : ScreenTestBase() {

    private val contactsFlow = MutableStateFlow<List<SeniorContact>>(emptyList())
    private val messagesFlow = MutableStateFlow<List<SmsMessage>>(emptyList())
    private val loadingFlow = MutableStateFlow(false)
    private val vm = mockk<CallViewModel>(relaxed = true) {
        every { contacts } returns contactsFlow
        every { messages } returns messagesFlow
        every { isLoading } returns loadingFlow
    }

    private val anna = contact(1, "Anna Nowak", favorite = true, number = "500100200")
    private val jan = contact(2, "Jan Kowalski", number = "600700800")

    @After
    fun clearRouter() {
        SmsNotificationRouter.pendingPhoneNumber.value = null
    }

    private fun show(
        contacts: List<SeniorContact> = listOf(anna, jan),
        onBack: () -> Unit = {},
        onDialpad: (() -> Unit)? = null
    ) {
        contactsFlow.value = contacts
        setScreen {
            SmsScreen(onBackClick = onBack, onDialpadClick = onDialpad, viewModel = vm)
        }
    }

    private fun openConversation(name: String = "Anna Nowak") {
        ctx.granted += Manifest.permission.READ_SMS
        clickText(name)
        rule.waitForIdle()
    }

    private fun typeMessage(text: String) {
        rule.onNode(hasSetTextAction()).performTextInput(text)
    }


    @Test
    fun contactList_showsTitleSectionsAndContacts() {
        show()

        rule.onAllNodesWithText(str(R.string.title_send_sms)).onFirst().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.section_favorites)).assertIsDisplayed()
        rule.onNodeWithText("Anna Nowak").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.section_other_contacts)).assertIsDisplayed()
        rule.onNodeWithText("Jan Kowalski").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_enter_number)).assertIsDisplayed()
    }

    @Test
    fun contactList_empty_showsPlaceholder() {
        show(contacts = emptyList())

        rule.onNodeWithText(str(R.string.empty_contacts)).assertIsDisplayed()
    }

    @Test
    fun contactList_pairedFavoritesWithOddRest_andOthers() {
        show(
            listOf(
                anna,
                contact(3, "Ewa Zielinska", favorite = true),
                contact(4, "Piotr Wisniewski", favorite = true),
                jan
            )
        )

        rule.onNodeWithText("Anna Nowak").assertIsDisplayed()
        rule.onNodeWithText("Ewa Zielinska").assertIsDisplayed()
        rule.onNodeWithText("Piotr Wisniewski").assertIsDisplayed()
        rule.onNodeWithText("Jan Kowalski").assertIsDisplayed()
    }

    @Test
    fun contactList_onlyOthers_hasNoSectionHeaders() {
        show(listOf(jan))

        rule.onNodeWithText("Jan Kowalski").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.section_other_contacts)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.section_favorites)).assertDoesNotExist()
    }

    @Test
    fun dialpadButton_invokesCallbackWhenProvided() {
        var dialpad = 0
        show(onDialpad = { dialpad++ })

        rule.onNodeWithText(str(R.string.btn_enter_number)).performClick()

        assertEquals(1, dialpad)
    }

    @Test
    fun dialpadButton_withoutCallback_doesNothing() {
        show(onDialpad = null)

        rule.onNodeWithText(str(R.string.btn_enter_number)).performClick()

        rule.onAllNodesWithText(str(R.string.title_send_sms)).onFirst().assertIsDisplayed()
    }

    @Test
    fun backOnContactList_invokesOnBackClick() {
        var back = 0
        show(onBack = { back++ })

        rule.onNodeWithText(str(R.string.btn_back)).performClick()

        assertEquals(1, back)
    }


    @Test
    fun withReadContactsPermission_fetchesContacts() {
        ctx.granted += Manifest.permission.READ_CONTACTS
        show()

        verify(atLeast = 1) { vm.fetchContacts() }
    }

    @Test
    fun withoutReadContactsPermission_doesNotFetchOnStart() {
        registry.permissionGranted = { false }
        show()

        verify(exactly = 0) { vm.fetchContacts() }
    }

    @Test
    fun notDefaultSmsApp_requestsRoleAndThenFetchesContactsWhenGranted() {
        val roleIntent = Intent("test.REQUEST_ROLE")
        ctx.roleManager = mockk<RoleManager> {
            every { isRoleAvailable(RoleManager.ROLE_SMS) } returns true
            every { isRoleHeld(RoleManager.ROLE_SMS) } returns false
            every { createRequestRoleIntent(RoleManager.ROLE_SMS) } returns roleIntent
        }
        registry.permissionGranted = { true }
        show()

        assertTrue(registry.intentRequests.contains(roleIntent))
        assertTrue(registry.multiPermissionRequests.any { Manifest.permission.READ_CONTACTS in it })
        verify(atLeast = 1) { vm.fetchContacts() }
    }

    @Test
    fun roleUnavailable_doesNotLaunchRoleRequest() {
        ctx.roleManager = mockk<RoleManager> {
            every { isRoleAvailable(RoleManager.ROLE_SMS) } returns false
        }
        show()

        assertTrue(registry.intentRequests.none { it.action == "test.REQUEST_ROLE" })
    }


    @Test
    fun selectingContact_showsNameAndEmptyPromptAndLoadsMessages() {
        show()
        openConversation()

        rule.onNodeWithText("Anna Nowak").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.sms_no_messages_prompt, "Anna Nowak")).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.hint_type_message)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_dictate)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_send)).assertIsDisplayed()
        verify(exactly = 1) { vm.loadMessages("500100200") }
    }

    @Test
    fun selectingContact_withoutReadSms_requestsPermissionAndLoadsWhenGranted() {
        registry.permissionGranted = { true }
        show()

        clickText("Jan Kowalski")
        rule.waitForIdle()

        assertTrue(registry.permissionRequests.contains(Manifest.permission.READ_SMS))
        verify(exactly = 1) { vm.loadMessages("600700800") }
    }

    @Test
    fun selectingContact_withoutReadSms_deniedDoesNotLoad() {
        registry.permissionGranted = { false }
        show()

        clickText("Jan Kowalski")
        rule.waitForIdle()

        assertTrue(registry.permissionRequests.contains(Manifest.permission.READ_SMS))
        verify(exactly = 0) { vm.loadMessages(any()) }
    }

    @Test
    fun backInConversation_returnsToContactList() {
        var back = 0
        show(onBack = { back++ })
        openConversation()

        rule.onNodeWithText(str(R.string.btn_back)).performClick()

        rule.onAllNodesWithText(str(R.string.title_send_sms)).onFirst().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.section_favorites)).assertIsDisplayed()
        assertEquals(0, back)
    }

    @Test
    fun loading_hidesEmptyPrompt() {
        loadingFlow.value = true
        show()
        openConversation()

        rule.onNodeWithText(str(R.string.sms_no_messages_prompt, "Anna Nowak")).assertDoesNotExist()
    }

    @Test
    fun messages_areRenderedAsBubbles() {
        messagesFlow.value = listOf(
            SmsMessage(1, "Cześć babciu", 1L, false),
            SmsMessage(2, "Hej, wnuczku", 2L, true)
        )
        show()
        openConversation()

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
        openConversation()
        val observer = ctx.observers.last()

        observer.onChange(false)
        verify(exactly = 2) { vm.loadMessages("500100200") }

        ctx.granted -= Manifest.permission.READ_SMS
        observer.onChange(false)
        verify(exactly = 2) { vm.loadMessages("500100200") }
    }


    @Test
    fun pendingNumber_matchingContact_opensItsConversationAndClearsRouter() {
        ctx.granted += Manifest.permission.READ_SMS
        SmsNotificationRouter.pendingPhoneNumber.value = "+48 600 700 800"
        show()
        rule.waitForIdle()

        rule.onNodeWithText(str(R.string.sms_no_messages_prompt, "Jan Kowalski")).assertIsDisplayed()
        assertEquals(null, SmsNotificationRouter.pendingPhoneNumber.value)
        verify { vm.loadMessages("600700800") }
    }

    @Test
    fun pendingNumber_unknownNumber_opensConversationNamedByNumber() {
        ctx.granted += Manifest.permission.READ_SMS
        SmsNotificationRouter.pendingPhoneNumber.value = "123456789"
        show()
        rule.waitForIdle()

        rule.onNodeWithText(str(R.string.sms_no_messages_prompt, "123456789")).assertIsDisplayed()
        verify { vm.loadMessages("123456789") }
    }

    @Test
    fun pendingNumber_withoutContacts_isNotConsumed() {
        SmsNotificationRouter.pendingPhoneNumber.value = "123456789"
        show(contacts = emptyList())
        rule.waitForIdle()

        assertEquals("123456789", SmsNotificationRouter.pendingPhoneNumber.value)
        rule.onNodeWithText(str(R.string.empty_contacts)).assertIsDisplayed()
    }


    @Test
    fun send_withBlankMessage_doesNothing() {
        ctx.granted += Manifest.permission.SEND_SMS
        show()
        openConversation()

        typeMessage("   ")
        rule.onNodeWithText(str(R.string.btn_send)).performClick()

        verify(exactly = 0) { ctx.smsManager.sendTextMessage(any(), any(), any(), any(), any()) }
        verify(exactly = 0) { ctx.resolver.insert(any(), any()) }
    }

    @Test
    fun send_withPermission_sendsSavesAndClearsInput() {
        ctx.granted += Manifest.permission.SEND_SMS
        show()
        openConversation()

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
        openConversation()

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
        openConversation()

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
        openConversation()

        rule.onNodeWithText(str(R.string.btn_dictate)).performClick()
        rule.waitForIdle()

        assertTrue(registry.intentRequests.any { it.action == RecognizerIntent.ACTION_RECOGNIZE_SPEECH })
        rule.onNodeWithText("dyktowany tekst").assertIsDisplayed()
    }

    @Test
    fun dictate_appendsToExistingText() {
        registry.activityResult = { speechResult("drugi") }
        show()
        openConversation()
        typeMessage("pierwszy")

        rule.onNodeWithText(str(R.string.btn_dictate)).performClick()
        rule.waitForIdle()

        rule.onNodeWithText("pierwszy drugi").assertIsDisplayed()
    }

    @Test
    fun dictate_cancelledOrEmptyResult_keepsInputEmpty() {
        show()
        openConversation()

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
        openConversation()
        registry.onLaunchHook = { if (it is Intent) throw IllegalStateException("no recognizer") }

        rule.onNodeWithText(str(R.string.btn_dictate)).performClick()
        rule.waitForIdle()

        rule.onNodeWithText(str(R.string.hint_type_message)).assertIsDisplayed()
    }

    @Test
    fun evenNumberOfFavorites_rendersInPairsWithoutSpacer() {
        show(contacts = listOf(anna, contact(2, "Jan Kowalski", favorite = true)))

        rule.onNodeWithText("Anna Nowak").assertIsDisplayed()
        rule.onNodeWithText("Jan Kowalski").assertIsDisplayed()
    }

    @Test
    fun supportsCustomModifier() {
        setScreen {
            SmsScreen(
                onBackClick = {},
                modifier = Modifier,
                viewModel = vm
            )
        }
        rule.onAllNodesWithText(str(R.string.title_send_sms)).onFirst().assertIsDisplayed()
    }
}

@Config(sdk = [28], qualifiers = "w411dp-h1200dp")
class SmsScreenLegacySdkTest : ScreenTestBase() {

    @Test
    fun notDefaultSmsApp_requestsChangeDefaultIntent() {
        val vm = mockk<CallViewModel>(relaxed = true) {
            every { contacts } returns MutableStateFlow(emptyList())
            every { messages } returns MutableStateFlow(emptyList())
            every { isLoading } returns MutableStateFlow(false)
        }
        setScreen { SmsScreen(onBackClick = {}, viewModel = vm) }
        rule.waitForIdle()

        val intent = registry.intentRequests.first { it.action == Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT }
        assertEquals(ctx.packageName, intent.getStringExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME))
        assertTrue(registry.multiPermissionRequests.any { Manifest.permission.READ_CONTACTS in it })
    }
}
