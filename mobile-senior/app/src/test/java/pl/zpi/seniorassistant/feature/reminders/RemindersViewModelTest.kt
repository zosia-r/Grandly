package pl.zpi.seniorassistant.feature.reminders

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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import pl.zpi.seniorassistant.data.database.ReminderEntity
import pl.zpi.seniorassistant.data.repository.RemindersRepository
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class RemindersViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = mockk<RemindersRepository>()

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
    fun remindersFlow_showsAllCategories_sortsByTime_andMarksFirstUndoneAsNext() = runTest(dispatcher) {
        val todayStr = LocalDate.now().toString()
        val entities = listOf(
            ReminderEntity(id = 1L, title = "Leki wieczor", categoryName = "MEDICATION", timeLabel = "20:00", date = todayStr, rule = null, isDone = false),
            ReminderEntity(id = 2L, title = "Wizyta", categoryName = "DOCTOR", timeLabel = "10:00", date = todayStr, rule = null, isDone = false),
            ReminderEntity(id = 3L, title = "Leki rano", categoryName = "MEDICATION", timeLabel = "08:00", date = todayStr, rule = null, isDone = false),
            ReminderEntity(id = 4L, title = "Urodziny", categoryName = "BIRTHDAY", timeLabel = "12:00", date = todayStr, rule = null, isDone = false),
            ReminderEntity(id = 5L, title = "Pomiar cisnienia", categoryName = "MEASUREMENT", timeLabel = "06:00", date = todayStr, rule = null, isDone = true)
        )

        every { repository.getAllReminders() } returns flowOf(entities)

        val vm = RemindersViewModel(repository)

        val job = launch { vm.reminders.collect() }
        advanceUntilIdle()

        val reminders = vm.reminders.value

        // Wszystkie pięć pozycji, także wizyta (DOCTOR) i urodziny (BIRTHDAY), posortowane po godzinie
        assertEquals(5, reminders.size)
        assertEquals(listOf(5L, 3L, 2L, 4L, 1L), reminders.map { it.id })
        assertEquals(listOf("06:00", "08:00", "10:00", "12:00", "20:00"), reminders.map { it.timeStr })
        assertEquals(
            listOf(
                ReminderCategory.MEASUREMENT,
                ReminderCategory.MEDICATION,
                ReminderCategory.DOCTOR,
                ReminderCategory.BIRTHDAY,
                ReminderCategory.MEDICATION
            ),
            reminders.map { it.category }
        )

        // Pierwsza wykonana pozycja nie jest "następna"
        assertTrue(reminders[0].isDone)
        assertFalse(reminders[0].isNext)

        // Następna jest pierwsza niewykonana (08:00), reszta niewykonanych nie jest oznaczona
        assertFalse(reminders[1].isDone)
        assertTrue(reminders[1].isNext)
        assertEquals(1, reminders.count { it.isNext })
        assertFalse(reminders[2].isNext)
        assertFalse(reminders[3].isNext)
        assertFalse(reminders[4].isNext)

        job.cancel()
    }

    @Test
    fun addReminder_invokesRepositoryWithFormattedData() = runTest(dispatcher) {
        coEvery {
            repository.addReminder(any(), any(), any(), any(), any())
        } returns Unit

        val vm = RemindersViewModel(repository)

        vm.addReminder(
            title = "Aspiryna",
            category = ReminderCategory.MEDICATION,
            timeLabel = "09:30",
            reccurrenceType = RecurrenceType.DAILY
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
    fun toggleTaskDone_invertsCurrentStatusAndInvokesRepository() = runTest(dispatcher) {
        coEvery { repository.toggleTaskCompletion(10L, true) } returns Unit

        val vm = RemindersViewModel(repository)

        vm.toggleTaskDone(10L, false)
        advanceUntilIdle()

        coVerify(exactly = 1) { repository.toggleTaskCompletion(10L, true) }
    }

    @Test
    fun deleteReminder_invokesRepository() = runTest(dispatcher) {
        coEvery { repository.deleteReminder(15L) } returns Unit

        val vm = RemindersViewModel(repository)

        vm.deleteReminder(15L)
        advanceUntilIdle()

        coVerify(exactly = 1) { repository.deleteReminder(15L) }
    }
}
