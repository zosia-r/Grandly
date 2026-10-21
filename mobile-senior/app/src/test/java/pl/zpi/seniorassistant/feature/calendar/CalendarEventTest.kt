package pl.zpi.seniorassistant.feature.calendar

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CalendarEventTest {

    @Test
    fun calendarEvent_dataClassProperties() {
        val date = LocalDate.of(2025, 5, 10)
        val event = CalendarEvent(
            id = 1L,
            title = "Wizyta u kardiologa",
            timeStr = "10:00",
            date = date
        )

        assertEquals(1L, event.id)
        assertEquals("Wizyta u kardiologa", event.title)
        assertEquals("10:00", event.timeStr)
        assertEquals(date, event.date)
    }
}
