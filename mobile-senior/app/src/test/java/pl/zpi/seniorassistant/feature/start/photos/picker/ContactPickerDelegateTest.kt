package pl.zpi.seniorassistant.feature.start.photos.picker

import android.net.Uri
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zpi.seniorassistant.data.model.SeniorContact
import pl.zpi.seniorassistant.data.repository.ContactsRepository
import pl.zpi.seniorassistant.data.repository.MmsRepository

@OptIn(ExperimentalCoroutinesApi::class)
class ContactPickerDelegateTest {

    private val contactsRepository = mockk<ContactsRepository>()
    private val mmsRepository = mockk<MmsRepository>()
    private val delegate = ContactPickerDelegate(contactsRepository, mmsRepository)
    private val image = mockk<Uri>()

    private val anna = SeniorContact(1, "Anna", "500100200", isFavorite = false)
    private val jan = SeniorContact(2, "Jan", "600700800", isFavorite = false)

    @Test
    fun openPicker_showsLoadingThenContacts() = runTest {
        coEvery { contactsRepository.getContacts() } returns listOf(anna, jan)

        delegate.openPicker(this)
        assertTrue(delegate.state.value!!.isLoading)
        advanceUntilIdle()

        val state = delegate.state.value!!
        assertFalse(state.isLoading)
        assertEquals(listOf(anna, jan), state.contacts)
    }

    @Test
    fun loadContacts_withClosedPicker_doesNotOpenIt() = runTest {
        coEvery { contactsRepository.getContacts() } returns listOf(anna)

        delegate.loadContacts(this)
        advanceUntilIdle()

        assertNull(delegate.state.value)
    }

    @Test
    fun toggleContact_selectsAndDeselects() = runTest {
        coEvery { contactsRepository.getContacts() } returns listOf(anna, jan)
        delegate.openPicker(this)
        advanceUntilIdle()

        delegate.toggleContact(anna.number)
        delegate.toggleContact(jan.number)
        assertEquals(setOf(anna.number, jan.number), delegate.state.value!!.selectedNumbers)

        delegate.toggleContact(anna.number)
        assertEquals(setOf(jan.number), delegate.state.value!!.selectedNumbers)
    }

    @Test
    fun toggleContact_withClosedPicker_isIgnored() {
        delegate.toggleContact(anna.number)

        assertNull(delegate.state.value)
    }

    @Test
    fun dismissPicker_closesIt() = runTest {
        coEvery { contactsRepository.getContacts() } returns emptyList()
        delegate.openPicker(this)
        advanceUntilIdle()

        delegate.dismissPicker()

        assertNull(delegate.state.value)
    }

    @Test
    fun sendMms_withoutSelection_doesNothing() = runTest {
        coEvery { contactsRepository.getContacts() } returns listOf(anna)
        delegate.openPicker(this)
        advanceUntilIdle()

        delegate.sendMms(this, image)
        advanceUntilIdle()

        coVerify(exactly = 0) { mmsRepository.sendMms(any(), any(), any()) }
    }

    @Test
    fun sendMms_success_closesPickerAndReportsCount() = runTest {
        coEvery { contactsRepository.getContacts() } returns listOf(anna, jan)
        coEvery { mmsRepository.sendMms(any(), any(), any()) } returns 2
        delegate.openPicker(this)
        advanceUntilIdle()
        delegate.toggleContact(anna.number)
        delegate.toggleContact(jan.number)

        delegate.sendMms(this, image)
        assertTrue(delegate.state.value!!.isSending)
        advanceUntilIdle()

        coVerify(exactly = 1) {
            mmsRepository.sendMms(match { it.toSet() == setOf(anna.number, jan.number) }, listOf(image), "")
        }
        assertNull(delegate.state.value)
        assertEquals(MediaSendResult.Sent(2), delegate.sendResult.value)
    }

    @Test
    fun sendMms_failure_keepsPickerOpenForRetry() = runTest {
        coEvery { contactsRepository.getContacts() } returns listOf(anna)
        coEvery { mmsRepository.sendMms(any(), any(), any()) } returns 0
        delegate.openPicker(this)
        advanceUntilIdle()
        delegate.toggleContact(anna.number)

        delegate.sendMms(this, image)
        advanceUntilIdle()

        val state = delegate.state.value!!
        assertFalse(state.isSending)
        assertEquals(setOf(anna.number), state.selectedNumbers)
        assertEquals(MediaSendResult.Failed, delegate.sendResult.value)
    }

    @Test
    fun sendMms_whileSending_isIgnored() = runTest {
        val answer = CompletableDeferred<Int>()
        coEvery { contactsRepository.getContacts() } returns listOf(anna)
        coEvery { mmsRepository.sendMms(any(), any(), any()) } coAnswers { answer.await() }
        delegate.openPicker(this)
        advanceUntilIdle()
        delegate.toggleContact(anna.number)

        delegate.sendMms(this, image)
        advanceUntilIdle()
        delegate.sendMms(this, image)
        answer.complete(1)
        advanceUntilIdle()

        coVerify(exactly = 1) { mmsRepository.sendMms(any(), any(), any()) }
    }

    @Test
    fun dismissSendResult_clearsIt() = runTest {
        coEvery { contactsRepository.getContacts() } returns listOf(anna)
        coEvery { mmsRepository.sendMms(any(), any(), any()) } returns 0
        delegate.openPicker(this)
        advanceUntilIdle()
        delegate.toggleContact(anna.number)
        delegate.sendMms(this, image)
        advanceUntilIdle()

        delegate.dismissSendResult()

        assertNull(delegate.sendResult.value)
    }
}
