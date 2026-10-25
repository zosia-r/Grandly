package pl.zpi.seniorassistant.data.repository

import android.app.AlarmManager
import android.content.Context
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zpi.seniorassistant.core.network.BackendApiService
import pl.zpi.seniorassistant.core.network.CreateReminderRequestDto
import pl.zpi.seniorassistant.core.network.ReminderDto
import pl.zpi.seniorassistant.core.network.UpdateStatusRequestDto
import pl.zpi.seniorassistant.data.database.ReminderDao
import pl.zpi.seniorassistant.data.database.ReminderEntity
import retrofit2.Response
import java.io.IOException
import java.time.LocalDate

class RemindersRepositoryTest {

    private val apiService = mockk<BackendApiService>()
    private val reminderDao = mockk<ReminderDao>()
    private val context = mockk<Context>(relaxed = true) {
        every { getSystemService(Context.ALARM_SERVICE) } returns mockk<AlarmManager>(relaxed = true)
    }
    private val repository = RemindersRepository(apiService, reminderDao, context)

    @Test
    fun getAllReminders_delegatesToDao() = runTest {
        val list = listOf(
            ReminderEntity(
                id = 1L,
                title = "Aspiryna",
                categoryName = "MEDICATION",
                timeLabel = "08:00",
                date = "2025-01-01",
                rule = null,
                isDone = false
            )
        )
        every { reminderDao.getAllReminders() } returns flowOf(list)

        val result = repository.getAllReminders().first()

        assertEquals(list, result)
        coVerify(exactly = 1) { reminderDao.getAllReminders() }
    }

    @Test
    fun fetchAndSyncRemindersForRange_fetchesFromApiAndReplacesInDao() = runTest {
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns emptyList()

        val dtos = listOf(
            ReminderDto(
                id = "uuid-123",
                title = "Leki",
                category = "MEDICATION",
                timeLabel = "08:00",
                date = "2025-05-10",
                rule = null,
                isDone = false
            )
        )
        coEvery { apiService.getRemindersForRange("2025-05-05", "2025-05-11") } returns dtos
        coEvery { reminderDao.replaceRemindersForRange("2025-05-05", "2025-05-11", any()) } returns Unit

        repository.fetchAndSyncRemindersForRange(
            LocalDate.of(2025, 5, 5),
            LocalDate.of(2025, 5, 11)
        )

        coVerify(exactly = 1) { apiService.getRemindersForRange("2025-05-05", "2025-05-11") }
        coVerify(exactly = 1) { reminderDao.replaceRemindersForRange("2025-05-05", "2025-05-11", any()) }
    }

    @Test
    fun fetchAndSyncRemindersForRange_handlesNetworkExceptionGracefully() = runTest {
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns emptyList()
        coEvery { apiService.getRemindersForRange(any(), any()) } throws IOException("No internet")

        repository.fetchAndSyncRemindersForRange(
            LocalDate.of(2025, 5, 5),
            LocalDate.of(2025, 5, 11)
        )

        coVerify(exactly = 1) { apiService.getRemindersForRange("2025-05-05", "2025-05-11") }
        coVerify(exactly = 0) { reminderDao.replaceRemindersForRange(any(), any(), any()) }
    }

    @Test
    fun addReminder_withDailyRule_inserts7LocalEntitiesAndCallsApi() = runTest {
        val slotList = slot<List<ReminderEntity>>()
        coEvery { reminderDao.insertAll(capture(slotList)) } returns Unit
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns emptyList()

        val responseDto = ReminderDto(
            id = "uuid-99",
            title = "Aspiryna",
            category = "MEDICATION",
            timeLabel = "08:00",
            date = "2025-05-12",
            rule = "FREQ=DAILY",
            isDone = false
        )
        coEvery { apiService.createReminder(any()) } returns responseDto
        coEvery { apiService.getRemindersForRange(any(), any()) } returns emptyList()
        coEvery { reminderDao.replaceRemindersForRange(any(), any(), any()) } returns Unit

        repository.addReminder(
            title = "Aspiryna",
            categoryName = "MEDICATION",
            timeLabel = "08:00",
            date = "2025-05-12",
            rule = "FREQ=DAILY"
        )

        coVerify(exactly = 1) { reminderDao.insertAll(any()) }
        val captured = slotList.captured
        assertEquals(7, captured.size)
        assertEquals("2025-05-12", captured[0].date)
        assertEquals("2025-05-18", captured[6].date)

        coVerify(exactly = 1) {
            apiService.createReminder(
                CreateReminderRequestDto(
                    title = "Aspiryna",
                    category = "MEDICATION",
                    timeLabel = "08:00",
                    date = "2025-05-12",
                    rule = "FREQ=DAILY"
                )
            )
        }
    }

    @Test
    fun addReminder_withWeeklyRule_inserts2LocalEntities() = runTest {
        val slotList = slot<List<ReminderEntity>>()
        coEvery { reminderDao.insertAll(capture(slotList)) } returns Unit
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns emptyList()

        coEvery { apiService.createReminder(any()) } throws IOException("Offline")

        repository.addReminder(
            title = "Lekarz",
            categoryName = "DOCTOR",
            timeLabel = "10:00",
            date = "2025-05-12",
            rule = "FREQ=WEEKLY"
        )

        coVerify(exactly = 1) { reminderDao.insertAll(any()) }
        val captured = slotList.captured
        assertEquals(2, captured.size)
        assertEquals("2025-05-12", captured[0].date)
        assertEquals("2025-05-19", captured[1].date)
    }

    @Test
    fun toggleTaskCompletion_updatesDaoAndPushesToApiIfRemoteIdPresent() = runTest {
        coEvery { reminderDao.updateTaskCompletion(5L, true) } returns Unit

        val entity = ReminderEntity(
            id = 5L,
            remoteId = "uuid-5",
            title = "Leki",
            categoryName = "MEDICATION",
            timeLabel = "08:00",
            date = "2025-05-10",
            isDone = true,
            isSynced = false
        )
        coEvery { reminderDao.getUnsyncedReminders() } returns listOf(entity)
        coEvery { apiService.updateReminderStatus("uuid-5", UpdateStatusRequestDto(true)) } returns Response.success(Unit)
        coEvery { reminderDao.insertReminder(any()) } returns 5L

        repository.toggleTaskCompletion(5L, true)

        coVerify(exactly = 1) { reminderDao.updateTaskCompletion(5L, true) }
        coVerify(exactly = 1) { apiService.updateReminderStatus("uuid-5", UpdateStatusRequestDto(true)) }
        coVerify(exactly = 1) { reminderDao.insertReminder(entity.copy(isSynced = true)) }
    }

    @Test
    fun deleteReminder_withoutRemoteId_deletesDirectly() = runTest {
        val entity = ReminderEntity(
            id = 3L,
            remoteId = null,
            title = "Test",
            categoryName = "OTHER",
            timeLabel = "10:00",
            date = "2025-05-10"
        )
        coEvery { reminderDao.getReminderById(3L) } returns entity
        coEvery { reminderDao.deleteReminderDirectly(3L) } returns Unit

        repository.deleteReminder(3L)

        coVerify(exactly = 1) { reminderDao.deleteReminderDirectly(3L) }
    }

    @Test
    fun deleteReminder_withRemoteId_callsApiAndDeletesDirectly() = runTest {
        val entity = ReminderEntity(
            id = 4L,
            remoteId = "uuid-4",
            title = "Test",
            categoryName = "OTHER",
            timeLabel = "10:00",
            date = "2025-05-10"
        )
        coEvery { reminderDao.getReminderById(4L) } returns entity
        coEvery { reminderDao.markForDelete(4L) } returns Unit
        coEvery { apiService.deleteReminder("uuid-4") } returns Response.success(Unit)
        coEvery { reminderDao.deleteReminderDirectly(4L) } returns Unit

        repository.deleteReminder(4L)

        coVerify(exactly = 1) { reminderDao.markForDelete(4L) }
        coVerify(exactly = 1) { apiService.deleteReminder("uuid-4") }
        coVerify(exactly = 1) { reminderDao.deleteReminderDirectly(4L) }
    }

    @Test
    fun syncPendingLocalChanges_syncsDeletesAndUnsyncedItems() = runTest {
        val pendingDelete = ReminderEntity(
            id = 1L,
            remoteId = "uuid-p1",
            title = "P",
            categoryName = "OTHER",
            timeLabel = "10:00",
            date = "2025-05-10",
            pendingDelete = true
        )
        coEvery { reminderDao.getPendingDeleteReminders() } returns listOf(pendingDelete)
        coEvery { apiService.deleteReminder("uuid-p1") } returns Response.success(Unit)
        coEvery { reminderDao.deleteReminderDirectly(1L) } returns Unit

        val unsyncedNew = ReminderEntity(
            id = 2L,
            remoteId = null,
            title = "U1",
            categoryName = "MEDICATION",
            timeLabel = "11:00",
            date = "2025-05-10",
            rule = null,
            isSynced = false
        )
        val unsyncedUpdate = ReminderEntity(
            id = 3L,
            remoteId = "uuid-u2",
            title = "U2",
            categoryName = "MEDICATION",
            timeLabel = "12:00",
            date = "2025-05-10",
            isDone = true,
            isSynced = false
        )
        coEvery { reminderDao.getUnsyncedReminders() } returns listOf(unsyncedNew, unsyncedUpdate)

        val createdDto = ReminderDto("uuid-new-2", "U1", "MEDICATION", "11:00", "2025-05-10")
        coEvery { apiService.createReminder(any()) } returns createdDto
        coEvery { apiService.updateReminderStatus("uuid-u2", UpdateStatusRequestDto(true)) } returns Response.success(Unit)
        coEvery { reminderDao.insertReminder(any()) } returns 1L

        repository.syncPendingLocalChanges()

        coVerify(exactly = 1) { apiService.deleteReminder("uuid-p1") }
        coVerify(exactly = 1) { apiService.createReminder(any()) }
        coVerify(exactly = 1) { apiService.updateReminderStatus("uuid-u2", UpdateStatusRequestDto(true)) }
    }
}
