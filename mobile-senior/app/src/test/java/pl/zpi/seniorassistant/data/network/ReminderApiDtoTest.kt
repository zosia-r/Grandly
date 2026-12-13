package pl.zpi.seniorassistant.data.network

import com.google.gson.Gson
import com.google.gson.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderApiDtoTest {

    private val gson = Gson()

    @Test
    fun reminderResponseDto_parsesBackendJson() {
        val json = """
            {
                "id": "r1",
                "senior_id": "s1",
                "category_id": "c1",
                "title": "Tabletka",
                "description": "Po jedzeniu",
                "starts_at_local": "2026-11-02T08:00:00",
                "rrule": "FREQ=DAILY",
                "is_active": true,
                "created_at": "2026-10-25T10:00:00Z",
                "updated_at": "2026-10-25T10:00:00Z"
            }
        """.trimIndent()

        val reminder = gson.fromJson(json, ReminderResponseDto::class.java)

        assertEquals("r1", reminder.id)
        assertEquals("s1", reminder.seniorId)
        assertEquals("c1", reminder.categoryId)
        assertEquals("Tabletka", reminder.title)
        assertEquals("Po jedzeniu", reminder.description)
        assertEquals("2026-11-02T08:00:00", reminder.startsAtLocal)
        assertEquals("FREQ=DAILY", reminder.rrule)
        assertTrue(reminder.isActive)
    }

    @Test
    fun reminderResponseDto_parsesOneTimeReminderWithoutDescription() {
        val json = """
            {
                "id": "r2", "senior_id": "s1", "category_id": "c1",
                "title": "Wizyta", "description": null,
                "starts_at_local": "2026-11-05T14:30:00",
                "rrule": null, "is_active": false
            }
        """.trimIndent()

        val reminder = gson.fromJson(json, ReminderResponseDto::class.java)

        assertNull(reminder.description)
        assertNull(reminder.rrule)
        assertFalse(reminder.isActive)
    }

    @Test
    fun createReminderBodyDto_usesBackendFieldNames() {
        val body = CreateReminderBodyDto(
            seniorId = "s1",
            categoryId = "c1",
            title = "Tabletka",
            description = "Po jedzeniu",
            startsAtLocal = "2026-11-02T08:00:00",
            rrule = "FREQ=DAILY"
        )

        val json = gson.fromJson(gson.toJson(body), JsonObject::class.java)

        assertEquals("s1", json.get("senior_id").asString)
        assertEquals("c1", json.get("category_id").asString)
        assertEquals("Tabletka", json.get("title").asString)
        assertEquals("Po jedzeniu", json.get("description").asString)
        assertEquals("2026-11-02T08:00:00", json.get("starts_at_local").asString)
        assertEquals("FREQ=DAILY", json.get("rrule").asString)
    }

    @Test
    fun createReminderBodyDto_oneTimeWithoutDescription_omitsOptionalFields() {
        val body = CreateReminderBodyDto(
            seniorId = "s1",
            categoryId = "c1",
            title = "Wizyta",
            startsAtLocal = "2026-11-05T14:30:00"
        )

        val json = gson.fromJson(gson.toJson(body), JsonObject::class.java)

        assertFalse(json.has("description"))
        assertFalse(json.has("rrule"))
        assertTrue(json.has("starts_at_local"))
    }

    @Test
    fun createReminderBodyDto_startsAtLocalHasNoTimezone() {
        val body = CreateReminderBodyDto(
            seniorId = "s1",
            categoryId = "c1",
            title = "T",
            startsAtLocal = "2026-11-02T08:00:00"
        )

        val startsAt = gson.fromJson(gson.toJson(body), JsonObject::class.java)
            .get("starts_at_local").asString

        assertFalse(startsAt.endsWith("Z"))
        assertFalse(startsAt.contains("+"))
    }
}
