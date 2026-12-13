package pl.zpi.seniorassistant.feature.calendar

import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.delay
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
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import pl.zpi.seniorassistant.data.model.Reminder
import pl.zpi.seniorassistant.data.repository.RemindersRepository
import pl.zpi.seniorassistant.ui.components.ReminderCategory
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
            Reminder(id = 1L, title = "Wizyta 2", categoryName = "DOCTOR", timeLabel = "14:00", date = "2025-05-10", rule = null, isDone = false),
            Reminder(id = 2L, title = "Leki", categoryName = "MEDICATION", timeLabel = "08:00", date = "2025-05-10", rule = null, isDone = false),
            Reminder(id = 3L, title = "Wizyta 1", categoryName = "DOCTOR", timeLabel = "09:00", date = "2025-05-10", rule = null, isDone = false),
            Reminder(id = 4L, title = "Urodziny", categoryName = "BIRTHDAY", timeLabel = "12:00", date = "2025-05-12", rule = null, isDone = false),
            Reminder(id = 5L, title = "Bledna data", categoryName = "DOCTOR", timeLabel = "10:00", date = "INVALID_DATE", rule = null, isDone = false)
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
    fun eventsFlow_showsOnlyDoctorBirthdayAndEvent() = runTest(dispatcher) {
        val entities = listOf(
            Reminder(id = 1L, title = "Lekarz", categoryName = "DOCTOR", timeLabel = "09:00", date = "2025-05-10"),
            Reminder(id = 2L, title = "Urodziny", categoryName = "BIRTHDAY", timeLabel = "10:00", date = "2025-05-10"),
            Reminder(id = 3L, title = "Spacer", categoryName = "OTHER", timeLabel = "11:00", date = "2025-05-10"),
            Reminder(id = 4L, title = "Leki", categoryName = "MEDICATION", timeLabel = "08:00", date = "2025-05-10"),
            Reminder(id = 5L, title = "Cisnienie", categoryName = "MEASUREMENT", timeLabel = "07:00", date = "2025-05-10"),
            Reminder(id = 6L, title = "Impreza", categoryName = "EVENT", timeLabel = "18:00", date = "2025-05-10")
        )
        every { repository.getAllReminders() } returns flowOf(entities)

        val vm = CalendarViewModel(repository)
        val job = launch { vm.events.collect() }
        advanceUntilIdle()

        val titles = vm.events.value[LocalDate.of(2025, 5, 10)]!!.map { it.title }

        assertEquals(listOf("Lekarz", "Urodziny", "Impreza"), titles)

        job.cancel()
    }

    @Test
    fun eventsFlow_onlyReminderCategories_leavesTheCalendarEmpty() = runTest(dispatcher) {
        val entities = listOf(
            Reminder(id = 1L, title = "Leki", categoryName = "MEDICATION", timeLabel = "08:00", date = "2025-05-10"),
            Reminder(id = 2L, title = "Cisnienie", categoryName = "MEASUREMENT", timeLabel = "07:00", date = "2025-05-10"),
            Reminder(id = 3L, title = "Spacer", categoryName = "OTHER", timeLabel = "18:00", date = "2025-05-11")
        )
        every { repository.getAllReminders() } returns flowOf(entities)

        val vm = CalendarViewModel(repository)
        val job = launch { vm.events.collect() }
        advanceUntilIdle()

        assertEquals(emptyMap<LocalDate, List<CalendarEvent>>(), vm.events.value)

        job.cancel()
    }

    @Test
    fun eventsFlow_passesTheAllDayFlagToTheEvent() = runTest(dispatcher) {
        val entities = listOf(
            Reminder(id = 1L, title = "Urodziny", categoryName = "BIRTHDAY", timeLabel = "00:00", date = "2025-05-10", allDay = true),
            Reminder(id = 2L, title = "Lekarz", categoryName = "DOCTOR", timeLabel = "09:00", date = "2025-05-10")
        )
        every { repository.getAllReminders() } returns flowOf(entities)

        val vm = CalendarViewModel(repository)
        val job = launch { vm.events.collect() }
        advanceUntilIdle()

        val byTitle = vm.events.value.getValue(LocalDate.of(2025, 5, 10)).associateBy { it.title }
        assertEquals(true, byTitle.getValue("Urodziny").allDay)
        assertEquals(false, byTitle.getValue("Lekarz").allDay)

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

    @Test
    fun isRefreshing_isOffAtTheStart() = runTest(dispatcher) {
        val vm = CalendarViewModel(repository)

        assertFalse(vm.isRefreshing.value)
    }

    @Test
    fun pullToRefresh_downloadsTheWeekOfTheGivenMonday() = runTest(dispatcher) {
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } returns Unit
        val vm = CalendarViewModel(repository)

        vm.pullToRefresh(LocalDate.of(2025, 5, 19))
        advanceUntilIdle()

        coVerify(exactly = 1) {
            repository.fetchAndSyncRemindersForRange(
                LocalDate.of(2025, 5, 19),
                LocalDate.of(2025, 5, 25)
            )
        }
    }

    @Test
    fun pullToRefresh_instantDownload_stillShowsTheSpinnerBriefly() = runTest(dispatcher) {
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } returns Unit
        val vm = CalendarViewModel(repository)

        vm.pullToRefresh(LocalDate.of(2025, 5, 12))
        runCurrent()
        assertTrue(vm.isRefreshing.value)

        advanceTimeBy(400)
        runCurrent()
        assertTrue(vm.isRefreshing.value)

        advanceTimeBy(200)
        runCurrent()
        assertFalse(vm.isRefreshing.value)
    }

    @Test
    fun pullToRefresh_showsTheSpinnerWhileTheDownloadRuns() = runTest(dispatcher) {
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } coAnswers { delay(100) }
        val vm = CalendarViewModel(repository)

        vm.pullToRefresh(LocalDate.of(2025, 5, 12))
        runCurrent()

        assertTrue(vm.isRefreshing.value)
    }

    @Test
    fun pullToRefresh_hidesTheSpinnerWhenTheDownloadIsOver() = runTest(dispatcher) {
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } coAnswers { delay(100) }
        val vm = CalendarViewModel(repository)

        vm.pullToRefresh(LocalDate.of(2025, 5, 12))
        advanceUntilIdle()

        assertFalse(vm.isRefreshing.value)
    }

    @Test
    fun loadEventsForWeek_isQuiet_noSpinner() = runTest(dispatcher) {
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } coAnswers { delay(100) }
        val vm = CalendarViewModel(repository)

        vm.loadEventsForWeek(LocalDate.of(2025, 5, 12))
        runCurrent()

        assertFalse(vm.isRefreshing.value)
        advanceUntilIdle()
        assertFalse(vm.isRefreshing.value)
    }

    @Test
    fun pullToRefresh_canBeDoneAgainAfterTheFirstOneEnded() = runTest(dispatcher) {
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } coAnswers { delay(100) }
        val vm = CalendarViewModel(repository)
        vm.pullToRefresh(LocalDate.of(2025, 5, 12))
        advanceUntilIdle()

        vm.pullToRefresh(LocalDate.of(2025, 5, 19))
        runCurrent()

        assertTrue(vm.isRefreshing.value)
        advanceUntilIdle()
        assertFalse(vm.isRefreshing.value)
    }

    @Test
    fun loadEventsForWeek_aDayInTheMiddleOfTheWeek_stillDownloadsTheWholeWeek() = runTest(dispatcher) {
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } returns Unit
        val vm = CalendarViewModel(repository)

        // A Wednesday, not the Monday the name of the function suggests
        vm.loadEventsForWeek(LocalDate.of(2025, 5, 14))
        advanceUntilIdle()

        coVerify(exactly = 1) {
            repository.fetchAndSyncRemindersForRange(LocalDate.of(2025, 5, 12), LocalDate.of(2025, 5, 18))
        }
    }

    @Test
    fun pullToRefresh_aDayInTheMiddleOfTheWeek_stillDownloadsTheWholeWeek() = runTest(dispatcher) {
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } returns Unit
        val vm = CalendarViewModel(repository)

        vm.pullToRefresh(LocalDate.of(2025, 5, 18))
        advanceUntilIdle()

        // A Sunday belongs to the week that is ending
        coVerify(exactly = 1) {
            repository.fetchAndSyncRemindersForRange(LocalDate.of(2025, 5, 12), LocalDate.of(2025, 5, 18))
        }
    }

    @Test
    fun pullToRefresh_slowDownload_hidesTheSpinnerAfterTwoSeconds() = runTest(dispatcher) {
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } coAnswers { delay(60_000) }
        val vm = CalendarViewModel(repository)

        vm.pullToRefresh(LocalDate.of(2025, 5, 12))
        advanceTimeBy(1_900)
        runCurrent()
        assertTrue(vm.isRefreshing.value)

        advanceTimeBy(200)
        runCurrent()
        assertFalse(vm.isRefreshing.value)
    }

    @Test
    fun pullToRefresh_slowDownload_keepsDownloadingAfterTheSpinnerIsGone() = runTest(dispatcher) {
        var finished = false
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } coAnswers {
            delay(5_000)
            finished = true
        }
        val vm = CalendarViewModel(repository)

        vm.pullToRefresh(LocalDate.of(2025, 5, 12))
        advanceTimeBy(2_100)
        runCurrent()
        assertFalse(vm.isRefreshing.value)
        assertFalse(finished)

        advanceUntilIdle()
        assertTrue(finished)
    }

    @Test
    fun pullToRefresh_slowDownload_canBeDoneAgainAfterTheSpinnerIsGone() = runTest(dispatcher) {
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } coAnswers { delay(60_000) }
        val vm = CalendarViewModel(repository)
        vm.pullToRefresh(LocalDate.of(2025, 5, 12))
        advanceTimeBy(2_100)
        runCurrent()

        vm.pullToRefresh(LocalDate.of(2025, 5, 19))
        runCurrent()

        assertTrue(vm.isRefreshing.value)
    }

    @Test
    fun loadEventsForWeek_weekAcrossTheNewYear_downloadsItInOneRange() = runTest(dispatcher) {
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } returns Unit
        val vm = CalendarViewModel(repository)

        vm.loadEventsForWeek(LocalDate.of(2025, 12, 29))
        advanceUntilIdle()

        coVerify(exactly = 1) {
            repository.fetchAndSyncRemindersForRange(LocalDate.of(2025, 12, 29), LocalDate.of(2026, 1, 4))
        }
    }
}
