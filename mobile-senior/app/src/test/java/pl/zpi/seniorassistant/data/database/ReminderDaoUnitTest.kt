package pl.zpi.seniorassistant.data.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
    fun markReminderForDelete_setsPendingDeleteTrueAndHidesFromGetAll() = runTest {
        val entity = ReminderEntity(
            remoteId = "r-pomiar",
            title = "Pomiar",
            categoryName = "MEASUREMENT",
            timeLabel = "18:00",
            date = "2025-05-10"
        )
        val id = reminderDao.insertReminder(entity)

        reminderDao.markReminderForDelete("r-pomiar")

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

    private fun occurrence(
        remoteId: String?,
        originalScheduledAt: String?,
        title: String = "Tabletka",
        date: String = "2025-05-10",
        isSynced: Boolean = true
    ) = ReminderEntity(
        remoteId = remoteId,
        originalScheduledAt = originalScheduledAt,
        title = title,
        categoryName = "MEDICATION",
        timeLabel = "08:00",
        date = date,
        isSynced = isSynced
    )

    @Test
    fun occurrenceFields_surviveSavingAndReading() = runTest {
        val id = reminderDao.insertReminder(
            ReminderEntity(
                remoteId = "r1",
                originalScheduledAt = "2025-05-10T06:00:00Z",
                scheduledAt = "2025-05-10T07:30:00Z",
                status = "DONE",
                description = "Po jedzeniu",
                title = "Tabletka",
                categoryName = "MEDICATION",
                timeLabel = "09:30",
                date = "2025-05-10"
            )
        )

        val saved = reminderDao.getReminderById(id)!!

        assertEquals("2025-05-10T06:00:00Z", saved.originalScheduledAt)
        assertEquals("2025-05-10T07:30:00Z", saved.scheduledAt)
        assertEquals("DONE", saved.status)
        assertEquals("Po jedzeniu", saved.description)
    }

    @Test
    fun localBatchId_survivesSavingAndReading() = runTest {
        val id = reminderDao.insertReminder(
            ReminderEntity(
                title = "Tabletka",
                categoryName = "MEDICATION",
                timeLabel = "08:00",
                date = "2025-05-12",
                localBatchId = "batch-1"
            )
        )

        assertEquals("batch-1", reminderDao.getReminderById(id)!!.localBatchId)
    }

    @Test
    fun getByBatchId_returnsOnlyRowsOfThatBatch() = runTest {
        reminderDao.insertReminder(occurrence(null, null, title = "A1", isSynced = false).copy(localBatchId = "b1"))
        reminderDao.insertReminder(occurrence(null, null, title = "A2", isSynced = false).copy(localBatchId = "b1"))
        reminderDao.insertReminder(occurrence(null, null, title = "B1", isSynced = false).copy(localBatchId = "b2"))
        reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z", title = "Remote"))

        val titles = reminderDao.getByBatchId("b1").map { it.title }.toSet()

        assertEquals(setOf("A1", "A2"), titles)
    }

    @Test
    fun getByBatchId_unknownBatch_returnsEmptyList() = runTest {
        reminderDao.insertReminder(occurrence(null, null, isSynced = false).copy(localBatchId = "b1"))

        assertTrue(reminderDao.getByBatchId("missing").isEmpty())
    }

    @Test
    fun deleteByBatchId_removesOnlyThatBatch() = runTest {
        reminderDao.insertReminder(occurrence(null, null, title = "A1", isSynced = false).copy(localBatchId = "b1"))
        reminderDao.insertReminder(occurrence(null, null, title = "A2", isSynced = false).copy(localBatchId = "b1"))
        reminderDao.insertReminder(occurrence(null, null, title = "B1", isSynced = false).copy(localBatchId = "b2"))
        reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z", title = "Remote"))

        reminderDao.deleteByBatchId("b1")

        val titles = reminderDao.getAllReminders().first().map { it.title }.toSet()
        assertEquals(setOf("B1", "Remote"), titles)
    }

    @Test
    fun attachDoneToRemote_movesOnlyDoneCopiesOfThatBatchOutOfIt() = runTest {
        val doneId = reminderDao.insertReminder(
            occurrence(null, null, title = "A1", isSynced = false).copy(localBatchId = "b1", isDone = true)
        )
        val openId = reminderDao.insertReminder(
            occurrence(null, null, title = "A2", isSynced = false).copy(localBatchId = "b1")
        )
        val otherId = reminderDao.insertReminder(
            occurrence(null, null, title = "B1", isSynced = false).copy(localBatchId = "b2", isDone = true)
        )

        reminderDao.attachDoneToRemote("b1", "r-new")
        reminderDao.deleteByBatchId("b1")

        val done = reminderDao.getReminderById(doneId)!!
        assertEquals("r-new", done.remoteId)
        assertEquals(null, done.localBatchId)
        assertTrue(done.isDone)
        assertFalse(done.isSynced)
        assertEquals(null, reminderDao.getReminderById(openId))
        assertEquals("b2", reminderDao.getReminderById(otherId)!!.localBatchId)
    }

    @Test
    fun markDone_marksTheRowRemembersWhenAndWaitsForSending() = runTest {
        val id = reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z"))

        reminderDao.markDone(id, "2025-05-10T06:05:00Z")

        val row = reminderDao.getReminderById(id)!!
        assertTrue(row.isDone)
        assertEquals("DONE", row.status)
        assertEquals("2025-05-10T06:05:00Z", row.completedAt)
        assertFalse(row.isSynced)
    }

    @Test
    fun markDone_leavesOtherRowsAlone() = runTest {
        val id = reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z"))
        val otherId = reminderDao.insertReminder(
            occurrence("r1", "2025-05-11T06:00:00Z", date = "2025-05-11")
        )

        reminderDao.markDone(id, "2025-05-10T06:05:00Z")

        val other = reminderDao.getReminderById(otherId)!!
        assertFalse(other.isDone)
        assertEquals("PENDING", other.status)
        assertTrue(other.isSynced)
    }

    @Test
    fun markDone_rowShowsUpAmongTheUnsyncedOnes() = runTest {
        val id = reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z"))

        reminderDao.markDone(id, "2025-05-10T06:05:00Z")

        assertEquals(listOf(id), reminderDao.getUnsyncedReminders().map { it.id })
    }

    @Test
    fun pendingDeleteRow_survivesReplaceRemindersForRange() = runTest {
        val id = reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z"))
        reminderDao.markReminderForDelete("r1")

        reminderDao.replaceRemindersForRange("2025-05-01", "2025-05-31", emptyList())

        assertEquals(listOf(id), reminderDao.getPendingDeleteReminders().map { it.id })
    }

    @Test
    fun markReminderForDelete_hidesEveryOccurrenceOfThatReminderOnly() = runTest {
        reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z", title = "A1"))
        reminderDao.insertReminder(occurrence("r1", "2025-05-11T06:00:00Z", title = "A2", date = "2025-05-11"))
        reminderDao.insertReminder(occurrence("r2", "2025-05-10T06:00:00Z", title = "B"))

        reminderDao.markReminderForDelete("r1")

        assertEquals(listOf("B"), reminderDao.getAllReminders().first().map { it.title })
        assertEquals(2, reminderDao.getPendingDeleteReminders().size)
    }

    @Test
    fun markReminderForDelete_marksTheRowsAsNotSynced() = runTest {
        reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z"))

        reminderDao.markReminderForDelete("r1")

        val pending = reminderDao.getPendingDeleteReminders()
        assertEquals(1, pending.size)
        assertTrue(pending.none { it.isSynced })
    }

    @Test
    fun getByRemoteId_returnsOnlyRowsOfThatReminder() = runTest {
        reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z", title = "A1"))
        reminderDao.insertReminder(occurrence("r1", "2025-05-11T06:00:00Z", title = "A2", date = "2025-05-11"))
        reminderDao.insertReminder(occurrence("r2", "2025-05-10T06:00:00Z", title = "B"))

        assertEquals(setOf("A1", "A2"), reminderDao.getByRemoteId("r1").map { it.title }.toSet())
    }

    @Test
    fun getByRemoteId_unknownReminder_returnsEmptyList() = runTest {
        reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z"))

        assertTrue(reminderDao.getByRemoteId("missing").isEmpty())
    }

    @Test
    fun deleteByRemoteId_removesOnlyThatReminder() = runTest {
        reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z", title = "A1"))
        reminderDao.insertReminder(occurrence("r2", "2025-05-10T06:00:00Z", title = "B"))

        reminderDao.deleteByRemoteId("r1")

        assertEquals(listOf("B"), reminderDao.getAllReminders().first().map { it.title })
    }

    @Test
    fun deleteByRemoteId_alsoRemovesTheHiddenRows() = runTest {
        reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z"))
        reminderDao.markReminderForDelete("r1")

        reminderDao.deleteByRemoteId("r1")

        assertTrue(reminderDao.getPendingDeleteReminders().isEmpty())
    }

    @Test
    fun localBatchId_isNullForRowsWithoutOne() = runTest {
        val id = reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z"))

        assertNull(reminderDao.getReminderById(id)!!.localBatchId)
    }

    @Test
    fun sameOccurrenceSavedTwice_isStoredOnceWithTheNewerData() = runTest {
        reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z", title = "Old"))
        reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z", title = "New"))

        val reminders = reminderDao.getAllReminders().first()

        assertEquals(1, reminders.size)
        assertEquals("New", reminders[0].title)
    }

    @Test
    fun sameReminderAtDifferentTimes_areTwoOccurrences() = runTest {
        reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z"))
        reminderDao.insertReminder(occurrence("r1", "2025-05-11T06:00:00Z", date = "2025-05-11"))

        assertEquals(2, reminderDao.getAllReminders().first().size)
    }

    @Test
    fun sameTimeForDifferentReminders_areTwoOccurrences() = runTest {
        reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z"))
        reminderDao.insertReminder(occurrence("r2", "2025-05-10T06:00:00Z"))

        assertEquals(2, reminderDao.getAllReminders().first().size)
    }

    @Test
    fun localRemindersNotSentYet_doNotCollideWithEachOther() = runTest {
        reminderDao.insertReminder(occurrence(null, null, title = "A", isSynced = false))
        reminderDao.insertReminder(occurrence(null, null, title = "B", isSynced = false))

        assertEquals(2, reminderDao.getAllReminders().first().size)
    }

    @Test
    fun replaceRemindersForRange_occurrenceMovedOutOfTheRange_isNotDuplicated() = runTest {
        // Stored earlier on a day outside the refreshed range, the backend now says it is inside
        reminderDao.insertReminder(
            occurrence("r1", "2025-05-10T06:00:00Z", title = "Old", date = "2025-05-20")
        )

        reminderDao.replaceRemindersForRange(
            "2025-05-05",
            "2025-05-11",
            listOf(occurrence("r1", "2025-05-10T06:00:00Z", title = "New", date = "2025-05-10"))
        )

        val reminders = reminderDao.getAllReminders().first()
        assertEquals(1, reminders.size)
        assertEquals("New", reminders[0].title)
        assertEquals("2025-05-10", reminders[0].date)
    }

    @Test
    fun replaceRemindersForRange_sameOccurrenceDownloadedAgain_keepsItsLocalId() = runTest {
        val id = reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z", title = "Old"))

        reminderDao.replaceRemindersForRange(
            "2025-05-05",
            "2025-05-11",
            listOf(occurrence("r1", "2025-05-10T06:00:00Z", title = "New"))
        )

        val rows = reminderDao.getAllReminders().first()
        assertEquals(1, rows.size)
        assertEquals(id, rows[0].id)
        assertEquals("New", rows[0].title)
    }

    @Test
    fun replaceRemindersForRange_downloadedTwice_giveTheSameIds() = runTest {
        val download = listOf(
            occurrence("r1", "2025-05-10T06:00:00Z", title = "A"),
            occurrence("r1", "2025-05-11T06:00:00Z", title = "B", date = "2025-05-11")
        )
        reminderDao.replaceRemindersForRange("2025-05-05", "2025-05-11", download)
        val before = reminderDao.getAllReminders().first().associate { it.title to it.id }

        reminderDao.replaceRemindersForRange("2025-05-05", "2025-05-11", download)
        val after = reminderDao.getAllReminders().first().associate { it.title to it.id }

        assertEquals(before, after)
    }

    @Test
    fun replaceRemindersForRange_newOccurrence_getsANewId() = runTest {
        val id = reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z", title = "A"))

        reminderDao.replaceRemindersForRange(
            "2025-05-05",
            "2025-05-11",
            listOf(
                occurrence("r1", "2025-05-10T06:00:00Z", title = "A"),
                occurrence("r1", "2025-05-11T06:00:00Z", title = "B", date = "2025-05-11")
            )
        )

        val rows = reminderDao.getAllReminders().first()
        assertEquals(2, rows.size)
        assertEquals(id, rows.first { it.title == "A" }.id)
        assertNotEquals(id, rows.first { it.title == "B" }.id)
    }

    @Test
    fun replaceRemindersForRange_occurrenceGoneFromTheBackend_isRemoved() = runTest {
        reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z", title = "Stays"))
        reminderDao.insertReminder(occurrence("r2", "2025-05-10T07:00:00Z", title = "Gone"))

        reminderDao.replaceRemindersForRange(
            "2025-05-05",
            "2025-05-11",
            listOf(occurrence("r1", "2025-05-10T06:00:00Z", title = "Stays"))
        )

        assertEquals(listOf("Stays"), reminderDao.getAllReminders().first().map { it.title })
    }

    @Test
    fun replaceRemindersForRange_unsentRowsAreNeitherTouchedNorGivenSomeoneElsesId() = runTest {
        val localId = reminderDao.insertReminder(
            occurrence(null, null, title = "Local", isSynced = false).copy(localBatchId = "b1")
        )

        reminderDao.replaceRemindersForRange(
            "2025-05-05",
            "2025-05-11",
            listOf(occurrence("r1", "2025-05-10T06:00:00Z", title = "Remote"))
        )

        val rows = reminderDao.getAllReminders().first()
        assertEquals(setOf("Local", "Remote"), rows.map { it.title }.toSet())
        assertEquals(localId, rows.first { it.title == "Local" }.id)
        assertNotEquals(localId, rows.first { it.title == "Remote" }.id)
    }

    @Test
    fun replaceRemindersForRange_manyOccurrencesGone_areAllRemoved() = runTest {
        // More rows than fit in one batch of the delete, to exercise the chunks
        (1..1200).forEach { index ->
            reminderDao.insertReminder(occurrence("r$index", "2025-05-10T06:00:00Z", title = "R$index"))
        }

        reminderDao.replaceRemindersForRange("2025-05-05", "2025-05-11", emptyList())

        assertTrue(reminderDao.getAllReminders().first().isEmpty())
    }

    @Test
    fun replaceRemindersForRange_keepsSyncedRowsOutsideTheRange() = runTest {
        reminderDao.insertReminder(
            occurrence("r1", "2025-05-20T06:00:00Z", title = "Next week", date = "2025-05-20")
        )

        reminderDao.replaceRemindersForRange(
            "2025-05-05",
            "2025-05-11",
            listOf(occurrence("r1", "2025-05-10T06:00:00Z", title = "This week"))
        )

        val titles = reminderDao.getAllReminders().first().map { it.title }.toSet()
        assertEquals(setOf("Next week", "This week"), titles)
    }

    @Test
    fun getAllOnce_returnsEverythingExceptRowsWaitingForDeletion() = runTest {
        reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z", title = "Visible"))
        reminderDao.insertReminder(occurrence(null, null, title = "Unsent", isSynced = false))
        reminderDao.insertReminder(occurrence("r2", "2025-05-10T07:00:00Z", title = "Hidden"))
        reminderDao.markReminderForDelete("r2")

        val titles = reminderDao.getAllOnce().map { it.title }.toSet()

        assertEquals(setOf("Visible", "Unsent"), titles)
    }

    @Test
    fun getAllOnce_emptyDatabase_returnsEmptyList() = runTest {
        assertTrue(reminderDao.getAllOnce().isEmpty())
    }

    @Test
    fun deleteAllSynced_removesDownloadedRowsOfEveryDate() = runTest {
        reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z", title = "This week"))
        reminderDao.insertReminder(
            occurrence("r1", "2025-06-10T06:00:00Z", title = "Another month", date = "2025-06-10")
        )

        reminderDao.deleteAllSynced()

        assertTrue(reminderDao.getAllOnce().isEmpty())
    }

    @Test
    fun deleteAllSynced_keepsRowsThatWaitToBeSent() = runTest {
        reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z", title = "Downloaded"))
        reminderDao.insertReminder(occurrence(null, null, title = "Unsent copy", isSynced = false))
        val doneId = reminderDao.insertReminder(occurrence("r2", "2025-05-10T07:00:00Z", title = "Done"))
        reminderDao.markDone(doneId, "2025-05-10T07:05:00Z")
        reminderDao.insertReminder(occurrence("r3", "2025-05-10T08:00:00Z", title = "Deleted"))
        reminderDao.markReminderForDelete("r3")

        reminderDao.deleteAllSynced()

        val titles = reminderDao.getAllOnce().map { it.title }.toSet()
        val pendingDeletes = reminderDao.getPendingDeleteReminders().map { it.title }
        assertEquals(setOf("Unsent copy", "Done"), titles)
        assertEquals(listOf("Deleted"), pendingDeletes)
    }

    @Test
    fun getSyncedInRange_returnsOnlyDownloadedRowsOfThoseDates() = runTest {
        reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z", title = "In"))
        reminderDao.insertReminder(
            occurrence("r1", "2025-05-20T06:00:00Z", title = "Out", date = "2025-05-20")
        )
        reminderDao.insertReminder(occurrence(null, null, title = "Unsent", isSynced = false))

        val titles = reminderDao.getSyncedInRange("2025-05-05", "2025-05-11").map { it.title }

        assertEquals(listOf("In"), titles)
    }

    @Test
    fun getSyncedInRange_includesBothEndsOfTheRange() = runTest {
        reminderDao.insertReminder(occurrence("r1", "2025-05-05T06:00:00Z", title = "First", date = "2025-05-05"))
        reminderDao.insertReminder(occurrence("r1", "2025-05-11T06:00:00Z", title = "Last", date = "2025-05-11"))

        val titles = reminderDao.getSyncedInRange("2025-05-05", "2025-05-11").map { it.title }.toSet()

        assertEquals(setOf("First", "Last"), titles)
    }

    @Test
    fun getAllWithRemoteKey_skipsRowsMadeOnThePhone() = runTest {
        reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z", title = "Remote"))
        reminderDao.insertReminder(occurrence(null, null, title = "Local", isSynced = false))

        val titles = reminderDao.getAllWithRemoteKey().map { it.title }

        assertEquals(listOf("Remote"), titles)
    }

    @Test
    fun deleteByIds_removesOnlyThoseRows() = runTest {
        val first = reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z", title = "A"))
        val second = reminderDao.insertReminder(occurrence("r2", "2025-05-10T06:00:00Z", title = "B"))
        reminderDao.insertReminder(occurrence("r3", "2025-05-10T06:00:00Z", title = "C"))

        reminderDao.deleteByIds(listOf(first, second))

        assertEquals(listOf("C"), reminderDao.getAllOnce().map { it.title })
    }

    @Test
    fun deleteByIds_emptyList_removesNothing() = runTest {
        reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z", title = "A"))

        reminderDao.deleteByIds(emptyList())

        assertEquals(1, reminderDao.getAllOnce().size)
    }

    @Test
    fun graceMinutes_surviveSavingAndReading() = runTest {
        val withLimit = reminderDao.insertReminder(
            occurrence("r1", "2025-05-10T06:00:00Z").copy(graceMinutes = 30)
        )
        val withoutLimit = reminderDao.insertReminder(
            occurrence("r2", "2025-05-10T07:00:00Z")
        )

        assertEquals(30, reminderDao.getReminderById(withLimit)!!.graceMinutes)
        assertNull(reminderDao.getReminderById(withoutLimit)!!.graceMinutes)
    }

    @Test
    fun graceMinutes_areUpdatedWhenTheBackendChangesTheLimit() = runTest {
        reminderDao.insertReminder(occurrence("r1", "2025-05-10T06:00:00Z").copy(graceMinutes = 30))

        reminderDao.replaceRemindersForRange(
            "2025-05-05",
            "2025-05-11",
            listOf(occurrence("r1", "2025-05-10T06:00:00Z").copy(graceMinutes = 15))
        )

        assertEquals(15, reminderDao.getAllOnce().single().graceMinutes)
    }
}

