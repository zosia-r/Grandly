package pl.zpi.seniorassistant.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoTest {

    private val photo = Photo(id = 7L, uri = "content://media/external/images/media/7", dateTaken = 1_700_000_000_000L)

    @Test
    fun constructor_exposesAllFields() {
        assertEquals(7L, photo.id)
        assertEquals("content://media/external/images/media/7", photo.uri)
        assertEquals(1_700_000_000_000L, photo.dateTaken)
    }

    @Test
    fun equality_isBasedOnAllFields() {
        assertEquals(photo, Photo(7L, "content://media/external/images/media/7", 1_700_000_000_000L))
        assertEquals(photo.hashCode(), Photo(7L, "content://media/external/images/media/7", 1_700_000_000_000L).hashCode())
        assertNotEquals(photo, photo.copy(id = 8L))
        assertNotEquals(photo, photo.copy(uri = "content://other"))
        assertNotEquals(photo, photo.copy(dateTaken = 1L))
    }

    @Test
    fun copy_changesOnlyRequestedField() {
        val copy = photo.copy(dateTaken = 5L)

        assertEquals(photo.id, copy.id)
        assertEquals(photo.uri, copy.uri)
        assertEquals(5L, copy.dateTaken)
    }

    @Test
    fun toString_containsFieldValues() {
        val text = photo.toString()

        assertTrue(text.contains("id=7"))
        assertTrue(text.contains("content://media/external/images/media/7"))
        assertTrue(text.contains("dateTaken=1700000000000"))
    }

    @Test
    fun destructuring_returnsFieldsInDeclarationOrder() {
        val (id, uri, dateTaken) = photo

        assertEquals(7L, id)
        assertEquals("content://media/external/images/media/7", uri)
        assertEquals(1_700_000_000_000L, dateTaken)
    }
}
