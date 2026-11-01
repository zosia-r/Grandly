package pl.zpi.seniorassistant.core.utils

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class WeekUtilsTest {

    private val monday = LocalDate.of(2025, 5, 12)
    private val sunday = LocalDate.of(2025, 5, 18)

    // ---------------------------------------------------------------- startOfWeek

    @Test
    fun startOfWeek_everyDayOfTheWeek_givesThatWeeksMonday() {
        (0L..6L).forEach { offset ->
            assertEquals("day +$offset", monday, monday.plusDays(offset).startOfWeek())
        }
    }

    @Test
    fun startOfWeek_monday_isItself() {
        assertEquals(monday, monday.startOfWeek())
    }

    @Test
    fun startOfWeek_sunday_belongsToTheWeekThatIsEnding_notTheNextOne() {
        assertEquals(monday, sunday.startOfWeek())
    }

    @Test
    fun startOfWeek_isIdempotent() {
        val date = LocalDate.of(2025, 5, 15)

        assertEquals(date.startOfWeek(), date.startOfWeek().startOfWeek())
    }

    // ---------------------------------------------------------------- endOfWeek

    @Test
    fun endOfWeek_everyDayOfTheWeek_givesThatWeeksSunday() {
        (0L..6L).forEach { offset ->
            assertEquals("day +$offset", sunday, monday.plusDays(offset).endOfWeek())
        }
    }

    @Test
    fun endOfWeek_sunday_isItself() {
        assertEquals(sunday, sunday.endOfWeek())
    }

    @Test
    fun endOfWeek_monday_isSixDaysLater() {
        assertEquals(monday.plusDays(6), monday.endOfWeek())
    }

    // ---------------------------------------------------------------- weeks across boundaries

    @Test
    fun weekAcrossTwoMonths() {
        val date = LocalDate.of(2025, 4, 30)

        assertEquals(LocalDate.of(2025, 4, 28), date.startOfWeek())
        assertEquals(LocalDate.of(2025, 5, 4), date.endOfWeek())
    }

    @Test
    fun weekAcrossTwoYears() {
        val date = LocalDate.of(2025, 12, 31)

        assertEquals(LocalDate.of(2025, 12, 29), date.startOfWeek())
        assertEquals(LocalDate.of(2026, 1, 4), date.endOfWeek())
    }

    @Test
    fun weekWithALeapDay() {
        val date = LocalDate.of(2024, 2, 29)

        assertEquals(LocalDate.of(2024, 2, 26), date.startOfWeek())
        assertEquals(LocalDate.of(2024, 3, 3), date.endOfWeek())
    }

    @Test
    fun everyDayOfALeapYear_weekRunsFromMondayToSundayInSevenDays() {
        var date = LocalDate.of(2024, 1, 1)
        while (date.year == 2024) {
            assertEquals(date.toString(), DayOfWeek.MONDAY, date.startOfWeek().dayOfWeek)
            assertEquals(date.toString(), DayOfWeek.SUNDAY, date.endOfWeek().dayOfWeek)
            assertEquals(date.toString(), date.startOfWeek().plusDays(6), date.endOfWeek())
            date = date.plusDays(1)
        }
    }

    @Test
    fun theDateAlwaysFallsInsideItsOwnWeek() {
        var date = LocalDate.of(2025, 1, 1)
        repeat(400) {
            val inside = !date.isBefore(date.startOfWeek()) && !date.isAfter(date.endOfWeek())
            assertEquals(date.toString(), true, inside)
            date = date.plusDays(1)
        }
    }

    // ---------------------------------------------------------------- daysOfWeek

    @Test
    fun daysOfWeek_areSevenConsecutiveDaysFromMondayToSunday() {
        val days = LocalDate.of(2025, 5, 15).daysOfWeek()

        assertEquals(7, days.size)
        assertEquals(monday, days.first())
        assertEquals(sunday, days.last())
        assertEquals(DayOfWeek.MONDAY, days.first().dayOfWeek)
        assertEquals(DayOfWeek.SUNDAY, days.last().dayOfWeek)
        days.zipWithNext().forEach { (a, b) -> assertEquals(a.plusDays(1), b) }
    }

    @Test
    fun daysOfWeek_isTheSameForEveryDayOfTheWeek() {
        val expected = monday.daysOfWeek()

        (0L..6L).forEach { offset ->
            assertEquals("day +$offset", expected, monday.plusDays(offset).daysOfWeek())
        }
    }

    @Test
    fun daysOfWeek_matchTheEdgesOfTheWeek() {
        val date = LocalDate.of(2025, 12, 31)

        assertEquals(date.startOfWeek(), date.daysOfWeek().first())
        assertEquals(date.endOfWeek(), date.daysOfWeek().last())
    }

    @Test
    fun daysOfWeek_acrossTwoYears_keepTheOrder() {
        val days = LocalDate.of(2025, 12, 31).daysOfWeek()

        assertEquals(
            listOf(
                LocalDate.of(2025, 12, 29),
                LocalDate.of(2025, 12, 30),
                LocalDate.of(2025, 12, 31),
                LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 1, 2),
                LocalDate.of(2026, 1, 3),
                LocalDate.of(2026, 1, 4)
            ),
            days
        )
    }
}
