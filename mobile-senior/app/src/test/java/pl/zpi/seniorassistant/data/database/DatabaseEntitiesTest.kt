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
