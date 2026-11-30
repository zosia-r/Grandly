package pl.zpi.seniorassistant.feature.start.photos.greetingCard

import android.net.Uri
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import pl.zpi.seniorassistant.core.network.GreetingCardRequestDto
import pl.zpi.seniorassistant.core.network.GreetingCategory
import pl.zpi.seniorassistant.data.repository.GreetingCardException
import pl.zpi.seniorassistant.data.repository.GreetingCardRepository
import pl.zpi.seniorassistant.feature.start.photos.picker.ContactPickerDelegate
import pl.zpi.seniorassistant.feature.start.photos.picker.ContactPickerState
import pl.zpi.seniorassistant.feature.start.photos.picker.MediaSendResult
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class GreetingCardViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = mockk<GreetingCardRepository>()
    private val pickerState = MutableStateFlow<ContactPickerState?>(null)
    private val sendResult = MutableStateFlow<MediaSendResult?>(null)
    private val delegate = mockk<ContactPickerDelegate>(relaxed = true) {
        every { state } returns pickerState
        every { this@mockk.sendResult } returns this@GreetingCardViewModelTest.sendResult
    }
    private val defaultLocale = Locale.getDefault()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        Locale.setDefault(Locale("pl", "PL"))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        Locale.setDefault(defaultLocale)
    }

    private fun filledViewModel(category: GreetingCategory = GreetingCategory.BIRTHDAY): GreetingCardViewModel {
        val vm = GreetingCardViewModel(repository, delegate)
        vm.onCategorySelected(category)
        vm.onCharacterChanged("  kotek ")
        vm.onTextChanged(" Sto lat! ")
        return vm
    }

    private fun failWith(code: Int?) {
        coEvery { repository.createCard(any()) } returns Result.failure(GreetingCardException(code))
    }

    @Test
    fun selectingAndClearingCategory() {
        val vm = GreetingCardViewModel(repository, delegate)

        vm.onCategorySelected(GreetingCategory.EASTER)
        assertEquals(GreetingCategory.EASTER, vm.uiState.value.category)

        vm.onCategoryCleared()
        assertNull(vm.uiState.value.category)
    }

    @Test
    fun fields_areCutToTheirMaximumLength() {
        val vm = GreetingCardViewModel(repository, delegate)

        vm.onCharacterChanged("a".repeat(100))
        vm.onTextChanged("b".repeat(100))
        vm.onNotesChanged("c".repeat(300))

        assertEquals(60, vm.uiState.value.character.length)
        assertEquals(60, vm.uiState.value.text.length)
        assertEquals(200, vm.uiState.value.notes.length)
    }

    @Test
    fun create_withoutRequiredFields_doesNotCallBackend() = runTest(dispatcher) {
        val vm = GreetingCardViewModel(repository, delegate)
        vm.onCategorySelected(GreetingCategory.BIRTHDAY)

        vm.onCreateClicked()
        advanceUntilIdle()

        coVerify(exactly = 0) { repository.createCard(any()) }
        assertEquals(GreetingCardStatus.Editing, vm.uiState.value.status)
    }

    @Test
    fun create_otherCategoryWithoutNotes_doesNotCallBackend() = runTest(dispatcher) {
        val vm = filledViewModel(GreetingCategory.OTHER)

        vm.onCreateClicked()
        advanceUntilIdle()

        coVerify(exactly = 0) { repository.createCard(any()) }
    }

    @Test
    fun create_sendsTrimmedRequestAndShowsGeneratingThenDone() = runTest(dispatcher) {
        val uri = mockk<Uri>()
        val request = slot<GreetingCardRequestDto>()
        coEvery { repository.createCard(capture(request)) } returns Result.success(uri)
        val vm = filledViewModel()
        vm.onNotesChanged("   ")

        vm.onCreateClicked()
        assertEquals(GreetingCardStatus.Generating, vm.uiState.value.status)
        advanceUntilIdle()

        assertEquals(GreetingCardStatus.Done(uri), vm.uiState.value.status)
        assertEquals(
            GreetingCardRequestDto(
                category = GreetingCategory.BIRTHDAY,
                character = "kotek",
                text = "Sto lat!",
                notes = null,
                language = "pl"
            ),
            request.captured
        )
    }

    @Test
    fun create_englishPhone_asksForEnglishCard() = runTest(dispatcher) {
        Locale.setDefault(Locale.ENGLISH)
        val request = slot<GreetingCardRequestDto>()
        coEvery { repository.createCard(capture(request)) } returns Result.success(mockk())
        val vm = filledViewModel()

        vm.onCreateClicked()
        advanceUntilIdle()

        assertEquals("en", request.captured.language)
    }

    @Test
    fun create_whileGenerating_isIgnored() = runTest(dispatcher) {
        coEvery { repository.createCard(any()) } returns Result.success(mockk())
        val vm = filledViewModel()

        vm.onCreateClicked()
        vm.onCreateClicked()
        advanceUntilIdle()

        coVerify(exactly = 1) { repository.createCard(any()) }
    }

    @Test
    fun create_dailyLimit_mapsToLimitError() = runTest(dispatcher) {
        failWith(429)
        val vm = filledViewModel()

        vm.onCreateClicked()
        advanceUntilIdle()

        assertEquals(GreetingCardStatus.Failed(GreetingCardError.LIMIT_REACHED), vm.uiState.value.status)
    }

    @Test
    fun create_refusedByModel_mapsToInvalidDataError() = runTest(dispatcher) {
        failWith(422)
        val vm = filledViewModel()

        vm.onCreateClicked()
        advanceUntilIdle()

        assertEquals(GreetingCardStatus.Failed(GreetingCardError.INVALID_DATA), vm.uiState.value.status)
    }

    @Test
    fun create_serverError_mapsToServerError() = runTest(dispatcher) {
        failWith(500)
        val vm = filledViewModel()

        vm.onCreateClicked()
        advanceUntilIdle()

        assertEquals(GreetingCardStatus.Failed(GreetingCardError.SERVER), vm.uiState.value.status)
    }

    @Test
    fun create_noConnection_mapsToUnknownError() = runTest(dispatcher) {
        failWith(null)
        val vm = filledViewModel()

        vm.onCreateClicked()
        advanceUntilIdle()

        assertEquals(GreetingCardStatus.Failed(GreetingCardError.UNKNOWN), vm.uiState.value.status)
    }

    @Test
    fun create_unexpectedException_mapsToUnknownError() = runTest(dispatcher) {
        coEvery { repository.createCard(any()) } returns Result.failure(IllegalStateException())
        val vm = filledViewModel()

        vm.onCreateClicked()
        advanceUntilIdle()

        assertEquals(GreetingCardStatus.Failed(GreetingCardError.UNKNOWN), vm.uiState.value.status)
    }

    @Test
    fun errorDismissed_returnsToFormKeepingInput() = runTest(dispatcher) {
        failWith(500)
        val vm = filledViewModel()
        vm.onCreateClicked()
        advanceUntilIdle()

        vm.onErrorDismissed()

        assertEquals(GreetingCardStatus.Editing, vm.uiState.value.status)
        assertEquals("  kotek ", vm.uiState.value.character)
    }

    @Test
    fun pickerStateAndSendResult_areReflectedInUiState() = runTest(dispatcher) {
        val vm = GreetingCardViewModel(repository, delegate)
        advanceUntilIdle()

        pickerState.value = ContactPickerState(isLoading = false)
        sendResult.value = MediaSendResult.Sent(2)
        advanceUntilIdle()

        assertEquals(ContactPickerState(isLoading = false), vm.uiState.value.contactPicker)
        assertEquals(MediaSendResult.Sent(2), vm.uiState.value.sendResult)
    }

    @Test
    fun sendToContacts_beforeCardIsReady_doesNothing() {
        val vm = GreetingCardViewModel(repository, delegate)

        vm.onSendToContactsClicked()

        verify(exactly = 0) { delegate.sendMms(any(), any()) }
    }

    @Test
    fun sendToContacts_sendsTheGeneratedCard() = runTest(dispatcher) {
        val uri = mockk<Uri>()
        coEvery { repository.createCard(any()) } returns Result.success(uri)
        val vm = filledViewModel()
        vm.onCreateClicked()
        advanceUntilIdle()

        vm.onSendToContactsClicked()

        verify(exactly = 1) { delegate.sendMms(any(), uri) }
    }

    @Test
    fun pickerActions_areForwardedToDelegate() {
        val vm = GreetingCardViewModel(repository, delegate)

        vm.onSendToFriendClicked()
        vm.loadContacts()
        vm.onContactToggled("500100200")
        vm.onContactPickerDismissed()
        vm.onSendResultDismissed()

        verify(exactly = 1) { delegate.openPicker(any()) }
        verify(exactly = 1) { delegate.loadContacts(any()) }
        verify(exactly = 1) { delegate.toggleContact("500100200") }
        verify(exactly = 1) { delegate.dismissPicker() }
        verify(exactly = 1) { delegate.dismissSendResult() }
    }
}
