package pl.zpi.seniorassistant.core.di

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pl.zpi.seniorassistant.data.database.AppDatabase
import pl.zpi.seniorassistant.data.database.CategoryDao
import pl.zpi.seniorassistant.data.database.ReminderDao

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class DatabaseModuleTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun provideAppDatabase_createsNonNullAppDatabaseInstance() {
        val db = DatabaseModule.provideAppDatabase(context)

        assertNotNull(db)
        assertNotNull(db.openHelper)
        assertEquals("senior_assistant_db", db.openHelper.databaseName)
        db.close()
    }

    @Test
    fun provideCategoryDao_returnsDaoFromAppDatabase() {
        val mockDatabase = mockk<AppDatabase>()
        val mockDao = mockk<CategoryDao>()
        every { mockDatabase.categoryDao() } returns mockDao

        val dao = DatabaseModule.provideCategoryDao(mockDatabase)

        assertEquals(mockDao, dao)
        verify(exactly = 1) { mockDatabase.categoryDao() }
    }

    @Test
    fun provideAppDatabase_hasTheCategoriesTable() {
        val db = DatabaseModule.provideAppDatabase(context)

        assertNotNull(db.categoryDao())
        db.close()
    }

    @Test
    fun provideReminderDao_returnsDaoFromAppDatabase() {
        val mockDatabase = mockk<AppDatabase>()
        val mockDao = mockk<ReminderDao>()
        every { mockDatabase.reminderDao() } returns mockDao

        val dao = DatabaseModule.provideReminderDao(mockDatabase)

        assertNotNull(dao)
        assertEquals(mockDao, dao)
        verify(exactly = 1) { mockDatabase.reminderDao() }
    }
}
