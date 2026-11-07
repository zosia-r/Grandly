package pl.zpi.seniorassistant.data.repository

import android.content.ContentResolver
import android.content.Context
import android.database.MatrixCursor
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class PhotosRepositoryTest {

    private lateinit var context: Context
    private lateinit var resolver: ContentResolver
    private lateinit var repository: PhotosRepository

    private val columns = arrayOf(
        MediaStore.Images.Media._ID,
        MediaStore.Images.Media.DATE_TAKEN,
        MediaStore.Images.Media.DATE_ADDED
    )

    @Before
    fun setUp() {
        context = mockk(relaxed = true)
        resolver = mockk(relaxed = true)
        every { context.contentResolver } returns resolver
        repository = PhotosRepository(context)
    }

    private fun cursorOf(vararg rows: Array<Any?>): MatrixCursor =
        MatrixCursor(columns).also { cursor -> rows.forEach { cursor.addRow(it) } }

    private fun givenCursor(cursor: MatrixCursor?) {
        every { resolver.query(any(), any(), any(), any(), any()) } returns cursor
    }

    @Test
    fun getPhotos_sortsFromNewestToOldest() = runTest {
        givenCursor(
            cursorOf(
                arrayOf(1L, 1_000L, 1L),
                arrayOf(2L, 3_000L, 3L),
                arrayOf(3L, 2_000L, 2L)
            )
        )

        val photos = repository.getPhotos()

        assertEquals(listOf(2L, 3L, 1L), photos.map { it.id })
        assertEquals(listOf(3_000L, 2_000L, 1_000L), photos.map { it.dateTaken })
    }

    @Test
    fun getPhotos_usesDateTakenInMillisecondsWhenPresent() = runTest {
        givenCursor(cursorOf(arrayOf(1L, 1_700_000_000_000L, 1_600_000_000L)))

        val photo = repository.getPhotos().single()

        assertEquals(1_700_000_000_000L, photo.dateTaken)
    }

    @Test
    fun getPhotos_dateTakenZero_fallsBackToDateAddedConvertedToMilliseconds() = runTest {
        givenCursor(cursorOf(arrayOf(1L, 0L, 1_600_000_000L)))

        val photo = repository.getPhotos().single()

        assertEquals(1_600_000_000_000L, photo.dateTaken)
    }

    @Test
    fun getPhotos_dateTakenNull_fallsBackToDateAdded() = runTest {
        givenCursor(cursorOf(arrayOf(1L, null, 2_000L)))

        val photo = repository.getPhotos().single()

        assertEquals(2_000_000L, photo.dateTaken)
    }

    @Test
    fun getPhotos_negativeDateTaken_fallsBackToDateAdded() = runTest {
        givenCursor(cursorOf(arrayOf(1L, -5L, 3L)))

        val photo = repository.getPhotos().single()

        assertEquals(3_000L, photo.dateTaken)
    }

    @Test
    fun getPhotos_photoWithoutDateTaken_isSortedByDateAddedAmongOthers() = runTest {
        givenCursor(
            cursorOf(
                arrayOf(1L, 5_000_000L, 5_000L),
                arrayOf(2L, 0L, 10_000L),
                arrayOf(3L, 1_000_000L, 1_000L)
            )
        )

        val ids = repository.getPhotos().map { it.id }

        assertEquals(listOf(2L, 1L, 3L), ids)
    }

    @Test
    fun getPhotos_buildsContentUriFromBaseUriAndId() = runTest {
        givenCursor(cursorOf(arrayOf(42L, 1L, 1L)))

        val photo = repository.getPhotos().single()

        assertEquals("content://media/external/images/media/42", photo.uri)
        assertEquals(42L, photo.id)
    }

    @Test
    fun getPhotos_nullCursor_returnsEmptyList() = runTest {
        givenCursor(null)

        assertTrue(repository.getPhotos().isEmpty())
    }

    @Test
    fun getPhotos_emptyCursor_returnsEmptyListAndClosesCursor() = runTest {
        val cursor = cursorOf()
        givenCursor(cursor)

        assertTrue(repository.getPhotos().isEmpty())
        assertTrue(cursor.isClosed)
    }

    @Test
    fun getPhotos_closesCursorAfterReading() = runTest {
        val cursor = cursorOf(arrayOf(1L, 1L, 1L), arrayOf(2L, 2L, 2L))
        givenCursor(cursor)

        repository.getPhotos()

        assertTrue(cursor.isClosed)
    }

    @Test
    fun getPhotos_handlesLargeLibraries() = runTest {
        val rows = Array(1_000) { arrayOf<Any?>(it + 1L, (it + 1) * 1_000L, 1L) }
        givenCursor(cursorOf(*rows))

        val photos = repository.getPhotos()

        assertEquals(1_000, photos.size)
        assertEquals(1_000L, photos.first().id)
        assertEquals(1L, photos.last().id)
    }

    @Test
    fun getPhotos_queriesImagesWithIdTakenAndAddedColumnsWithoutFilter() = runTest {
        givenCursor(cursorOf())

        repository.getPhotos()

        verify(exactly = 1) {
            resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                columns,
                null,
                null,
                null
            )
        }
    }

    @Test
    fun getPhotos_missingColumn_throwsAndStillClosesCursor() = runTest {
        val cursor = MatrixCursor(arrayOf(MediaStore.Images.Media._ID))
        cursor.addRow(arrayOf<Any?>(1L))
        givenCursor(cursor)

        try {
            repository.getPhotos()
            fail("Expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            assertFalse(expected.message.isNullOrBlank())
        }

        assertTrue(cursor.isClosed)
    }

    @Test
    fun getPhoto_queriesByIdAndReturnsThePhoto() = runTest {
        givenCursor(cursorOf(arrayOf(42L, 5_000L, 5L)))

        val photo = repository.getPhoto(42L)

        assertEquals(42L, photo?.id)
        assertEquals("content://media/external/images/media/42", photo?.uri)
        assertEquals(5_000L, photo?.dateTaken)
        verify(exactly = 1) {
            resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                columns,
                "${MediaStore.Images.Media._ID} = ?",
                arrayOf("42"),
                null
            )
        }
    }

    @Test
    fun getPhoto_noMatch_returnsNull() = runTest {
        givenCursor(cursorOf())

        assertEquals(null, repository.getPhoto(7L))
    }

    @Test
    fun observePhotos_emitsTheLibraryAndWatchesTheImagesUri() = runTest {
        givenCursor(cursorOf(arrayOf(1L, 1_000L, 1L), arrayOf(2L, 2_000L, 2L)))

        val photos = repository.observePhotos().first()

        assertEquals(listOf(2L, 1L), photos.map { it.id })
        verify(exactly = 1) {
            resolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, any())
        }
    }

    @Test
    fun observePhoto_emitsTheMatchingPhoto() = runTest {
        givenCursor(cursorOf(arrayOf(42L, 5_000L, 5L)))

        val photo = repository.observePhoto(42L).first()

        assertEquals(42L, photo?.id)
    }

    @Test
    fun getPhotos_securityException_propagatesToCaller() = runTest {
        every { resolver.query(any(), any(), any(), any(), any()) } throws SecurityException("no permission")

        try {
            repository.getPhotos()
            fail("Expected SecurityException")
        } catch (expected: SecurityException) {
            assertEquals("no permission", expected.message)
        }
    }
}
