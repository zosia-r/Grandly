package pl.zpi.seniorassistant.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DataModelsTest {

    @Test
    fun seniorContact_initials_twoNames() {
        val contact = SeniorContact(
            id = 1L,
            name = "Jan Kowalski",
            number = "500100200",
            isFavorite = true
        )

        assertEquals("JK", contact.initials)
        assertEquals(1L, contact.id)
        assertEquals("Jan Kowalski", contact.name)
        assertEquals("500100200", contact.number)
        assertTrue(contact.isFavorite)
        assertNull(contact.photoUri)
    }

    @Test
    fun seniorContact_initials_singleName() {
        val contact = SeniorContact(
            id = 2L,
            name = "Anna",
            number = "600700800",
            isFavorite = false
        )

        assertEquals("A", contact.initials)
    }

    @Test
    fun seniorContact_initials_threeNames() {
        val contact = SeniorContact(
            id = 3L,
            name = "Jan Maria Kowalski",
            number = "700800900",
            isFavorite = false
        )

        assertEquals("JM", contact.initials)
    }

    @Test
    fun seniorContact_initials_lowercaseAndExtraSpaces() {
        val contact = SeniorContact(
            id = 4L,
            name = "  pAweL   noWaK  ",
            number = "800900100",
            isFavorite = true,
            photoUri = "content://photo/4"
        )

        assertEquals("PN", contact.initials)
        assertEquals("content://photo/4", contact.photoUri)
    }

    @Test
    fun smsMessage_properties() {
        val message = SmsMessage(
            id = 100L,
            body = "Cześć, co słychać?",
            timestamp = 1700000000000L,
            isFromMe = true
        )

        assertEquals(100L, message.id)
        assertEquals("Cześć, co słychać?", message.body)
        assertEquals(1700000000000L, message.timestamp)
        assertTrue(message.isFromMe)
    }

    @Test
    fun smsMessage_incomingMessage() {
        val message = SmsMessage(
            id = 101L,
            body = "Wszystko w porządku",
            timestamp = 1700000005000L,
            isFromMe = false
        )

        assertFalse(message.isFromMe)
    }
}
