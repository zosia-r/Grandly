package pl.zpi.seniorassistant.feature.reminders

import pl.zpi.seniorassistant.ui.components.ReminderCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zpi.seniorassistant.R

class ReminderModelsTest {

    @Test
    fun reminderCategory_fromName_matchesExactNameIgnoreCase() {
        assertEquals(ReminderCategory.MEDICATION, ReminderCategory.fromName("MEDICATION"))
        assertEquals(ReminderCategory.MEDICATION, ReminderCategory.fromName("medication"))
        assertEquals(ReminderCategory.MEASUREMENT, ReminderCategory.fromName("Measurement"))
        assertEquals(ReminderCategory.DOCTOR, ReminderCategory.fromName("DOCTOR"))
        assertEquals(ReminderCategory.BIRTHDAY, ReminderCategory.fromName("birthday"))
        assertEquals(ReminderCategory.EVENT, ReminderCategory.fromName("EVENT"))
        assertEquals(ReminderCategory.EVENT, ReminderCategory.fromName("event"))
        assertEquals(ReminderCategory.OTHER, ReminderCategory.fromName("OTHER"))
    }

    @Test
    fun reminderCategory_fromName_unknownOrBlank_returnsOther() {
        assertEquals(ReminderCategory.OTHER, ReminderCategory.fromName("UNKNOWN"))
        assertEquals(ReminderCategory.OTHER, ReminderCategory.fromName(""))
        assertEquals(ReminderCategory.OTHER, ReminderCategory.fromName("   "))
    }

    @Test
    fun reminderCategory_properties() {
        assertEquals(R.string.category_medication, ReminderCategory.MEDICATION.displayNameRes)
        assertEquals(R.string.category_measurement, ReminderCategory.MEASUREMENT.displayNameRes)
        assertEquals(R.string.category_doctor, ReminderCategory.DOCTOR.displayNameRes)
        assertEquals(R.string.category_birthday, ReminderCategory.BIRTHDAY.displayNameRes)
        assertEquals(R.string.category_event, ReminderCategory.EVENT.displayNameRes)
        assertEquals(R.string.category_other, ReminderCategory.OTHER.displayNameRes)
    }

    @Test
    fun recurrenceType_ruleValues() {
        assertNull(RecurrenceType.ONCE.ruleValue)
        assertEquals("FREQ=DAILY", RecurrenceType.DAILY.ruleValue)
        assertEquals("FREQ=WEEKLY", RecurrenceType.WEEKLY.ruleValue)

        assertEquals(R.string.recurrence_once, RecurrenceType.ONCE.displayNameRes)
        assertEquals(R.string.recurrence_daily, RecurrenceType.DAILY.displayNameRes)
        assertEquals(R.string.recurrence_weekly, RecurrenceType.WEEKLY.displayNameRes)
    }

    @Test
    fun reminderItem_dataClass() {
        val item = ReminderItem(
            id = 1L,
            title = "Leki",
            timeStr = "08:00",
            category = ReminderCategory.MEDICATION,
            isDone = false,
            isNext = true
        )

        assertEquals(1L, item.id)
        assertEquals("Leki", item.title)
        assertEquals("08:00", item.timeStr)
        assertEquals(ReminderCategory.MEDICATION, item.category)
        assertFalse(item.isDone)
        assertTrue(item.isNext)
    }

    @Test
    fun task_dataClass() {
        val task = Task(
            id = 10,
            title = "Woda",
            timeLabel = "10:00",
            icon = TaskIcon.WATER,
            isDone = true,
            isNext = false
        )

        assertEquals(10, task.id)
        assertEquals("Woda", task.title)
        assertEquals("10:00", task.timeLabel)
        assertEquals(TaskIcon.WATER, task.icon)
        assertTrue(task.isDone)
        assertFalse(task.isNext)
    }
}
