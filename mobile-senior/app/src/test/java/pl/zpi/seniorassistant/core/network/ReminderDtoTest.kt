package pl.zpi.seniorassistant.core.network

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderDtoTest {

    private val gson = Gson()

    @Test
    fun reminderDto_gsonSerializationAndDeserialization() {
        val jsonInput = """
            {
                "id": "uuid-1234",
                "title": "Aspiryna",
                "category": "MEDICATION",
                "time_label": "08:00",
                "date": "2025-05-10",
                "rrule": "FREQ=DAILY",
                "is_done": true
            }
        """.trimIndent()

        val deserialized = gson.fromJson(jsonInput, ReminderDto::class.java)
        assertEquals("uuid-1234", deserialized.id)
        assertEquals("Aspiryna", deserialized.title)
        assertEquals("MEDICATION", deserialized.category)
        assertEquals("08:00", deserialized.timeLabel)
        assertEquals("2025-05-10", deserialized.date)
        assertEquals("FREQ=DAILY", deserialized.rule)
        assertTrue(deserialized.isDone)

        val serializedJson = gson.toJson(deserialized)
        assertTrue(serializedJson.contains("uuid-1234"))
        assertTrue(serializedJson.contains("Aspiryna"))
    }

    @Test
    fun createReminderRequestDto_gsonSerialization() {
        val request = CreateReminderRequestDto(
            title = "Lekarz",
            category = "DOCTOR",
            timeLabel = "14:00",
            date = "2025-06-01",
            rule = null
        )

        val json = gson.toJson(request)
        assertTrue(json.contains("Lekarz"))
        assertTrue(json.contains("DOCTOR"))

        val deserialized = gson.fromJson(json, CreateReminderRequestDto::class.java)
        assertEquals("Lekarz", deserialized.title)
        assertNull(deserialized.rule)
    }

    @Test
    fun updateStatusRequestDto_gsonSerialization() {
        val request = UpdateStatusRequestDto(isDone = true)

        val json = gson.toJson(request)
        assertTrue(json.contains("true"))

        val deserialized = gson.fromJson(json, UpdateStatusRequestDto::class.java)
        assertTrue(deserialized.isDone)
    }
}
