package pl.zpi.seniorassistant.data.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class ReminderDaoUnitTest {

    private lateinit var database: AppDatabase
    private lateinit var reminderDao: ReminderDao

    @Before
    fun createDb() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        reminderDao = database.reminderDao()
    }

    @After
    @Throws(IOException::class)
    fun closeDb() {
        database.close()
    }

    @Test
    fun insertAndGetAllReminders_returnsOrderedByDateAndAppliesPendingDeleteFilter() = runTest {
        val entity1 = ReminderEntity(
            title = "Aspiryna",
            categoryName = "MEDICATION",
            timeLabel = "08:00",
            date = "2025-05-10",
            rule = null
        )
        val entity2 = ReminderEntity(
            title = "Ciśnienie",
            categoryName = "MEASUREMENT",
            timeLabel = "12:00",
            date = "2025-05-09",
            rule = null
        )

        reminderDao.insertReminder(entity1)
        reminderDao.insertReminder(entity2)

        val reminders = reminderDao.getAllReminders().first()

        assertEquals(2, reminders.size)
        assertEquals("Ciśnienie", reminders[0].title)
        assertEquals("Aspiryna", reminders[1].title)
    }

    @Test
    fun getReminderById_returnsCorrectEntity() = runTest {
        val entity = ReminderEntity(
            title = "Leki",
            categoryName = "MEDICATION",
            timeLabel = "09:00",
            date = "2025-05-10"
        )
        val id = reminderDao.insertReminder(entity)

        val fetched = reminderDao.getReminderById(id)
        assertNotNull(fetched)
        assertEquals("Leki", fetched?.title)

        val nonExistent = reminderDao.getReminderById(999L)
        assertNull(nonExistent)
    }

    @Test
    fun updateTaskCompletion_updatesIsDoneAndSetsIsSyncedToFalse() = runTest {
        val entity = ReminderEntity(
            title = "Leki",
            categoryName = "MEDICATION",
            timeLabel = "09:00",
            date = "2025-05-10",
            isDone = false,
            isSynced = true
        )
        val id = reminderDao.insertReminder(entity)

        reminderDao.updateTaskCompletion(id, true)

        val updated = reminderDao.getReminderById(id)
        assertNotNull(updated)
        assertTrue(updated!!.isDone)
        assertFalse(updated.isSynced)
    }

    @Test
    fun markForDelete_setsPendingDeleteTrueAndHidesFromGetAll() = runTest {
        val entity = ReminderEntity(
            title = "Pomiar",
            categoryName = "MEASUREMENT",
            timeLabel = "18:00",
            date = "2025-05-10"
        )
        val id = reminderDao.insertReminder(entity)

        reminderDao.markForDelete(id)

        val reminders = reminderDao.getAllReminders().first()
        assertTrue(reminders.isEmpty())

        val pending = reminderDao.getPendingDeleteReminders()
        assertEquals(1, pending.size)
        assertEquals(id, pending[0].id)
    }

    @Test
    fun deleteReminderDirectly_removesEntityFromDatabase() = runTest {
        val entity = ReminderEntity(
            title = "Pomiar",
            categoryName = "MEASUREMENT",
            timeLabel = "18:00",
            date = "2025-05-10"
        )
        val id = reminderDao.insertReminder(entity)

        reminderDao.deleteReminderDirectly(id)

        val reminders = reminderDao.getAllReminders().first()
        assertTrue(reminders.isEmpty())
    }

    @Test
    fun replaceRemindersForRange_deletesSyncedAndInsertsNew() = runTest {
        val syncedOld = ReminderEntity(
            title = "Old Synced",
            categoryName = "MEDICATION",
            timeLabel = "08:00",
            date = "2025-05-10",
            isSynced = true
        )
        val unsyncedLocal = ReminderEntity(
            title = "Local Unsynced",
            categoryName = "MEDICATION",
            timeLabel = "09:00",
            date = "2025-05-10",
            isSynced = false
        )
        reminderDao.insertReminder(syncedOld)
        reminderDao.insertReminder(unsyncedLocal)

        val newRemote = listOf(
            ReminderEntity(
                remoteId = "uuid-1",
                title = "New Remote",
                categoryName = "MEDICATION",
                timeLabel = "10:00",
                date = "2025-05-10",
                isSynced = true
            )
        )

        reminderDao.replaceRemindersForRange("2025-05-01", "2025-05-15", newRemote)

        val reminders = reminderDao.getAllReminders().first()
        assertEquals(2, reminders.size)
        assertTrue(reminders.any { it.title == "Local Unsynced" })
        assertTrue(reminders.any { it.title == "New Remote" })
        assertFalse(reminders.any { it.title == "Old Synced" })
    }

    @Test
    fun getUnsyncedReminders_returnsOnlyUnsyncedNotPendingDelete() = runTest {
        val unsynced = ReminderEntity(
            title = "A",
            categoryName = "MEDICATION",
            timeLabel = "08:00",
            date = "2025-05-10",
            isSynced = false,
            pendingDelete = false
        )
        val synced = ReminderEntity(
            title = "B",
            categoryName = "MEDICATION",
            timeLabel = "09:00",
            date = "2025-05-10",
            isSynced = true,
            pendingDelete = false
        )
        val pendingDelete = ReminderEntity(
            title = "C",
            categoryName = "MEDICATION",
            timeLabel = "10:00",
            date = "2025-05-10",
            isSynced = false,
            pendingDelete = true
        )

        reminderDao.insertReminder(unsynced)
        reminderDao.insertReminder(synced)
        reminderDao.insertReminder(pendingDelete)

        val list = reminderDao.getUnsyncedReminders()
        assertEquals(1, list.size)
        assertEquals("A", list[0].title)
    }
}
