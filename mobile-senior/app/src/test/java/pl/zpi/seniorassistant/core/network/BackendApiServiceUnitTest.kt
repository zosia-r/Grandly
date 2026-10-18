package pl.zpi.seniorassistant.core.network

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zpi.seniorassistant.feature.reminders.Task
import pl.zpi.seniorassistant.feature.reminders.TaskIcon
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class BackendApiServiceUnitTest {

    @Test
    fun serviceInterface_canBeCreatedByRetrofit() {
        val retrofit = Retrofit.Builder()
            .baseUrl("http://localhost:8080/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        val service = retrofit.create(BackendApiService::class.java)

        assertNotNull(service)
    }

    @Test
    fun getTasksByDate_and_updateTaskCompletion_signatures() = runTest {
        val fakeService = object : BackendApiService {
            override suspend fun getTasksByDate(date: String): List<Task> {
                return listOf(
                    Task(
                        id = 1,
                        title = "Leki",
                        timeLabel = "08:00",
                        icon = TaskIcon.PILL,
                        isDone = true
                    )
                )
            }

            override suspend fun updateTaskCompletion(taskId: Int, request: TaskCompletionRequest) {
                assertEquals(1, taskId)
                assertEquals("2025-05-10T10:00:00Z", request.completedAt)
            }
        }

        val tasks = fakeService.getTasksByDate("2025-05-10")
        assertEquals(1, tasks.size)
        assertEquals("Leki", tasks[0].title)
        assertTrue(tasks[0].isDone)

        fakeService.updateTaskCompletion(1, TaskCompletionRequest("2025-05-10T10:00:00Z"))
    }
}
