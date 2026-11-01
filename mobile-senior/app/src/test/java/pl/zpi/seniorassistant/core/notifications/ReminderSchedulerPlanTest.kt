package pl.zpi.seniorassistant.core.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zpi.seniorassistant.data.database.ReminderEntity
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class ReminderSchedulerPlanTest {

    private val now = Instant.parse("2025-05-12T05:00:00Z").toEpochMilli()

    private fun row(
        id: Long = 1L,
        remoteId: String? = "r1",
        original: String? = "2025-05-12T06:00:00Z",
        scheduledAt: String? = original,
        status: String = "PENDING",
        isDone: Boolean = false,
        pendingDelete: Boolean = false,
        allDay: Boolean = false
    ) = ReminderEntity(
        id = id,
        remoteId = remoteId,
        originalScheduledAt = original,
        scheduledAt = scheduledAt,
        status = status,
        title = "Leki",
        categoryName = "MEDICATION",
        timeLabel = "08:00",
        date = "2030-01-01",
        isDone = isDone,
        pendingDelete = pendingDelete,
        allDay = allDay
    )

    @Test
    fun upcomingPendingRow_ringsAtItsMoment() {
        val plan = ReminderScheduler.plan(listOf(row()), emptySet(), now)

        assertEquals(1, plan.alarms.size)
        assertEquals(Instant.parse("2025-05-12T06:00:00Z").toEpochMilli(), plan.alarms[0].triggerAtMillis)
    }

    @Test
    fun alarm_carriesTheReminderItIsFor() {
        val reminder = row()

        val plan = ReminderScheduler.plan(listOf(reminder), emptySet(), now)

        assertEquals(reminder, plan.alarms[0].reminder)
        assertEquals(ReminderScheduler.requestCode(reminder), plan.alarms[0].code)
    }

    @Test
    fun momentWithAnOffset_isReadAsTheSameInstant() {
        val plan = ReminderScheduler.plan(
            listOf(row(scheduledAt = "2025-05-12T08:00:00+02:00")),
            emptySet(),
            now
        )

        assertEquals(Instant.parse("2025-05-12T06:00:00Z").toEpochMilli(), plan.alarms[0].triggerAtMillis)
    }

    @Test
    fun movedOccurrence_ringsAtTheNewMoment() {
        val moved = row(scheduledAt = "2025-05-12T09:30:00+01:00")

        val plan = ReminderScheduler.plan(listOf(moved), emptySet(), now)

        assertEquals(Instant.parse("2025-05-12T08:30:00Z").toEpochMilli(), plan.alarms[0].triggerAtMillis)
    }

    @Test
    fun rowInThePast_doesNotRing() {
        val past = row(original = "2025-05-12T04:00:00Z")

        assertTrue(ReminderScheduler.plan(listOf(past), emptySet(), now).alarms.isEmpty())
    }

    @Test
    fun rowExactlyNow_doesNotRing() {
        val exactlyNow = row(original = "2025-05-12T05:00:00Z")

        assertTrue(ReminderScheduler.plan(listOf(exactlyNow), emptySet(), now).alarms.isEmpty())
    }

    @Test
    fun doneRow_doesNotRing() {
        assertTrue(ReminderScheduler.plan(listOf(row(isDone = true)), emptySet(), now).alarms.isEmpty())
    }

    @Test
    fun rowWaitingForDeletion_doesNotRing() {
        assertTrue(ReminderScheduler.plan(listOf(row(pendingDelete = true)), emptySet(), now).alarms.isEmpty())
    }

    @Test
    fun allDayRow_doesNotRing() {
        assertTrue(ReminderScheduler.plan(listOf(row(allDay = true)), emptySet(), now).alarms.isEmpty())
    }

    @Test
    fun rowsThatAreNotPending_doNotRing() {
        listOf("MISSED", "SKIPPED", "CANCELLED", "DONE").forEach { status ->
            val plan = ReminderScheduler.plan(listOf(row(status = status)), emptySet(), now)
            assertTrue(status, plan.alarms.isEmpty())
        }
    }

    @Test
    fun noRows_nothingRingsAndEverythingEarlierIsCancelled() {
        val plan = ReminderScheduler.plan(emptyList(), setOf(1, 2, 3), now)

        assertTrue(plan.alarms.isEmpty())
        assertEquals(setOf(1, 2, 3), plan.cancelCodes)
    }

    @Test
    fun noPreviousAlarms_nothingIsCancelled() {
        val plan = ReminderScheduler.plan(listOf(row()), emptySet(), now)

        assertTrue(plan.cancelCodes.isEmpty())
    }

    @Test
    fun alarmOfARowThatIsGone_isCancelled() {
        val gone = ReminderScheduler.requestCode(row(remoteId = "deleted", original = "2025-05-12T07:00:00Z"))

        val plan = ReminderScheduler.plan(listOf(row()), setOf(gone), now)

        assertEquals(setOf(gone), plan.cancelCodes)
    }

    @Test
    fun alarmThatStillShouldRing_isNotCancelled() {
        val code = ReminderScheduler.requestCode(row())

        val plan = ReminderScheduler.plan(listOf(row()), setOf(code), now)

        assertTrue(plan.cancelCodes.isEmpty())
        assertEquals(1, plan.alarms.size)
    }

    @Test
    fun alarmOfARowThatIsDoneNow_isCancelled() {
        val code = ReminderScheduler.requestCode(row())

        val plan = ReminderScheduler.plan(listOf(row(isDone = true)), setOf(code), now)

        assertEquals(setOf(code), plan.cancelCodes)
    }

    @Test
    fun alarmOfARowThatBecameAllDay_isCancelled() {
        val code = ReminderScheduler.requestCode(row())

        val plan = ReminderScheduler.plan(listOf(row(allDay = true)), setOf(code), now)

        assertEquals(setOf(code), plan.cancelCodes)
    }

    @Test
    fun alarmOfARowThatIsWaitingForDeletion_isCancelled() {
        val code = ReminderScheduler.requestCode(row())

        val plan = ReminderScheduler.plan(listOf(row(pendingDelete = true)), setOf(code), now)

        assertEquals(setOf(code), plan.cancelCodes)
    }

    @Test
    fun alarmWhoseTimePassed_isCancelledNotLeftBehind() {
        val code = ReminderScheduler.requestCode(row(original = "2025-05-12T04:00:00Z"))

        val plan = ReminderScheduler.plan(listOf(row(original = "2025-05-12T04:00:00Z")), setOf(code), now)

        assertEquals(setOf(code), plan.cancelCodes)
    }

    @Test
    fun code_doesNotDependOnTheLocalRowId() {
        assertEquals(
            ReminderScheduler.requestCode(row(id = 1L)),
            ReminderScheduler.requestCode(row(id = 99L))
        )
    }

    @Test
    fun code_differsBetweenOccurrencesOfOneReminder() {
        assertNotEquals(
            ReminderScheduler.requestCode(row(original = "2025-05-12T06:00:00Z")),
            ReminderScheduler.requestCode(row(original = "2025-05-13T06:00:00Z"))
        )
    }

    @Test
    fun code_differsBetweenReminders() {
        assertNotEquals(
            ReminderScheduler.requestCode(row(remoteId = "r1")),
            ReminderScheduler.requestCode(row(remoteId = "r2"))
        )
    }

    @Test
    fun movedOccurrence_keepsTheCodeOfTheOriginalTime() {
        assertEquals(
            ReminderScheduler.requestCode(row()),
            ReminderScheduler.requestCode(row(scheduledAt = "2025-05-12T09:30:00Z"))
        )
    }

    @Test
    fun sameOccurrenceDownloadedAgain_replacesTheEarlierAlarmInsteadOfAddingOne() {
        val first = ReminderScheduler.plan(listOf(row(id = 5L)), emptySet(), now)
        val previous = first.alarms.map { it.code }.toSet()

        // After the next download the row has another local id
        val second = ReminderScheduler.plan(listOf(row(id = 17L)), previous, now)

        assertEquals(first.alarms.map { it.code }, second.alarms.map { it.code })
        assertTrue(second.cancelCodes.isEmpty())
    }

    @Test
    fun copyMadeOnThePhone_usesItsLocalIdAndItsDateAndTime() {
        val copy = row(id = 7L, remoteId = null, original = null, scheduledAt = null)

        val plan = ReminderScheduler.plan(listOf(copy), emptySet(), now)

        val expected = LocalDateTime.of(2030, 1, 1, 8, 0)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals(expected, plan.alarms[0].triggerAtMillis)
        assertNotEquals(
            ReminderScheduler.requestCode(copy),
            ReminderScheduler.requestCode(copy.copy(id = 8L))
        )
    }

    @Test
    fun rowWithAnUnreadableMoment_fallsBackToItsDateAndTime() {
        val broken = row(scheduledAt = "not a date")

        val plan = ReminderScheduler.plan(listOf(broken), emptySet(), now)

        val expected = LocalDateTime.of(2030, 1, 1, 8, 0)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals(expected, plan.alarms[0].triggerAtMillis)
    }

    @Test
    fun rowWithNoUsableTime_isSkipped() {
        val broken = row(scheduledAt = null).copy(date = "garbage", timeLabel = "garbage")

        assertTrue(ReminderScheduler.plan(listOf(broken), emptySet(), now).alarms.isEmpty())
    }

    @Test
    fun sameOccurrenceTwice_ringsOnce() {
        val plan = ReminderScheduler.plan(listOf(row(id = 1L), row(id = 2L)), emptySet(), now)

        assertEquals(1, plan.alarms.size)
    }

    @Test
    fun severalRows_eachGetsItsOwnAlarm() {
        val rows = listOf(
            row(id = 1L, original = "2025-05-12T06:00:00Z"),
            row(id = 2L, original = "2025-05-13T06:00:00Z"),
            row(id = 3L, remoteId = "r2", original = "2025-05-12T07:00:00Z")
        )

        val plan = ReminderScheduler.plan(rows, emptySet(), now)

        assertEquals(3, plan.alarms.size)
        assertEquals(3, plan.alarms.map { it.code }.toSet().size)
    }
}
