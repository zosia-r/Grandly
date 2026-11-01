package pl.zpi.seniorassistant.data.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ReminderDao {

    @Query("SELECT * FROM reminders WHERE pendingDelete = 0 ORDER BY date ASC, timeLabel ASC")
    fun getAllReminders(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun getReminderById(id: Long): ReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReminder(reminder: ReminderEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(reminders: List<ReminderEntity>)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteReminderDirectly(id: Long)

    @Query("SELECT * FROM reminders WHERE date >= :startDate AND date <= :endDate AND isSynced = 1")
    suspend fun getSyncedInRange(startDate: String, endDate: String): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE remoteId IS NOT NULL AND originalScheduledAt IS NOT NULL")
    suspend fun getAllWithRemoteKey(): List<ReminderEntity>

    @Query("DELETE FROM reminders WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    // Updates the rows in place instead of deleting and inserting them again: the local id of
    // an occurrence must stay the same across downloads, because the screens and the alarms
    // refer to it (a new id made the open "details" screen lose its reminder)
    @Transaction
    suspend fun replaceRemindersForRange(startDate: String, endDate: String, newReminders: List<ReminderEntity>) {
        val inRange = getSyncedInRange(startDate, endDate)
        // The whole table, not only the range: a moved occurrence may be stored outside of it
        val idsByKey = getAllWithRemoteKey().associate { (it.remoteId to it.originalScheduledAt) to it.id }

        val incoming = newReminders.map { reminder ->
            val existingId = idsByKey[reminder.remoteId to reminder.originalScheduledAt]
            if (existingId != null) reminder.copy(id = existingId) else reminder
        }

        val keptIds = incoming.map { it.id }.toSet()
        inRange
            .map { it.id }
            .filter { it !in keptIds }
            .chunked(500)
            .forEach { deleteByIds(it) }

        insertAll(incoming)
    }

    @Query("SELECT * FROM reminders WHERE isSynced = 0 AND pendingDelete = 0")
    suspend fun getUnsyncedReminders(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE pendingDelete = 1")
    suspend fun getPendingDeleteReminders(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE localBatchId = :batchId")
    suspend fun getByBatchId(batchId: String): List<ReminderEntity>

    @Query("DELETE FROM reminders WHERE localBatchId = :batchId")
    suspend fun deleteByBatchId(batchId: String)

    @Query("UPDATE reminders SET isDone = 1, status = 'DONE', completedAt = :completedAt, isSynced = 0 WHERE id = :id")
    suspend fun markDone(id: Long, completedAt: String)

    @Query("SELECT * FROM reminders WHERE remoteId = :remoteId")
    suspend fun getByRemoteId(remoteId: String): List<ReminderEntity>

    @Query("UPDATE reminders SET pendingDelete = 1, isSynced = 0 WHERE remoteId = :remoteId")
    suspend fun markReminderForDelete(remoteId: String)

    @Query("DELETE FROM reminders WHERE remoteId = :remoteId")
    suspend fun deleteByRemoteId(remoteId: String)

    @Query("SELECT * FROM reminders WHERE pendingDelete = 0")
    suspend fun getAllOnce(): List<ReminderEntity>

    @Query("DELETE FROM reminders WHERE isSynced = 1")
    suspend fun deleteAllSynced()
}