package pl.zpi.seniorassistant.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val remoteId: String? = null,
    val title: String,
    val categoryName: String,
    val timeLabel: String,
    val date: String,
    val rule: String? = null,
    val isDone: Boolean = false,
    val isSynced: Boolean = false,
    val pendingDelete: Boolean = false
)