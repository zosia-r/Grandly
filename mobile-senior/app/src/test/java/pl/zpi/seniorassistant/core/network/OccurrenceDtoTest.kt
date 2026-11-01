package pl.zpi.seniorassistant.core.network

import com.google.gson.Gson
import com.google.gson.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OccurrenceDtoTest {

    private val gson = Gson()

    private val categoryJson = """
        {
            "id": "c1",
            "code": "DOCTOR",
            "requires_confirmation": false,
            "grace_minutes": null,
            "notify_caregiver_on_miss": false,
            "all_day": false,
            "show_in_calendar": true,
            "notify_minutes_before": [1440, 60]
        }
    """.trimIndent()

    @Test
    fun categoryDto_parsesBackendJson() {
        val category = gson.fromJson(categoryJson, CategoryDto::class.java)

        assertEquals("c1", category.id)
        assertEquals("DOCTOR", category.code)
        assertFalse(category.requiresConfirmation)
        assertNull(category.graceMinutes)
        assertFalse(category.notifyCaregiverOnMiss)
        assertFalse(category.allDay)
        assertTrue(category.showInCalendar)
        assertEquals(listOf(1440, 60), category.notifyMinutesBefore)
    }

    @Test
    fun categoryDto_parsesGraceMinutesAndEmptyNotifyList() {
        val json = """
            {
                "id": "c2", "code": "MEDICATION",
                "requires_confirmation": true, "grace_minutes": 30,
                "notify_caregiver_on_miss": true, "all_day": false,
                "show_in_calendar": false, "notify_minutes_before": []
            }
        """.trimIndent()

        val category = gson.fromJson(json, CategoryDto::class.java)

        assertTrue(category.requiresConfirmation)
        assertEquals(30, category.graceMinutes)
        assertTrue(category.notifyCaregiverOnMiss)
        assertFalse(category.showInCalendar)
        assertTrue(category.notifyMinutesBefore.isEmpty())
    }

    @Test
    fun occurrenceDto_parsesCalculatedOccurrenceWithNullId() {
        val json = """
            {
                "id": null,
                "reminder_id": "r1",
                "original_scheduled_at": "2026-11-02T07:00:00Z",
                "scheduled_at": "2026-11-02T07:00:00Z",
                "status": "PENDING",
                "completed_at": null,
                "title": "Wizyta u kardiologa",
                "description": null,
                "category": $categoryJson
            }
        """.trimIndent()

        val occurrence = gson.fromJson(json, OccurrenceDto::class.java)

        assertNull(occurrence.id)
        assertEquals("r1", occurrence.reminderId)
        assertEquals("2026-11-02T07:00:00Z", occurrence.originalScheduledAt)
        assertEquals("2026-11-02T07:00:00Z", occurrence.scheduledAt)
        assertEquals("PENDING", occurrence.status)
        assertNull(occurrence.completedAt)
        assertEquals("Wizyta u kardiologa", occurrence.title)
        assertNull(occurrence.description)
        assertEquals("DOCTOR", occurrence.category.code)
    }

    @Test
    fun occurrenceDto_parsesStoredMovedAndCompletedOccurrence() {
        val json = """
            {
                "id": "o1",
                "reminder_id": "r1",
                "original_scheduled_at": "2026-11-02T07:00:00Z",
                "scheduled_at": "2026-11-02T09:30:00+01:00",
                "status": "DONE",
                "completed_at": "2026-11-02T08:31:12Z",
                "title": "Tabletka",
                "description": "Po jedzeniu",
                "category": $categoryJson
            }
        """.trimIndent()

        val occurrence = gson.fromJson(json, OccurrenceDto::class.java)

        assertEquals("o1", occurrence.id)
        assertEquals("2026-11-02T09:30:00+01:00", occurrence.scheduledAt)
        assertEquals("DONE", occurrence.status)
        assertEquals("2026-11-02T08:31:12Z", occurrence.completedAt)
        assertEquals("Po jedzeniu", occurrence.description)
    }

    @Test
    fun occurrenceDto_ignoresUnknownFields() {
        val json = """
            {
                "id": null, "reminder_id": "r1",
                "original_scheduled_at": "2026-11-02T07:00:00Z",
                "scheduled_at": "2026-11-02T07:00:00Z",
                "status": "PENDING", "completed_at": null,
                "title": "T", "description": null,
                "something_new": 123,
                "category": $categoryJson
            }
        """.trimIndent()

        val occurrence = gson.fromJson(json, OccurrenceDto::class.java)

        assertEquals("T", occurrence.title)
    }

    @Test
    fun completeOccurrenceRequestDto_usesBackendFieldNames() {
        val request = CompleteOccurrenceRequestDto(
            originalScheduledAt = "2026-11-02T07:00:00Z",
            completedAt = "2026-11-02T08:31:12Z"
        )

        val json = gson.fromJson(gson.toJson(request), JsonObject::class.java)

        assertEquals("2026-11-02T07:00:00Z", json.get("original_scheduled_at").asString)
        assertEquals("2026-11-02T08:31:12Z", json.get("completed_at").asString)
    }

    @Test
    fun completeOccurrenceRequestDto_withoutCompletedAt_omitsTheField() {
        val request = CompleteOccurrenceRequestDto(originalScheduledAt = "2026-11-02T07:00:00Z")

        val json = gson.fromJson(gson.toJson(request), JsonObject::class.java)

        assertTrue(json.has("original_scheduled_at"))
        assertFalse(json.has("completed_at"))
    }
}
