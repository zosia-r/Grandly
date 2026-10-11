package pl.zpi.seniorassistant.core.network

import pl.zpi.seniorassistant.feature.reminders.Task
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.Path
import retrofit2.http.Query

interface BackendApiService {

    @GET("api/v1/tasks")
    suspend fun getTasksByDate(
        @Query("date") date: String
    ): List<Task>

    @PATCH("api/v1/tasks/{id}")
    suspend fun updateTaskCompletion(
        @Path("id") taskId: Int,
        @Body request: TaskCompletionRequest
    )
}