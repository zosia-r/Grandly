package pl.zpi.seniorassistant.data.repository

import android.content.ContentResolver
import android.content.Context
import android.database.MatrixCursor
import android.provider.ContactsContract
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class ContactsRepositoryTest {

    private lateinit var mockContext: Context
    private lateinit var mockResolver: ContentResolver
    private lateinit var repository: ContactsRepository

    @Before
    fun setUp() {
        mockContext = mockk(relaxed = true)
        mockResolver = mockk(relaxed = true)
        every { mockContext.contentResolver } returns mockResolver
        repository = ContactsRepository(mockContext)
    }

    @Test
    fun getPhotoUri_invalidOrZeroContactId_returnsNullImmediately() = runTest {
        assertNull(repository.getPhotoUri(0L))
        assertNull(repository.getPhotoUri(-5L))
    }

    @Test
    fun getPhotoUri_validContactId_returnsUriFromCursor() = runTest {
        val cursor = MatrixCursor(arrayOf(ContactsContract.Contacts.PHOTO_URI))
        cursor.addRow(arrayOf("content://com.android.contacts/photos/10"))

        every {
            mockResolver.query(any(), arrayOf(ContactsContract.Contacts.PHOTO_URI), null, null, null)
        } returns cursor

        val photoUri = repository.getPhotoUri(10L)

        assertEquals("content://com.android.contacts/photos/10", photoUri)
    }

    @Test
    fun getPhotoUri_emptyCursorOrException_returnsNull() = runTest {
        val emptyCursor = MatrixCursor(arrayOf(ContactsContract.Contacts.PHOTO_URI))
        every {
            mockResolver.query(any(), any(), any(), any(), any())
        } returns emptyCursor

        assertNull(repository.getPhotoUri(10L))

        every {
            mockResolver.query(any(), any(), any(), any(), any())
        } throws IllegalStateException("Query error")

        assertNull(repository.getPhotoUri(10L))
    }

    @Test
    fun getContacts_returnsFilteredSortedAndDistinctContacts() = runTest {
        val cursor = MatrixCursor(
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.STARRED,
                ContactsContract.CommonDataKinds.Phone.PHOTO_URI
            )
        )

        cursor.addRow(arrayOf<Any?>(1L, "Jan Kowalski", "500100200", 0, null))
        cursor.addRow(arrayOf<Any?>(2L, "Anna Nowak", "600700800", 1, "content://photo/2"))
        cursor.addRow(arrayOf<Any?>(3L, "+48123456789", "+48123456789", 0, null))
        cursor.addRow(arrayOf<Any?>(4L, "500000000", "500000000", 0, null))
        cursor.addRow(arrayOf<Any?>(5L, "Jan Kowalski", "500100200", 0, null))

        every {
            mockResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                any(),
                null,
                null,
                null
            )
        } returns cursor

        val contacts = repository.getContacts()

        assertEquals(2, contacts.size)

        assertEquals("Anna Nowak", contacts[0].name)
        assertEquals("600700800", contacts[0].number)
        assertTrue(contacts[0].isFavorite)
        assertEquals("content://photo/2", contacts[0].photoUri)

        assertEquals("Jan Kowalski", contacts[1].name)
        assertEquals("500100200", contacts[1].number)
    }

    @Test
    fun getContacts_exceptionOrNullCursor_returnsEmptyList() = runTest {
        every { mockResolver.query(any(), any(), any(), any(), any()) } returns null

        assertTrue(repository.getContacts().isEmpty())

        every { mockResolver.query(any(), any(), any(), any(), any()) } throws RuntimeException("DB error")

        assertTrue(repository.getContacts().isEmpty())
    }
}
