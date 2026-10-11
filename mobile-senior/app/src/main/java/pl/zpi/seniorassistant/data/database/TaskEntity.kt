package pl.zpi.seniorassistant.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: Int,
    val title: String,
    val timeLabel: String,
    val iconType: String,
    val isDone: Boolean,
    val date: String
)