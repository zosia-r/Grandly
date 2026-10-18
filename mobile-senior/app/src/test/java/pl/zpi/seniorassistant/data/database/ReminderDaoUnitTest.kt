package pl.zpi.seniorassistant.data.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun insertAndGetAllReminders_returnsOrderedByIdDesc() = runTest {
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
            date = "2025-05-10",
            rule = null
        )

        val id1 = reminderDao.insertReminder(entity1)
        val id2 = reminderDao.insertReminder(entity2)

        val reminders = reminderDao.getAllReminders().first()

        assertEquals(2, reminders.size)
        assertEquals(id2, reminders[0].id)
        assertEquals("Ciśnienie", reminders[0].title)
        assertEquals(id1, reminders[1].id)
        assertEquals("Aspiryna", reminders[1].title)
    }

    @Test
    fun updateTaskCompletion_updatesIsDoneField() = runTest {
        val entity = ReminderEntity(
            title = "Leki",
            categoryName = "MEDICATION",
            timeLabel = "09:00",
            date = "2025-05-10",
            rule = null,
            isDone = false
        )
        val id = reminderDao.insertReminder(entity)

        var reminders = reminderDao.getAllReminders().first()
        assertFalse(reminders[0].isDone)

        reminderDao.updateTaskCompletion(id, true)

        reminders = reminderDao.getAllReminders().first()
        assertTrue(reminders[0].isDone)
    }

    @Test
    fun deleteReminder_removesEntityFromDatabase() = runTest {
        val entity = ReminderEntity(
            title = "Pomiar",
            categoryName = "MEASUREMENT",
            timeLabel = "18:00",
            date = "2025-05-10",
            rule = null
        )
        val id = reminderDao.insertReminder(entity)

        var reminders = reminderDao.getAllReminders().first()
        assertEquals(1, reminders.size)

        reminderDao.deleteReminder(id)

        reminders = reminderDao.getAllReminders().first()
        assertTrue(reminders.isEmpty())
    }
}
