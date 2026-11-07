package pl.zpi.seniorassistant.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val code: String,
    val id: String,
    val graceMinutes: Int?,
    val allDay: Boolean
)