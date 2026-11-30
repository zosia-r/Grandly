package pl.zpi.seniorassistant.feature.start

import androidx.lifecycle.SavedStateHandle
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import pl.zpi.seniorassistant.data.model.SmsMessage
import pl.zpi.seniorassistant.data.repository.ContactsRepository
import pl.zpi.seniorassistant.data.repository.MmsRepository
import pl.zpi.seniorassistant.data.repository.SmsRepository

@OptIn(ExperimentalCoroutinesApi::class)
class CallViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val contactsRepository = mockk<ContactsRepository>()
    private val smsRepository = mockk<SmsRepository>()

    private val mmsRepository = mockk<MmsRepository>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = CallViewModel(contactsRepository, smsRepository, mmsRepository)

    @Test
    fun initialState_isEmpty() {
        val vm = viewModel()
        assertTrue(vm.contacts.value.isEmpty())
        assertTrue(vm.messages.value.isEmpty())
        assertFalse(vm.isLoading.value)
    }

    @Test
    fun fetchContacts_publishesContactsFromRepository() = runTest(dispatcher) {
        val list = listOf(contact(1, "Anna Nowak", favorite = true), contact(2, "Jan"))
        coEvery { contactsRepository.getContacts() } returns list
        val vm = viewModel()

        vm.fetchContacts()
        advanceUntilIdle()

        assertEquals(list, vm.contacts.value)
        coVerify(exactly = 1) { contactsRepository.getContacts() }
    }

    @Test
    fun contacts_areLoadingUntilFirstFetchFinishes() = runTest(dispatcher) {
        val answer = CompletableDeferred<List<pl.zpi.seniorassistant.data.model.SeniorContact>>()
        coEvery { contactsRepository.getContacts() } coAnswers { answer.await() }
        val vm = viewModel()
        assertTrue(vm.isContactsLoading.value)

        vm.fetchContacts()
        advanceUntilIdle()
        assertTrue(vm.isContactsLoading.value)

        answer.complete(emptyList())
        advanceUntilIdle()
        assertFalse(vm.isContactsLoading.value)
    }

    @Test
    fun contactsUnavailable_stopsLoadingWithoutFetching() {
        val vm = viewModel()

        vm.onContactsUnavailable()

        assertFalse(vm.isContactsLoading.value)
        coVerify(exactly = 0) { contactsRepository.getContacts() }
    }

    @Test
    fun loadMessages_togglesLoadingAndPublishesMessages() = runTest(dispatcher) {
        val gate = CompletableDeferred<List<SmsMessage>>()
        val msgs = listOf(SmsMessage(1, "hej", 10L, false))
        coEvery { smsRepository.getMessagesForNumber("123") } coAnswers { gate.await() }
        val vm = viewModel()

        vm.loadMessages("123")
        runCurrent()
        assertTrue(vm.isLoading.value)
        assertTrue(vm.messages.value.isEmpty())

        gate.complete(msgs)
        advanceUntilIdle()

        assertFalse(vm.isLoading.value)
        assertEquals(msgs, vm.messages.value)
    }

    @Test
    fun loadMessages_clearsPreviousMessagesWhileLoading() = runTest(dispatcher) {
        val gate = CompletableDeferred<List<SmsMessage>>()
        coEvery { smsRepository.getMessagesForNumber("1") } returns listOf(SmsMessage(1, "a", 1L, true))
        coEvery { smsRepository.getMessagesForNumber("2") } coAnswers { gate.await() }
        val vm = viewModel()

        vm.loadMessages("1")
        advanceUntilIdle()
        assertEquals(1, vm.messages.value.size)

        vm.loadMessages("2")
        runCurrent()
        assertTrue(vm.messages.value.isEmpty())
        gate.complete(emptyList())
        advanceUntilIdle()
        assertFalse(vm.isLoading.value)
    }

    @Test
    fun addOptimisticSentMessage_appendsMessageFromMe() {
        val vm = viewModel()
        val before = System.currentTimeMillis()

        vm.addOptimisticSentMessage("pierwsza")
        vm.addOptimisticSentMessage("druga")

        val messages = vm.messages.value
        assertEquals(listOf("pierwsza", "druga"), messages.map { it.body })
        assertTrue(messages.all { it.isFromMe })
        assertTrue(messages.all { it.timestamp >= before })
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class CallConfirmationViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val contactsRepository = mockk<ContactsRepository>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun missingContactId_doesNotQueryRepository() = runTest(dispatcher) {
        val vm = CallConfirmationViewModel(SavedStateHandle(), contactsRepository)
        advanceUntilIdle()

        assertNull(vm.photoUri.value)
        coVerify(exactly = 0) { contactsRepository.getPhotoUri(any()) }
    }

    @Test
    fun zeroContactId_doesNotQueryRepository() = runTest(dispatcher) {
        val vm = CallConfirmationViewModel(SavedStateHandle(mapOf("contactId" to 0L)), contactsRepository)
        advanceUntilIdle()

        assertNull(vm.photoUri.value)
        coVerify(exactly = 0) { contactsRepository.getPhotoUri(any()) }
    }

    @Test
    fun validContactId_loadsPhotoUri() = runTest(dispatcher) {
        coEvery { contactsRepository.getPhotoUri(7L) } returns "content://photo/7"
        val vm = CallConfirmationViewModel(SavedStateHandle(mapOf("contactId" to 7L)), contactsRepository)
        advanceUntilIdle()

        assertEquals("content://photo/7", vm.photoUri.value)
    }

    @Test
    fun validContactId_withoutPhoto_keepsNull() = runTest(dispatcher) {
        coEvery { contactsRepository.getPhotoUri(8L) } returns null
        val vm = CallConfirmationViewModel(SavedStateHandle(mapOf("contactId" to 8L)), contactsRepository)
        advanceUntilIdle()

        assertNull(vm.photoUri.value)
        coVerify(exactly = 1) { contactsRepository.getPhotoUri(8L) }
    }
}
