package pl.zpi.seniorassistant.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import pl.zpi.seniorassistant.core.network.BackendApiService
import pl.zpi.seniorassistant.core.network.TaskCompletionRequest
import pl.zpi.seniorassistant.feature.reminders.Task
import pl.zpi.seniorassistant.feature.reminders.TaskIcon
import javax.inject.Inject

class RemindersRepository @Inject constructor(
    private val apiService: BackendApiService
){
    fun getTasks(date: String): Flow<List<Task>> = flow {
        val response = apiService.getTasksByDate(date = date)
        emit(response)
    }

    suspend fun markTaskAsCompleted(taskId: Int, timeStamp: String): Result<Unit> {
        return try {
            val requestBody = TaskCompletionRequest(completedAt = timeStamp)
            apiService.updateTaskCompletion(taskId, requestBody)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}