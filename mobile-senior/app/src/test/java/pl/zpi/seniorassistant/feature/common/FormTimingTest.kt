package pl.zpi.seniorassistant.feature.common

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class FormTimingTest {

    private val today = LocalDate.of(2025, 5, 12)
    private val now = LocalDateTime.of(2025, 5, 12, 10, 30, 20)

    @Test
    fun earlierToday_isInThePast() {
        assertTrue(isInThePast(today, 10, 29, false, now))
    }

    @Test
    fun theCurrentMinute_isNotInThePast() {
        assertFalse(isInThePast(today, 10, 30, false, now))
    }

    @Test
    fun laterToday_isNotInThePast() {
        assertFalse(isInThePast(today, 10, 31, false, now))
        assertFalse(isInThePast(today, 23, 59, false, now))
    }

    @Test
    fun midnightToday_isInThePast() {
        assertTrue(isInThePast(today, 0, 0, false, now))
    }

    @Test
    fun yesterday_isInThePast_whateverTheTime() {
        assertTrue(isInThePast(today.minusDays(1), 23, 59, false, now))
    }

    @Test
    fun tomorrow_isNotInThePast_whateverTheTime() {
        assertFalse(isInThePast(today.plusDays(1), 0, 0, false, now))
    }

    @Test
    fun allDayToday_isNotInThePast_evenLateInTheDay() {
        assertFalse(isInThePast(today, 0, 0, true, LocalDateTime.of(2025, 5, 12, 23, 59)))
    }

    @Test
    fun allDayYesterday_isInThePast() {
        assertTrue(isInThePast(today.minusDays(1), 0, 0, true, now))
    }

    @Test
    fun allDayTomorrow_isNotInThePast() {
        assertFalse(isInThePast(today.plusDays(1), 0, 0, true, now))
    }

    @Test
    fun allDay_ignoresTheTimeOfTheDay() {
        assertFalse(isInThePast(today, 3, 0, true, now))
    }

    @Test
    fun acrossTheEndOfTheYear() {
        val newYearsEve = LocalDateTime.of(2025, 12, 31, 23, 59)

        assertTrue(isInThePast(LocalDate.of(2025, 12, 31), 23, 58, false, newYearsEve))
        assertFalse(isInThePast(LocalDate.of(2026, 1, 1), 0, 0, false, newYearsEve))
    }
}
