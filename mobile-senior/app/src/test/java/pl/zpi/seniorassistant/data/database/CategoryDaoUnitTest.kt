package pl.zpi.seniorassistant.data.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class CategoryDaoUnitTest {

    private lateinit var database: AppDatabase
    private lateinit var categoryDao: CategoryDao

    @Before
    fun createDb() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        categoryDao = database.categoryDao()
    }

    @After
    fun closeDb() {
        database.close()
    }

    private fun category(code: String, id: String = "id-$code", grace: Int? = null, allDay: Boolean = false) =
        CategoryEntity(code = code, id = id, graceMinutes = grace, allDay = allDay)

    @Test
    fun getAllCategories_emptyDatabase_returnsEmptyList() = runTest {
        assertTrue(categoryDao.getAllCategories().isEmpty())
    }

    @Test
    fun insertAllCategories_savesEveryField() = runTest {
        categoryDao.insertAllCategories(
            listOf(
                category("MEDICATION", grace = 30),
                category("BIRTHDAY", allDay = true)
            )
        )

        val saved = categoryDao.getAllCategories().associateBy { it.code }
        assertEquals(2, saved.size)
        assertEquals("id-MEDICATION", saved.getValue("MEDICATION").id)
        assertEquals(30, saved.getValue("MEDICATION").graceMinutes)
        assertEquals(false, saved.getValue("MEDICATION").allDay)
        assertNull(saved.getValue("BIRTHDAY").graceMinutes)
        assertEquals(true, saved.getValue("BIRTHDAY").allDay)
    }

    @Test
    fun insertAllCategories_sameCode_replacesTheOldRow() = runTest {
        categoryDao.insertAllCategories(listOf(category("MEDICATION", grace = 30)))
        categoryDao.insertAllCategories(listOf(category("MEDICATION", id = "new-id", grace = 15)))

        val saved = categoryDao.getAllCategories()
        assertEquals(1, saved.size)
        assertEquals("new-id", saved.single().id)
        assertEquals(15, saved.single().graceMinutes)
    }

    @Test
    fun replaceAllCategories_removesTheCategoriesThatAreNotInTheNewList() = runTest {
        categoryDao.insertAllCategories(listOf(category("MEDICATION"), category("DOCTOR")))

        categoryDao.replaceAllCategories(listOf(category("DOCTOR"), category("EVENT")))

        assertEquals(setOf("DOCTOR", "EVENT"), categoryDao.getAllCategories().map { it.code }.toSet())
    }

    @Test
    fun replaceAllCategories_updatesTheValuesOfTheOnesThatStay() = runTest {
        categoryDao.insertAllCategories(listOf(category("MEDICATION", grace = 30)))

        categoryDao.replaceAllCategories(listOf(category("MEDICATION", grace = 20)))

        assertEquals(20, categoryDao.getAllCategories().single().graceMinutes)
    }

    @Test
    fun deleteAllCategories_emptiesTheTable() = runTest {
        categoryDao.insertAllCategories(listOf(category("MEDICATION"), category("DOCTOR")))

        categoryDao.deleteAllCategories()

        assertTrue(categoryDao.getAllCategories().isEmpty())
    }

    @Test
    fun categories_doNotTouchTheReminders() = runTest {
        database.reminderDao().insertReminder(
            ReminderEntity(title = "Leki", categoryName = "MEDICATION", timeLabel = "08:00", date = "2025-05-12")
        )

        categoryDao.insertAllCategories(listOf(category("MEDICATION")))
        categoryDao.deleteAllCategories()

        assertEquals(1, database.reminderDao().getAllOnce().size)
    }
}
