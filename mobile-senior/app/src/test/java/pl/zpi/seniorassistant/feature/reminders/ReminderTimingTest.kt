package pl.zpi.seniorassistant.feature.reminders

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zpi.seniorassistant.data.database.ReminderEntity
import java.time.Instant

class ReminderTimingTest {

    // A reminder at 08:00 UTC
    private fun reminder(
        graceMinutes: Int? = 30,
        scheduledAt: String? = "2025-05-12T08:00:00Z",
        isDone: Boolean = false
    ) = ReminderEntity(
        remoteId = "r1",
        originalScheduledAt = scheduledAt,
        scheduledAt = scheduledAt,
        title = "Leki",
        categoryName = "MEDICATION",
        timeLabel = "08:00",
        date = "2025-05-12",
        isDone = isDone,
        graceMinutes = graceMinutes
    )

    private fun at(time: String): Long = Instant.parse("2025-05-12T${time}Z").toEpochMilli()

    // ---------------------------------------------------------------- isMissed

    @Test
    fun isMissed_beforeTheTimeOfTheReminder_isFalse() {
        assertFalse(isMissed(reminder(), at("07:50:00")))
    }

    @Test
    fun isMissed_atTheTimeOfTheReminder_isFalse() {
        assertFalse(isMissed(reminder(), at("08:00:00")))
    }

    @Test
    fun isMissed_oneSecondBeforeTheLimit_isFalse() {
        assertFalse(isMissed(reminder(graceMinutes = 30), at("08:29:59")))
    }

    @Test
    fun isMissed_exactlyAtTheLimit_isFalse() {
        assertFalse(isMissed(reminder(graceMinutes = 30), at("08:30:00")))
    }

    @Test
    fun isMissed_oneMillisecondAfterTheLimit_isTrue() {
        assertTrue(isMissed(reminder(graceMinutes = 30), at("08:30:00") + 1))
    }

    @Test
    fun isMissed_longAfterTheLimit_isTrue() {
        assertTrue(isMissed(reminder(graceMinutes = 30), at("12:00:00")))
    }

    @Test
    fun isMissed_theNextDay_isTrue() {
        val nextDay = Instant.parse("2025-05-13T08:00:00Z").toEpochMilli()

        assertTrue(isMissed(reminder(graceMinutes = 30), nextDay))
    }

    @Test
    fun isMissed_usesTheLimitOfTheReminder_notAFixedOne() {
        // 45 minutes after the time: past a 30 minute limit, within a 60 minute one
        assertTrue(isMissed(reminder(graceMinutes = 30), at("08:45:00")))
        assertFalse(isMissed(reminder(graceMinutes = 60), at("08:45:00")))
    }

    @Test
    fun isMissed_limitOfSixtyMinutes_endsAtNine() {
        assertFalse(isMissed(reminder(graceMinutes = 60), at("09:00:00")))
        assertTrue(isMissed(reminder(graceMinutes = 60), at("09:00:01")))
    }

    @Test
    fun isMissed_noLimit_isNeverTrue() {
        assertFalse(isMissed(reminder(graceMinutes = null), at("23:59:00")))
    }

    @Test
    fun isMissed_zeroLimit_isTrueRightAfterTheTime() {
        assertFalse(isMissed(reminder(graceMinutes = 0), at("08:00:00")))
        assertTrue(isMissed(reminder(graceMinutes = 0), at("08:00:01")))
    }

    @Test
    fun isMissed_unknownTime_isFalse() {
        val unknown = reminder(scheduledAt = null).copy(date = "garbage", timeLabel = "garbage")

        assertFalse(isMissed(unknown, at("12:00:00")))
    }

    @Test
    fun isMissed_timeWithAnOffset_isReadAsTheSameMoment() {
        // 10:00 at +02:00 is 08:00 UTC
        val withOffset = reminder(graceMinutes = 30, scheduledAt = "2025-05-12T10:00:00+02:00")

        assertFalse(isMissed(withOffset, at("08:30:00")))
        assertTrue(isMissed(withOffset, at("08:30:01")))
    }

    @Test
    fun isMissed_aVeryLongLimit_doesNotOverflow() {
        // 100 000 minutes is about 69 days; as Int milliseconds this would wrap around
        assertFalse(isMissed(reminder(graceMinutes = 100_000), at("12:00:00")))
    }

    // ---------------------------------------------------------------- isExpired

    @Test
    fun isExpired_beforeTheTimeOfTheReminder_isFalse() {
        assertFalse(isExpired(reminder(), at("07:50:00")))
    }

    @Test
    fun isExpired_atTheTimeOfTheReminder_isFalse() {
        assertFalse(isExpired(reminder(), at("08:00:00")))
    }

    @Test
    fun isExpired_oneSecondBeforeFifteenMinutes_isFalse() {
        assertFalse(isExpired(reminder(), at("08:14:59")))
    }

    @Test
    fun isExpired_exactlyFifteenMinutesAfter_isFalse() {
        assertFalse(isExpired(reminder(), at("08:15:00")))
    }

    @Test
    fun isExpired_oneMillisecondAfterFifteenMinutes_isTrue() {
        assertTrue(isExpired(reminder(), at("08:15:00") + 1))
    }

    @Test
    fun isExpired_longAfter_isTrue() {
        assertTrue(isExpired(reminder(), at("12:00:00")))
    }

    @Test
    fun isExpired_doesNotDependOnTheLimitOfTheCategory() {
        assertTrue(isExpired(reminder(graceMinutes = null), at("08:16:00")))
        assertTrue(isExpired(reminder(graceMinutes = 60), at("08:16:00")))
    }

    @Test
    fun isExpired_unknownTime_isFalse() {
        val unknown = reminder(scheduledAt = null).copy(date = "garbage", timeLabel = "garbage")

        assertFalse(isExpired(unknown, at("12:00:00")))
    }

    @Test
    fun isExpired_timeWithAnOffset_isReadAsTheSameMoment() {
        val withOffset = reminder(scheduledAt = "2025-05-12T10:00:00+02:00")

        assertFalse(isExpired(withOffset, at("08:15:00")))
        assertTrue(isExpired(withOffset, at("08:15:01")))
    }

    // ---------------------------------------------------------------- both together

    @Test
    fun betweenFifteenAndThirtyMinutes_expiredButNotMissed() {
        val medication = reminder(graceMinutes = 30)

        assertTrue(isExpired(medication, at("08:20:00")))
        assertFalse(isMissed(medication, at("08:20:00")))
    }

    @Test
    fun afterTheLimit_bothAreTrue() {
        val medication = reminder(graceMinutes = 30)

        assertTrue(isExpired(medication, at("08:31:00")))
        assertTrue(isMissed(medication, at("08:31:00")))
    }

    @Test
    fun withinTheFirstFifteenMinutes_neitherIsTrue() {
        val medication = reminder(graceMinutes = 30)

        assertFalse(isExpired(medication, at("08:10:00")))
        assertFalse(isMissed(medication, at("08:10:00")))
    }

    @Test
    fun withoutALimit_expiredButNeverMissed() {
        val other = reminder(graceMinutes = null)

        assertTrue(isExpired(other, at("10:00:00")))
        assertFalse(isMissed(other, at("10:00:00")))
    }

    @Test
    fun aDoneReminder_isNotFilteredHere() {
        // The list drops done reminders before asking; these functions only look at time
        val done = reminder(isDone = true)

        assertTrue(isMissed(done, at("12:00:00")))
        assertTrue(isExpired(done, at("12:00:00")))
    }
}
