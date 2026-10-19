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

@OptIn(ExperimentalCoroutinesApi::class)
class RemindersViewModelTest {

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
    fun remindersFlow_filtersDoctorAndBirthday_sortsByTime_andMarksFirstUndoneAsNext() = runTest(dispatcher) {
        val entities = listOf(
            ReminderEntity(1L, "Leki wieczor", "MEDICATION", "20:00", "2025-01-01", null, false),
            ReminderEntity(2L, "Wizyta", "DOCTOR", "10:00", "2025-01-01", null, false),
            ReminderEntity(3L, "Leki rano", "MEDICATION", "08:00", "2025-01-01", null, false),
            ReminderEntity(4L, "Urodziny", "BIRTHDAY", "12:00", "2025-01-01", null, false),
            ReminderEntity(5L, "Pomiar cisnienia", "MEASUREMENT", "06:00", "2025-01-01", null, true)
        )

        every { repository.getAllReminders() } returns flowOf(entities)

        val vm = RemindersViewModel(repository)

        val job = launch { vm.reminders.collect() }
        advanceUntilIdle()

        val reminders = vm.reminders.value

        assertEquals(3, reminders.size)

        assertEquals(5L, reminders[0].id)
        assertEquals("06:00", reminders[0].timeStr)
        assertTrue(reminders[0].isDone)
        assertFalse(reminders[0].isNext)

        assertEquals(3L, reminders[1].id)
        assertEquals("08:00", reminders[1].timeStr)
        assertFalse(reminders[1].isDone)
        assertTrue(reminders[1].isNext)

        assertEquals(1L, reminders[2].id)
        assertEquals("20:00", reminders[2].timeStr)
        assertFalse(reminders[2].isDone)
        assertFalse(reminders[2].isNext)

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
