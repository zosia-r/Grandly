package pl.zpi.seniorassistant.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Index

@Entity(
    tableName = "reminders",
    indices = [Index(value = ["remoteId", "originalScheduledAt"], unique = true)])
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val remoteId: String? = null,
    val originalScheduledAt: String? = null,
    val scheduledAt: String? = null,
    val status: String = "PENDING",
    val description: String? = null,
    val title: String,
    val categoryName: String,
    val timeLabel: String,
    val date: String,
    val rule: String? = null,
    val isDone: Boolean = false,
    val isSynced: Boolean = false,
    val pendingDelete: Boolean = false,
    val localBatchId: String? = null,
    val completedAt: String? = null,
    val allDay: Boolean = false,
    val graceMinutes: Int? = null
)