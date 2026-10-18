package pl.zpi.seniorassistant.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import pl.zpi.seniorassistant.core.network.BackendApiService
import pl.zpi.seniorassistant.core.network.TaskCompletionRequest
import pl.zpi.seniorassistant.data.database.ReminderDao
import pl.zpi.seniorassistant.data.database.ReminderEntity
import pl.zpi.seniorassistant.feature.reminders.Task
import pl.zpi.seniorassistant.feature.reminders.TaskIcon
import javax.inject.Inject

class RemindersRepository @Inject constructor(
    private val apiService: BackendApiService,
    private val reminderDao: ReminderDao
){
    fun getAllReminders(): Flow<List<ReminderEntity>> {
        return reminderDao.getAllReminders()
    }

    suspend fun addReminder(
        title: String,
        categoryName: String,
        timeLabel: String,
        date: String,
        rule: String?
    ) {
        val entity = ReminderEntity(
            title = title,
            categoryName = categoryName,
            timeLabel = timeLabel,
            date = date,
            rule = rule,
            isDone = false
        )
        reminderDao.insertReminder(entity)
    }

    suspend fun toggleTaskCompletion(id: Long, isDone: Boolean) {
        reminderDao.updateTaskCompletion(id, isDone)
    }

    suspend fun deleteReminder(id: Long) {
        reminderDao.deleteReminder(id)
    }
}