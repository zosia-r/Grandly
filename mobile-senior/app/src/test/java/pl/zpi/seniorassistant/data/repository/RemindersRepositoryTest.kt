package pl.zpi.seniorassistant.data.repository

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import pl.zpi.seniorassistant.core.network.BackendApiService
import pl.zpi.seniorassistant.data.database.ReminderDao
import pl.zpi.seniorassistant.data.database.ReminderEntity

class RemindersRepositoryTest {

    private val apiService = mockk<BackendApiService>()
    private val reminderDao = mockk<ReminderDao>()
    private val repository = RemindersRepository(apiService, reminderDao)

    @Test
    fun getAllReminders_delegatesToDao() = runTest {
        val list = listOf(
            ReminderEntity(1L, "Aspiryna", "MEDICATION", "08:00", "2025-01-01", null, false)
        )
        every { reminderDao.getAllReminders() } returns flowOf(list)

        val result = repository.getAllReminders().first()

        assertEquals(list, result)
        coVerify(exactly = 1) { reminderDao.getAllReminders() }
    }

    @Test
    fun addReminder_createsEntityAndInsertsToDao() = runTest {
        val slot = slot<ReminderEntity>()
        coEvery { reminderDao.insertReminder(capture(slot)) } returns 1L

        repository.addReminder(
            title = "Aspiryna",
            categoryName = "MEDICATION",
            timeLabel = "08:00",
            date = "2025-01-01",
            rule = "FREQ=DAILY"
        )

        coVerify(exactly = 1) { reminderDao.insertReminder(any()) }
        val captured = slot.captured
        assertEquals("Aspiryna", captured.title)
        assertEquals("MEDICATION", captured.categoryName)
        assertEquals("08:00", captured.timeLabel)
        assertEquals("2025-01-01", captured.date)
        assertEquals("FREQ=DAILY", captured.rule)
        assertFalse(captured.isDone)
    }

    @Test
    fun toggleTaskCompletion_updatesDao() = runTest {
        coEvery { reminderDao.updateTaskCompletion(5L, true) } returns Unit

        repository.toggleTaskCompletion(5L, true)

        coVerify(exactly = 1) { reminderDao.updateTaskCompletion(5L, true) }
    }

    @Test
    fun deleteReminder_deletesFromDao() = runTest {
        coEvery { reminderDao.deleteReminder(3L) } returns Unit

        repository.deleteReminder(3L)

        coVerify(exactly = 1) { reminderDao.deleteReminder(3L) }
    }
}
