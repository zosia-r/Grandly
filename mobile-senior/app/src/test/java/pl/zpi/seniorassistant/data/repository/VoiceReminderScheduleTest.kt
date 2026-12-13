package pl.zpi.seniorassistant.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class VoiceReminderScheduleTest {

    private val saturday = LocalDate.of(2026, 11, 14)

    @Test
    fun saturdayStartsItsOwnPeriod() {
        assertEquals(DayOfWeek.SATURDAY, saturday.dayOfWeek)
        assertEquals(saturday, voiceReminderPeriodStart(saturday))
    }

    @Test
    fun daysAfterSaturdayBelongToThatSaturdaysPeriod() {
        assertEquals(saturday, voiceReminderPeriodStart(saturday.plusDays(1)))
        assertEquals(saturday, voiceReminderPeriodStart(saturday.plusDays(3)))
        assertEquals(saturday, voiceReminderPeriodStart(saturday.plusDays(6)))
    }

    @Test
    fun nextSaturdayStartsNewPeriod() {
        assertEquals(saturday.plusDays(7), voiceReminderPeriodStart(saturday.plusDays(7)))
    }

    @Test
    fun fridayBelongsToPreviousSaturdaysPeriod() {
        val friday = saturday.plusDays(6)

        assertEquals(DayOfWeek.FRIDAY, friday.dayOfWeek)
        assertEquals(saturday, voiceReminderPeriodStart(friday))
    }
}
