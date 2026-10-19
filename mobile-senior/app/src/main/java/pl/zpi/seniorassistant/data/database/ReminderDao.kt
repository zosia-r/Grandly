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

    @Query("UPDATE reminders SET isDone = :isDone, isSynced = 0 WHERE id = :id")
    suspend fun updateTaskCompletion(id: Long, isDone: Boolean)

    @Query("UPDATE reminders SET pendingDelete = 1 WHERE id = :id")
    suspend fun markForDelete(id: Long)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteReminderDirectly(id: Long)

    @Query("DELETE FROM reminders WHERE date >= :startDate AND date <= :endDate AND isSynced = 1")
    suspend fun deleteSyncedRemindersForRange(startDate: String, endDate: String)

    @Transaction
    suspend fun replaceRemindersForRange(startDate: String, endDate: String, newReminders: List<ReminderEntity>) {
        deleteSyncedRemindersForRange(startDate, endDate)
        insertAll(newReminders)
    }

    @Query("SELECT * FROM reminders WHERE isSynced = 0 AND pendingDelete = 0")
    suspend fun getUnsyncedReminders(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE pendingDelete = 1")
    suspend fun getPendingDeleteReminders(): List<ReminderEntity>
}