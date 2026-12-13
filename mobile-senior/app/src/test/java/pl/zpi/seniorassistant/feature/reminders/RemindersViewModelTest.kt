package pl.zpi.seniorassistant.feature.reminders

import pl.zpi.seniorassistant.ui.components.ReminderCategory
import java.time.DayOfWeek
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.delay
import io.mockk.slot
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import pl.zpi.seniorassistant.data.model.Reminder
import pl.zpi.seniorassistant.data.repository.RemindersRepository
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class RemindersViewModelTest {

    private class MutableClock(var now: Instant, private val zoneId: ZoneId = ZoneOffset.UTC) : Clock() {
        override fun getZone(): ZoneId = zoneId
        override fun withZone(zone: ZoneId): Clock = MutableClock(now, zone)
        override fun instant(): Instant = now
    }

    private val dispatcher = StandardTestDispatcher()
    private val repository = mockk<RemindersRepository>()
    private val clock = MutableClock(Instant.parse("2025-05-12T05:00:00Z"))
    private val today = "2025-05-12"

    private fun entity(
        id: Long,
        title: String,
        category: String,
        time: String,
        done: Boolean = false,
        grace: Int? = null,
        allDay: Boolean = false
    ) = Reminder(
        id = id,
        remoteId = "r$id",
        originalScheduledAt = "${today}T$time:00Z",
        scheduledAt = "${today}T$time:00Z",
        title = title,
        categoryName = category,
        timeLabel = time,
        date = today,
        isDone = done,
        allDay = allDay,
        graceMinutes = grace
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { repository.getAllReminders() } returns flowOf(emptyList())
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } returns Unit
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun isLoading_untilDatabaseDeliversTheFirstList() = runTest(dispatcher) {
        val database = kotlinx.coroutines.flow.MutableSharedFlow<List<Reminder>>()
        every { repository.getAllReminders() } returns database
        val vm = RemindersViewModel(repository, clock)

        val job = launch { vm.isLoading.collect() }
        runCurrent()
        assertTrue(vm.isLoading.value)

        database.emit(emptyList())
        runCurrent()
        assertFalse(vm.isLoading.value)
        assertTrue(vm.reminders.value.isEmpty())

        job.cancel()
    }

    @Test
    fun remindersFlow_showsAllCategories_sortsByTime_dropsDone_andMarksTheFirstUpcomingAsNext() = runTest(dispatcher) {
        val entities = listOf(
            entity(1L, "Leki wieczor", "MEDICATION", "20:00"),
            entity(2L, "Wizyta", "DOCTOR", "10:00"),
            entity(3L, "Leki rano", "MEDICATION", "08:00"),
            entity(4L, "Urodziny", "BIRTHDAY", "12:00"),
            entity(5L, "Pomiar cisnienia", "MEASUREMENT", "06:00", done = true)
        )
        every { repository.getAllReminders() } returns flowOf(entities)
        val vm = RemindersViewModel(repository, clock)

        val job = launch { vm.reminders.collect() }
        runCurrent()

        val reminders = vm.reminders.value
        assertEquals(listOf(3L, 2L, 4L, 1L), reminders.map { it.id })
        assertEquals(listOf("08:00", "10:00", "12:00", "20:00"), reminders.map { it.timeStr })
        assertEquals(
            listOf(
                ReminderCategory.MEDICATION,
                ReminderCategory.DOCTOR,
                ReminderCategory.BIRTHDAY,
                ReminderCategory.MEDICATION
            ),
            reminders.map { it.category }
        )
        assertEquals(listOf(true, false, false, false), reminders.map { it.isNext })
        assertTrue(reminders.none { it.isDone })

        job.cancel()
    }

    @Test
    fun remindersFlow_passesTheAllDayFlagToTheItem() = runTest(dispatcher) {
        val entities = listOf(
            entity(1L, "Urodziny", "BIRTHDAY", "00:00", allDay = true),
            entity(2L, "Leki", "MEDICATION", "08:00")
        )
        every { repository.getAllReminders() } returns flowOf(entities)
        val vm = RemindersViewModel(repository, clock)
        val job = launch { vm.reminders.collect() }
        runCurrent()

        val byId = vm.reminders.value.associateBy { it.id }
        assertTrue(byId.getValue(1L).allDay)
        assertFalse(byId.getValue(2L).allDay)

        job.cancel()
    }

    @Test
    fun remindersFlow_usesTheTimeOfTheClock() = runTest(dispatcher) {
        every { repository.getAllReminders() } returns flowOf(
            listOf(entity(1L, "Leki", "MEDICATION", "08:00", grace = 30))
        )
        clock.now = Instant.parse("2025-05-12T08:31:00Z")
        val vm = RemindersViewModel(repository, clock)
        val job = launch { vm.reminders.collect() }
        runCurrent()

        assertTrue(vm.reminders.value.single().isMissed)

        job.cancel()
    }

    @Test
    fun remindersFlow_showsTheDayOfTheClock() = runTest(dispatcher) {
        every { repository.getAllReminders() } returns flowOf(
            listOf(
                entity(1L, "Wczoraj", "MEDICATION", "08:00"),
                entity(2L, "Dzisiaj", "MEDICATION", "09:00")
                    .copy(date = "2025-05-13", scheduledAt = "2025-05-13T09:00:00Z")
            )
        )
        clock.now = Instant.parse("2025-05-13T07:00:00Z")
        val vm = RemindersViewModel(repository, clock)
        val job = launch { vm.reminders.collect() }
        runCurrent()

        assertEquals(listOf(2L), vm.reminders.value.map { it.id })

        job.cancel()
    }

    @Test
    fun remindersFlow_recalculatesEveryMinute_withoutAnyChangeInTheDatabase() = runTest(dispatcher) {
        every { repository.getAllReminders() } returns flowOf(
            listOf(entity(1L, "Leki", "MEDICATION", "08:00", grace = 30))
        )
        clock.now = Instant.parse("2025-05-12T08:20:00Z")
        val vm = RemindersViewModel(repository, clock)
        val job = launch { vm.reminders.collect() }
        runCurrent()
        assertFalse(vm.reminders.value.single().isMissed)

        clock.now = Instant.parse("2025-05-12T08:31:00Z")
        advanceTimeBy(60_000)
        runCurrent()

        assertTrue(vm.reminders.value.single().isMissed)

        job.cancel()
    }

    @Test
    fun remindersFlow_doesNotRecalculateBeforeAMinutePasses() = runTest(dispatcher) {
        every { repository.getAllReminders() } returns flowOf(
            listOf(entity(1L, "Leki", "MEDICATION", "08:00", grace = 30))
        )
        clock.now = Instant.parse("2025-05-12T08:20:00Z")
        val vm = RemindersViewModel(repository, clock)
        val job = launch { vm.reminders.collect() }
        runCurrent()

        clock.now = Instant.parse("2025-05-12T08:31:00Z")
        advanceTimeBy(59_999)
        runCurrent()

        assertFalse(vm.reminders.value.single().isMissed)

        job.cancel()
    }

    @Test
    fun remindersFlow_movesTheHighlightToTheNextReminderAfterFifteenMinutes() = runTest(dispatcher) {
        every { repository.getAllReminders() } returns flowOf(
            listOf(
                entity(1L, "Leki", "MEDICATION", "08:00"),
                entity(2L, "Wizyta", "DOCTOR", "09:00")
            )
        )
        clock.now = Instant.parse("2025-05-12T08:10:00Z")
        val vm = RemindersViewModel(repository, clock)
        val job = launch { vm.reminders.collect() }
        runCurrent()
        assertEquals(1L, vm.reminders.value.single { it.isNext }.id)

        clock.now = Instant.parse("2025-05-12T08:16:00Z")
        advanceTimeBy(60_000)
        runCurrent()

        assertEquals(2L, vm.reminders.value.single { it.isNext }.id)

        job.cancel()
    }

    @Test
    fun addReminder_invokesRepositoryWithFormattedData() = runTest(dispatcher) {
        coEvery {
            repository.addReminder(any(), any(), any(), any(), any())
        } returns Unit

        val vm = RemindersViewModel(repository, clock)

        vm.addReminder(
            title = "Aspiryna",
            category = ReminderCategory.MEDICATION,
            timeLabel = "09:30",
            recurrence = RecurrenceType.DAILY
        )
        advanceUntilIdle()

        coVerify(exactly = 1) {
            repository.addReminder(
                title = "Aspiryna",
                categoryName = "MEDICATION",
                timeLabel = "09:30",
                date = any(),
                rule = "FREQ=DAILY"
            )
        }
    }

    @Test
    fun toggleTaskDone_notDoneYet_marksItDone() = runTest(dispatcher) {
        coEvery { repository.markDone(10L, any()) } returns Unit

        val vm = RemindersViewModel(repository, clock)

        vm.toggleTaskDone(10L, false)
        advanceUntilIdle()

        coVerify(exactly = 1) { repository.markDone(10L, any()) }
    }

    @Test
    fun toggleTaskDone_alreadyDone_doesNothingBecauseTheBackendCannotUndo() = runTest(dispatcher) {
        val vm = RemindersViewModel(repository, clock)

        vm.toggleTaskDone(10L, true)
        advanceUntilIdle()

        coVerify(exactly = 0) { repository.markDone(any(), any()) }
    }

    @Test
    fun deleteReminder_invokesRepository() = runTest(dispatcher) {
        coEvery { repository.deleteReminder(15L) } returns Unit

        val vm = RemindersViewModel(repository, clock)

        vm.deleteReminder(15L)
        advanceUntilIdle()

        coVerify(exactly = 1) { repository.deleteReminder(15L) }
    }

    @Test
    fun creatingTheViewModel_doesNotDownloadAnything() = runTest(dispatcher) {
        RemindersViewModel(repository, clock)
        advanceUntilIdle()

        coVerify(exactly = 0) { repository.fetchAndSyncRemindersForRange(any(), any()) }
    }

    @Test
    fun isRefreshing_isOffAtTheStart() = runTest(dispatcher) {
        val vm = RemindersViewModel(repository, clock)

        assertFalse(vm.isRefreshing.value)
    }

    @Test
    fun refreshCurrentWeek_downloadsTheCurrentWeekFromMondayToSunday() = runTest(dispatcher) {
        val monday = slot<LocalDate>()
        val sunday = slot<LocalDate>()
        coEvery { repository.fetchAndSyncRemindersForRange(capture(monday), capture(sunday)) } returns Unit
        val vm = RemindersViewModel(repository, clock)

        vm.refreshCurrentWeek()
        advanceUntilIdle()

        assertEquals(DayOfWeek.MONDAY, monday.captured.dayOfWeek)
        assertEquals(monday.captured.plusDays(6), sunday.captured)
        assertTrue(!LocalDate.now().isBefore(monday.captured))
        assertTrue(!LocalDate.now().isAfter(sunday.captured))
    }

    @Test
    fun refreshCurrentWeek_isQuiet_noSpinner() = runTest(dispatcher) {
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } coAnswers { delay(100) }
        val vm = RemindersViewModel(repository, clock)

        vm.refreshCurrentWeek()
        runCurrent()

        // The download is still running, yet nothing is shown
        assertFalse(vm.isRefreshing.value)
        advanceUntilIdle()
        assertFalse(vm.isRefreshing.value)
    }

    @Test
    fun pullToRefresh_instantDownload_stillShowsTheSpinnerBriefly() = runTest(dispatcher) {
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } returns Unit
        val vm = RemindersViewModel(repository, clock)

        vm.pullToRefresh()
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
        val vm = RemindersViewModel(repository, clock)

        vm.pullToRefresh()
        runCurrent()

        assertTrue(vm.isRefreshing.value)
    }

    @Test
    fun pullToRefresh_hidesTheSpinnerWhenTheDownloadIsOver() = runTest(dispatcher) {
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } coAnswers { delay(100) }
        val vm = RemindersViewModel(repository, clock)

        vm.pullToRefresh()
        advanceUntilIdle()

        assertFalse(vm.isRefreshing.value)
    }

    @Test
    fun pullToRefresh_downloadsTheCurrentWeek() = runTest(dispatcher) {
        val monday = slot<LocalDate>()
        val sunday = slot<LocalDate>()
        coEvery { repository.fetchAndSyncRemindersForRange(capture(monday), capture(sunday)) } returns Unit
        val vm = RemindersViewModel(repository, clock)

        vm.pullToRefresh()
        advanceUntilIdle()

        assertEquals(DayOfWeek.MONDAY, monday.captured.dayOfWeek)
        assertEquals(monday.captured.plusDays(6), sunday.captured)
        coVerify(exactly = 1) { repository.fetchAndSyncRemindersForRange(any(), any()) }
    }

    @Test
    fun pullToRefresh_slowDownload_hidesTheSpinnerAfterTwoSeconds() = runTest(dispatcher) {
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } coAnswers { delay(60_000) }
        val vm = RemindersViewModel(repository, clock)

        vm.pullToRefresh()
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
        val vm = RemindersViewModel(repository, clock)

        vm.pullToRefresh()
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
        val vm = RemindersViewModel(repository, clock)
        vm.pullToRefresh()
        advanceTimeBy(2_100)
        runCurrent()

        vm.pullToRefresh()
        runCurrent()

        assertTrue(vm.isRefreshing.value)
    }

    @Test
    fun pullToRefresh_canBeDoneAgainAfterTheFirstOneEnded() = runTest(dispatcher) {
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } coAnswers { delay(100) }
        val vm = RemindersViewModel(repository, clock)
        vm.pullToRefresh()
        advanceUntilIdle()

        vm.pullToRefresh()
        runCurrent()

        assertTrue(vm.isRefreshing.value)
        advanceUntilIdle()
        assertFalse(vm.isRefreshing.value)
        coVerify(exactly = 2) { repository.fetchAndSyncRemindersForRange(any(), any()) }
    }
}
