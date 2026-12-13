package pl.zpi.seniorassistant.core.network

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Test

class TaskCompletionRequestTest {

    @Test
    fun taskCompletionRequest_properties() {
        val request = TaskCompletionRequest("2025-05-10T14:30:00Z")

        assertEquals("2025-05-10T14:30:00Z", request.completedAt)
    }

    @Test
    fun taskCompletionRequest_gsonSerialization_mapsToCompletedAtJsonField() {
        val gson = Gson()
        val request = TaskCompletionRequest("2025-05-10T12:00:00Z")

        val json = gson.toJson(request)
        assertEquals("""{"completed_at":"2025-05-10T12:00:00Z"}""", json)

        val deserialized = gson.fromJson(json, TaskCompletionRequest::class.java)
        assertEquals("2025-05-10T12:00:00Z", deserialized.completedAt)
    }
}
