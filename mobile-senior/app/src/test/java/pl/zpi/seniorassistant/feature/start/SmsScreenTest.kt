package pl.zpi.seniorassistant.feature.start

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.provider.Telephony
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import pl.zpi.seniorassistant.feature.start.sms.SmsScreen

class SmsScreenTest : ScreenTestBase() {

    private val contactsFlow = MutableStateFlow<List<SeniorContact>>(emptyList())
    private val messagesFlow = MutableStateFlow<List<SmsMessage>>(emptyList())
    private val loadingFlow = MutableStateFlow(false)
    private val contactsLoadingFlow = MutableStateFlow(false)
    private val vm = mockk<CallViewModel>(relaxed = true) {
        every { contacts } returns contactsFlow
        every { messages } returns messagesFlow
        every { isLoading } returns loadingFlow
        every { isContactsLoading } returns contactsLoadingFlow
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
        onDialpad: (() -> Unit)? = null,
        onContact: (SeniorContact) -> Unit = {}
    ) {
        contactsFlow.value = contacts
        setScreen {
            SmsScreen(
                onBackClick = onBack,
                onContactClick = onContact,
                onDialpadClick = onDialpad,
                viewModel = vm
            )
        }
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
        rule.onNodeWithContentDescription(str(R.string.contacts_loading)).assertDoesNotExist()
    }

    @Test
    fun contactList_whileLoading_showsSpinnerInsteadOfEmptyMessage() {
        contactsLoadingFlow.value = true
        show(contacts = emptyList())

        rule.onNodeWithContentDescription(str(R.string.contacts_loading)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.empty_contacts)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.btn_enter_number)).assertIsDisplayed()
    }

    @Test
    fun contactList_afterLoading_showsContacts() {
        contactsLoadingFlow.value = true
        show(contacts = emptyList())

        contactsFlow.value = listOf(anna, jan)
        contactsLoadingFlow.value = false
        rule.waitForIdle()

        rule.onNodeWithContentDescription(str(R.string.contacts_loading)).assertDoesNotExist()
        rule.onNodeWithText("Anna Nowak").assertIsDisplayed()
    }

    @Test
    fun contactsPermissionDenied_stopsLoading() {
        ctx.roleManager = mockk<RoleManager> {
            every { isRoleAvailable(RoleManager.ROLE_SMS) } returns true
            every { isRoleHeld(RoleManager.ROLE_SMS) } returns false
            every { createRequestRoleIntent(RoleManager.ROLE_SMS) } returns Intent("test.REQUEST_ROLE")
        }
        registry.permissionGranted = { false }
        show(contacts = emptyList())

        verify(exactly = 0) { vm.fetchContacts() }
        verify(atLeast = 1) { vm.onContactsUnavailable() }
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
    fun clickingContact_reportsIt() {
        val opened = mutableListOf<SeniorContact>()
        show(onContact = { opened += it })

        clickText("Jan Kowalski")

        assertEquals(listOf(jan), opened)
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
        verify(exactly = 1) { vm.onContactsUnavailable() }
    }

    @Test
    fun pendingNumber_matchingContact_opensItAndClearsRouter() {
        val opened = mutableListOf<SeniorContact>()
        SmsNotificationRouter.pendingPhoneNumber.value = "+48 600 700 800"
        show(onContact = { opened += it })
        rule.waitForIdle()

        assertEquals(listOf(jan), opened)
        assertEquals(null, SmsNotificationRouter.pendingPhoneNumber.value)
    }

    @Test
    fun pendingNumber_unknownNumber_opensContactNamedByNumber() {
        val opened = mutableListOf<SeniorContact>()
        SmsNotificationRouter.pendingPhoneNumber.value = "123456789"
        show(onContact = { opened += it })
        rule.waitForIdle()

        assertEquals(1, opened.size)
        assertEquals("123456789", opened.single().name)
        assertEquals("123456789", opened.single().number)
        assertEquals(null, SmsNotificationRouter.pendingPhoneNumber.value)
    }

    @Test
    fun pendingNumber_withoutContacts_isNotConsumed() {
        val opened = mutableListOf<SeniorContact>()
        SmsNotificationRouter.pendingPhoneNumber.value = "123456789"
        show(contacts = emptyList(), onContact = { opened += it })
        rule.waitForIdle()

        assertEquals("123456789", SmsNotificationRouter.pendingPhoneNumber.value)
        assertTrue(opened.isEmpty())
        rule.onNodeWithText(str(R.string.empty_contacts)).assertIsDisplayed()
    }

    @Test
    fun evenNumberOfFavorites_rendersInPairsWithoutSpacer() {
        show(contacts = listOf(anna, contact(2, "Jan Kowalski", favorite = true)))

        rule.onNodeWithText("Anna Nowak").assertIsDisplayed()
        rule.onNodeWithText("Jan Kowalski").assertIsDisplayed()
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
            every { isContactsLoading } returns MutableStateFlow(false)
        }
        setScreen { SmsScreen(onBackClick = {}, onContactClick = {}, viewModel = vm) }
        rule.waitForIdle()

        val intent = registry.intentRequests.first { it.action == Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT }
        assertEquals(ctx.packageName, intent.getStringExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME))
        assertTrue(registry.multiPermissionRequests.any { Manifest.permission.READ_CONTACTS in it })
    }
}
