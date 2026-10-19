package pl.zpi.seniorassistant.feature.calendar

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import pl.zpi.seniorassistant.data.database.ReminderEntity
import pl.zpi.seniorassistant.data.repository.RemindersRepository
import pl.zpi.seniorassistant.feature.reminders.ReminderCategory
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = mockk<RemindersRepository>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { repository.getAllReminders() } returns flowOf(emptyList())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun eventsFlow_filtersDoctorAndBirthday_parsesDates_sortsAndGroupsByDate() = runTest(dispatcher) {
        val entities = listOf(
            ReminderEntity(id = 1L, title = "Wizyta 2", categoryName = "DOCTOR", timeLabel = "14:00", date = "2025-05-10", rule = null, isDone = false),
            ReminderEntity(id = 2L, title = "Leki", categoryName = "MEDICATION", timeLabel = "08:00", date = "2025-05-10", rule = null, isDone = false),
            ReminderEntity(id = 3L, title = "Wizyta 1", categoryName = "DOCTOR", timeLabel = "09:00", date = "2025-05-10", rule = null, isDone = false),
            ReminderEntity(id = 4L, title = "Urodziny", categoryName = "BIRTHDAY", timeLabel = "12:00", date = "2025-05-12", rule = null, isDone = false),
            ReminderEntity(id = 5L, title = "Bledna data", categoryName = "DOCTOR", timeLabel = "10:00", date = "INVALID_DATE", rule = null, isDone = false)
        )

        every { repository.getAllReminders() } returns flowOf(entities)

        val vm = CalendarViewModel(repository)

        val job = launch { vm.events.collect() }
        advanceUntilIdle()

        val eventsMap = vm.events.value

        assertEquals(2, eventsMap.size)

        val date1 = LocalDate.of(2025, 5, 10)
        val date1Events = eventsMap[date1]!!
        assertEquals(2, date1Events.size)
        assertEquals("Wizyta 1", date1Events[0].title)
        assertEquals("09:00", date1Events[0].timeStr)
        assertEquals("Wizyta 2", date1Events[1].title)
        assertEquals("14:00", date1Events[1].timeStr)

        val date2 = LocalDate.of(2025, 5, 12)
        val date2Events = eventsMap[date2]!!
        assertEquals(1, date2Events.size)
        assertEquals("Urodziny", date2Events[0].title)

        job.cancel()
    }

    @Test
    fun loadEventsForWeek_invokesRepositoryWithWeekStartAndEnd() = runTest(dispatcher) {
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } returns Unit

        val vm = CalendarViewModel(repository)
        val monday = LocalDate.of(2025, 5, 12)

        vm.loadEventsForWeek(monday)
        advanceUntilIdle()

        coVerify(exactly = 1) {
            repository.fetchAndSyncRemindersForRange(
                LocalDate.of(2025, 5, 12),
                LocalDate.of(2025, 5, 18)
            )
        }
    }

    @Test
    fun addEvent_invokesRepositoryWithFormattedData() = runTest(dispatcher) {
        coEvery {
            repository.addReminder(any(), any(), any(), any(), any())
        } returns Unit

        val vm = CalendarViewModel(repository)
        val date = LocalDate.of(2025, 6, 15)

        vm.addEvent(
            title = "Lekarz rodzinny",
            category = ReminderCategory.DOCTOR,
            timeLabel = "11:30",
            date = date
        )
        advanceUntilIdle()

        coVerify(exactly = 1) {
            repository.addReminder(
                title = "Lekarz rodzinny",
                categoryName = "DOCTOR",
                timeLabel = "11:30",
                date = "2025-06-15",
                rule = null
            )
        }
    }
}
