package pl.zpi.seniorassistant.feature.start

import android.Manifest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.data.model.SeniorContact

class CallScreenTest : ScreenTestBase() {

    private val contactsFlow = MutableStateFlow<List<SeniorContact>>(emptyList())
    private val contactsLoadingFlow = MutableStateFlow(false)
    private val vm = mockk<CallViewModel>(relaxed = true) {
        every { contacts } returns contactsFlow
        every { isContactsLoading } returns contactsLoadingFlow
    }

    private fun show(
        contacts: List<SeniorContact> = emptyList(),
        loading: Boolean = false,
        onBack: () -> Unit = {},
        onDialpad: () -> Unit = {},
        onContact: (String, String, Long) -> Unit = { _, _, _ -> }
    ) {
        contactsFlow.value = contacts
        contactsLoadingFlow.value = loading
        setScreen {
            CallScreen(
                onBackClick = onBack,
                onDialpadClick = onDialpad,
                onContactClick = onContact,
                viewModel = vm
            )
        }
    }

    @Test
    fun emptyContacts_showsPlaceholderAndNoSections() {
        show()

        rule.onNodeWithText(str(R.string.empty_contacts)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.section_favorites)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.section_other_contacts)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.btn_enter_number)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_back)).assertIsDisplayed()
    }

    @Test
    fun whileLoading_showsSpinnerInsteadOfEmptyMessage() {
        show(loading = true)

        rule.onNodeWithContentDescription(str(R.string.contacts_loading)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.empty_contacts)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.btn_enter_number)).assertIsDisplayed()
    }

    @Test
    fun afterLoading_spinnerIsReplacedByContacts() {
        show(loading = true)

        contactsFlow.value = listOf(contact(1, "Anna Nowak"))
        contactsLoadingFlow.value = false
        rule.waitForIdle()

        rule.onNodeWithContentDescription(str(R.string.contacts_loading)).assertDoesNotExist()
        rule.onNodeWithText("Anna Nowak").assertIsDisplayed()
    }

    @Test
    fun loadedWithoutContacts_hidesSpinnerAndShowsEmptyMessage() {
        show(loading = false)

        rule.onNodeWithContentDescription(str(R.string.contacts_loading)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.empty_contacts)).assertIsDisplayed()
    }

    @Test
    fun withReadContactsPermission_fetchesContactsWithoutRequest() {
        ctx.granted += Manifest.permission.READ_CONTACTS
        show()

        verify(exactly = 1) { vm.fetchContacts() }
        assertTrue(registry.permissionRequests.isEmpty())
    }

    @Test
    fun withoutPermission_requestsAndFetchesWhenGranted() {
        registry.permissionGranted = { true }
        show()

        assertEquals(listOf(Manifest.permission.READ_CONTACTS), registry.permissionRequests)
        verify(exactly = 1) { vm.fetchContacts() }
    }

    @Test
    fun withoutPermission_doesNotFetchWhenDenied() {
        registry.permissionGranted = { false }
        show()

        assertEquals(listOf(Manifest.permission.READ_CONTACTS), registry.permissionRequests)
        verify(exactly = 0) { vm.fetchContacts() }
        verify(exactly = 1) { vm.onContactsUnavailable() }
    }

    @Test
    fun singleFavorite_showsFavoritesHeaderOnly() {
        show(listOf(contact(1, "Anna Nowak", favorite = true)))

        rule.onNodeWithText(str(R.string.section_favorites)).assertIsDisplayed()
        rule.onNodeWithText("Anna Nowak").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.section_other_contacts)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.empty_contacts)).assertDoesNotExist()
    }

    @Test
    fun oddNumberOfFavorites_andOthers_showAllSections() {
        show(
            listOf(
                contact(1, "Anna Nowak", favorite = true),
                contact(2, "Jan Kowalski", favorite = true),
                contact(3, "Ewa Zielinska", favorite = true),
                contact(4, "Piotr Wisniewski")
            )
        )

        rule.onNodeWithText(str(R.string.section_favorites)).assertIsDisplayed()
        rule.onNodeWithText("Anna Nowak").assertIsDisplayed()
        rule.onNodeWithText("Jan Kowalski").assertIsDisplayed()
        rule.onNodeWithText("Ewa Zielinska").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.section_other_contacts)).assertIsDisplayed()
        rule.onNodeWithText("Piotr Wisniewski").assertIsDisplayed()
    }

    @Test
    fun onlyOtherContacts_hideSectionHeader() {
        show(listOf(contact(5, "Marek Lis")))

        rule.onNodeWithText("Marek Lis").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.section_other_contacts)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.section_favorites)).assertDoesNotExist()
    }

    @Test
    fun clickingFavorite_reportsNameNumberAndId() {
        var clicked: Triple<String, String, Long>? = null
        show(listOf(contact(1, "Anna Nowak", favorite = true, number = "111")), onContact = { n, num, id ->
            clicked = Triple(n, num, id)
        })

        rule.onNodeWithText("Anna Nowak").performClick()

        assertEquals(Triple("Anna Nowak", "111", 1L), clicked)
    }

    @Test
    fun clickingPairedFavorite_reportsContact() {
        var clicked: Triple<String, String, Long>? = null
        show(
            listOf(
                contact(1, "Anna Nowak", favorite = true),
                contact(2, "Jan Kowalski", favorite = true, number = "222")
            ),
            onContact = { n, num, id -> clicked = Triple(n, num, id) }
        )

        rule.onNodeWithText("Jan Kowalski").performClick()

        assertEquals(Triple("Jan Kowalski", "222", 2L), clicked)
    }

    @Test
    fun clickingOtherContact_reportsContact() {
        var clicked: Triple<String, String, Long>? = null
        show(listOf(contact(7, "Marek Lis", number = "777")), onContact = { n, num, id ->
            clicked = Triple(n, num, id)
        })

        rule.onNodeWithText("Marek Lis").performClick()

        assertEquals(Triple("Marek Lis", "777", 7L), clicked)
    }

    @Test
    fun backAndDialpadButtons_invokeCallbacks() {
        var back = 0
        var dialpad = 0
        show(onBack = { back++ }, onDialpad = { dialpad++ })

        rule.onNodeWithText(str(R.string.btn_back)).performClick()
        rule.onNodeWithText(str(R.string.btn_enter_number)).performClick()

        assertEquals(1, back)
        assertEquals(1, dialpad)
    }

    @Test
    fun evenNumberOfFavorites_rendersInPairsWithoutSpacer() {
        show(
            listOf(
                contact(1, "Anna Nowak", favorite = true),
                contact(2, "Jan Kowalski", favorite = true)
            )
        )

        rule.onNodeWithText("Anna Nowak").assertIsDisplayed()
        rule.onNodeWithText("Jan Kowalski").assertIsDisplayed()
    }

    @Test
    fun supportsCustomModifier() {
        setScreen {
            CallScreen(
                onBackClick = {},
                onDialpadClick = {},
                onContactClick = { _, _, _ -> },
                modifier = androidx.compose.ui.Modifier,
                viewModel = vm
            )
        }
        rule.onNodeWithText(str(R.string.title_who_to_call)).assertIsDisplayed()
    }
}
