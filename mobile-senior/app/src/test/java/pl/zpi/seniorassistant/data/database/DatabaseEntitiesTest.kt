package pl.zpi.seniorassistant.data.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabaseEntitiesTest {

    @Test
    fun reminderEntity_defaultValues() {
        val entity = ReminderEntity(
            title = "Aspiryna",
            categoryName = "MEDICATION",
            timeLabel = "08:00",
            date = "2025-05-10",
            rule = null
        )

        assertEquals(0L, entity.id)
        assertNull(entity.remoteId)
        assertEquals("Aspiryna", entity.title)
        assertEquals("MEDICATION", entity.categoryName)
        assertEquals("08:00", entity.timeLabel)
        assertEquals("2025-05-10", entity.date)
        assertNull(entity.rule)
        assertFalse(entity.isDone)
        assertFalse(entity.isSynced)
        assertFalse(entity.pendingDelete)
    }

    @Test
    fun reminderEntity_occurrenceFieldsDefaultToNoBackendData() {
        val entity = ReminderEntity(
            title = "Aspiryna",
            categoryName = "MEDICATION",
            timeLabel = "08:00",
            date = "2025-05-10"
        )

        assertNull(entity.originalScheduledAt)
        assertNull(entity.scheduledAt)
        assertNull(entity.description)
        assertNull(entity.localBatchId)
        assertNull(entity.completedAt)
        assertFalse(entity.allDay)
        assertNull(entity.graceMinutes)
        assertEquals("PENDING", entity.status)
    }

    @Test
    fun reminderEntity_graceMinutesIsKeptAndCopied() {
        val entity = ReminderEntity(
            title = "Tabletka",
            categoryName = "MEDICATION",
            timeLabel = "08:00",
            date = "2025-05-12",
            graceMinutes = 30
        )

        assertEquals(30, entity.graceMinutes)
        assertEquals(30, entity.copy(isSynced = true).graceMinutes)
        assertNull(entity.copy(graceMinutes = null).graceMinutes)
    }

    @Test
    fun reminderEntity_allDayIsKeptAndCopied() {
        val entity = ReminderEntity(
            title = "Urodziny",
            categoryName = "BIRTHDAY",
            timeLabel = "00:00",
            date = "2025-05-12",
            allDay = true
        )

        assertTrue(entity.allDay)
        assertTrue(entity.copy(isSynced = true).allDay)
    }

    @Test
    fun reminderEntity_completedAtIsKeptAndCopied() {
        val entity = ReminderEntity(
            title = "Tabletka",
            categoryName = "MEDICATION",
            timeLabel = "08:00",
            date = "2025-05-12",
            completedAt = "2025-05-12T06:05:00Z"
        )

        assertEquals("2025-05-12T06:05:00Z", entity.completedAt)
        assertEquals("2025-05-12T06:05:00Z", entity.copy(isSynced = true).completedAt)
    }

    @Test
    fun reminderEntity_localBatchIdIsKeptAndCopied() {
        val entity = ReminderEntity(
            title = "Tabletka",
            categoryName = "MEDICATION",
            timeLabel = "08:00",
            date = "2025-05-12",
            localBatchId = "batch-1"
        )

        assertEquals("batch-1", entity.localBatchId)
        assertEquals("batch-1", entity.copy(isSynced = true).localBatchId)
    }

    @Test
    fun reminderEntity_occurrenceFieldsAreKeptAndCopied() {
        val entity = ReminderEntity(
            remoteId = "r1",
            originalScheduledAt = "2026-11-02T07:00:00Z",
            scheduledAt = "2026-11-02T08:30:00Z",
            status = "DONE",
            description = "Po jedzeniu",
            title = "Tabletka",
            categoryName = "MEDICATION",
            timeLabel = "09:30",
            date = "2026-11-02"
        )

        assertEquals("2026-11-02T07:00:00Z", entity.originalScheduledAt)
        assertEquals("2026-11-02T08:30:00Z", entity.scheduledAt)
        assertEquals("DONE", entity.status)
        assertEquals("Po jedzeniu", entity.description)
        assertEquals("MISSED", entity.copy(status = "MISSED").status)
    }

    @Test
    fun reminderEntity_customValuesAndCopy() {
        val entity = ReminderEntity(
            id = 5L,
            remoteId = "uuid-1234",
            title = "Lekarz",
            categoryName = "DOCTOR",
            timeLabel = "10:00",
            date = "2025-06-01",
            rule = "FREQ=WEEKLY",
            isDone = true,
            isSynced = true,
            pendingDelete = false
        )

        assertEquals(5L, entity.id)
        assertEquals("uuid-1234", entity.remoteId)
        assertEquals("Lekarz", entity.title)
        assertEquals("DOCTOR", entity.categoryName)
        assertEquals("10:00", entity.timeLabel)
        assertEquals("2025-06-01", entity.date)
        assertEquals("FREQ=WEEKLY", entity.rule)
        assertTrue(entity.isDone)
        assertTrue(entity.isSynced)
        assertFalse(entity.pendingDelete)

        val updated = entity.copy(isDone = false, pendingDelete = true)
        assertFalse(updated.isDone)
        assertTrue(updated.pendingDelete)
        assertEquals(5L, updated.id)
    }

    @Test
    fun taskEntity_propertiesAndCopy() {
        val task = TaskEntity(
            id = 1,
            title = "Woda",
            timeLabel = "12:00",
            iconType = "WATER",
            isDone = false,
            date = "2025-05-10"
        )

        assertEquals(1, task.id)
        assertEquals("Woda", task.title)
        assertEquals("12:00", task.timeLabel)
        assertEquals("WATER", task.iconType)
        assertFalse(task.isDone)
        assertEquals("2025-05-10", task.date)

        val completed = task.copy(isDone = true)
        assertTrue(completed.isDone)
    }
}
