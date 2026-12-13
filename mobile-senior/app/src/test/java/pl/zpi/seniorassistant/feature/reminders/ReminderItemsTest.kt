package pl.zpi.seniorassistant.feature.reminders

import pl.zpi.seniorassistant.ui.components.ReminderCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zpi.seniorassistant.data.model.Reminder
import java.time.Instant

class ReminderItemsTest {

    private val today = "2025-05-12"

    private fun row(
        id: Long,
        time: String,
        title: String = "Pozycja $id",
        category: String = "OTHER",
        grace: Int? = null,
        done: Boolean = false,
        date: String = today,
        allDay: Boolean = false
    ) = Reminder(
        id = id,
        remoteId = "r$id",
        originalScheduledAt = "${date}T$time:00Z",
        scheduledAt = "${date}T$time:00Z",
        title = title,
        categoryName = category,
        timeLabel = time,
        date = date,
        isDone = done,
        allDay = allDay,
        graceMinutes = grace
    )

    private fun at(time: String): Long = Instant.parse("${today}T${time}Z").toEpochMilli()

    private val scenario = listOf(
        row(1, "08:00", category = "MEDICATION", grace = 30),
        row(2, "08:10", category = "MEASUREMENT", grace = 60),
        row(3, "08:25", category = "OTHER", grace = null),
        row(4, "09:00", category = "MEDICATION", grace = 30),
        row(5, "07:00", category = "MEDICATION", grace = 30, done = true)
    )

    @Test
    fun emptyList_givesEmptyList() {
        assertTrue(buildReminderItems(emptyList(), at("08:00:00"), today).isEmpty())
    }

    @Test
    fun onlyTodaysReminders_areShown() {
        val rows = listOf(
            row(1, "08:00"),
            row(2, "08:00", date = "2025-05-11"),
            row(3, "08:00", date = "2025-05-13")
        )

        val items = buildReminderItems(rows, at("07:00:00"), today)

        assertEquals(listOf(1L), items.map { it.id })
    }

    @Test
    fun doneReminders_disappearFromTheList() {
        val rows = listOf(row(1, "08:00", done = true), row(2, "09:00"))

        val items = buildReminderItems(rows, at("07:00:00"), today)

        assertEquals(listOf(2L), items.map { it.id })
    }

    @Test
    fun onlyDoneReminders_giveEmptyList() {
        val rows = listOf(row(1, "08:00", done = true), row(2, "09:00", done = true))

        assertTrue(buildReminderItems(rows, at("07:00:00"), today).isEmpty())
    }

    @Test
    fun reminders_areSortedChronologically() {
        val rows = listOf(row(1, "20:00"), row(2, "10:00"), row(3, "08:00"), row(4, "12:00"))

        val items = buildReminderItems(rows, at("07:00:00"), today)

        assertEquals(listOf(3L, 2L, 4L, 1L), items.map { it.id })
        assertEquals(listOf("08:00", "10:00", "12:00", "20:00"), items.map { it.timeStr })
    }

    @Test
    fun everyCategory_isShown() {
        val rows = listOf(
            row(1, "06:00", category = "MEDICATION"),
            row(2, "07:00", category = "MEASUREMENT"),
            row(3, "08:00", category = "DOCTOR"),
            row(4, "09:00", category = "BIRTHDAY"),
            row(5, "10:00", category = "OTHER")
        )

        val items = buildReminderItems(rows, at("05:00:00"), today)

        assertEquals(
            listOf(
                ReminderCategory.MEDICATION,
                ReminderCategory.MEASUREMENT,
                ReminderCategory.DOCTOR,
                ReminderCategory.BIRTHDAY,
                ReminderCategory.OTHER
            ),
            items.map { it.category }
        )
    }

    @Test
    fun fieldsOfTheRow_areCopiedToTheItem() {
        val rows = listOf(row(7, "08:00", title = "Aspiryna", category = "MEDICATION", allDay = true))

        val item = buildReminderItems(rows, at("07:00:00"), today).single()

        assertEquals(7L, item.id)
        assertEquals("Aspiryna", item.title)
        assertEquals("08:00", item.timeStr)
        assertEquals(ReminderCategory.MEDICATION, item.category)
        assertTrue(item.allDay)
        assertFalse(item.isDone)
    }

    @Test
    fun beforeTheFirstReminder_theFirstOneIsNext() {
        val items = buildReminderItems(scenario, at("06:00:00"), today)

        assertEquals(listOf(1L, 2L, 3L, 4L), items.map { it.id })
        assertEquals(listOf(true, false, false, false), items.map { it.isNext })
        assertTrue(items.none { it.isMissed })
    }

    @Test
    fun atTwentyPastEight_nothingIsMissed_andTheMeasurementIsNext() {
        val items = buildReminderItems(scenario, at("08:20:00"), today)

        assertTrue(items.none { it.isMissed })
        assertEquals(2L, items.single { it.isNext }.id)
    }

    @Test
    fun atThirtyOnePastEight_theMedicationIsMissed_andTheOtherOneIsNext() {
        val items = buildReminderItems(scenario, at("08:31:00"), today)
        val byId = items.associateBy { it.id }

        assertTrue(byId.getValue(1L).isMissed)
        assertFalse(byId.getValue(2L).isMissed)
        assertFalse(byId.getValue(3L).isMissed)
        assertFalse(byId.getValue(4L).isMissed)
        assertEquals(3L, items.single { it.isNext }.id)
    }

    @Test
    fun theHighlight_movesToTheNextReminderAfterFifteenMinutes() {
        val rows = listOf(row(1, "08:00"), row(2, "09:00"))

        val atFifteen = buildReminderItems(rows, at("08:15:00"), today)
        val afterFifteen = buildReminderItems(rows, at("08:15:01"), today)

        assertEquals(1L, atFifteen.single { it.isNext }.id)
        assertEquals(2L, afterFifteen.single { it.isNext }.id)
    }

    @Test
    fun aMissedReminder_isNeverNext_evenWithinFifteenMinutes() {
        val rows = listOf(row(1, "08:00", grace = 5), row(2, "08:30"))

        val items = buildReminderItems(rows, at("08:10:00"), today)

        assertTrue(items.first { it.id == 1L }.isMissed)
        assertFalse(items.first { it.id == 1L }.isNext)
        assertEquals(2L, items.single { it.isNext }.id)
    }

    @Test
    fun afterEverythingExpired_nobodyIsNext() {
        val rows = listOf(row(1, "08:00"), row(2, "09:00"))

        val items = buildReminderItems(rows, at("23:00:00"), today)

        assertTrue(items.none { it.isNext })
    }

    @Test
    fun withoutALimit_aReminderIsNeverMissed() {
        val items = buildReminderItems(listOf(row(1, "08:00", grace = null)), at("23:00:00"), today)

        assertFalse(items.single().isMissed)
    }

    @Test
    fun aDoneReminder_isNotNext_andTheFollowingOneIs() {
        val rows = listOf(row(1, "08:00", done = true), row(2, "08:05"))

        val items = buildReminderItems(rows, at("08:06:00"), today)

        assertEquals(listOf(2L), items.map { it.id })
        assertTrue(items.single().isNext)
    }

    @Test
    fun atMostOneReminder_isNext() {
        val rows = (1L..6L).map { row(it, "0${it}:00") }

        val items = buildReminderItems(rows, at("00:30:00"), today)

        assertEquals(1, items.count { it.isNext })
    }
}
