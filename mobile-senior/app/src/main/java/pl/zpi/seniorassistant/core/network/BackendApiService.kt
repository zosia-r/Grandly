package pl.zpi.seniorassistant.core.network

import retrofit2.Response
import retrofit2.http.*

interface BackendApiService {

    // wszystkie endpointy do podmianki później
    // Endpoint 1: Pobieranie przypomnień/wydarzeń na dany zakres dat (np. tydzień)
    @GET("api/v1/reminders")
    suspend fun getRemindersForRange(
        @Query("startDate") startDate: String,
        @Query("endDate") endDate: String
    ): List<ReminderDto>

    // Endpoint 2: Tworzenie nowego przypomnienia/wydarzenia
    @POST("api/v1/reminders")
    suspend fun createReminder(
        @Body request: CreateReminderRequestDto
    ): ReminderDto

    // Endpoint 3: Zaznaczanie jako wykonane/niewykonane
    @PATCH("api/v1/reminders/{id}/status")
    suspend fun updateReminderStatus(
        @Path("id") id: String,
        @Body request: UpdateStatusRequestDto
    ): Response<Unit>

    // Endpoint 4: Usuwanie przypomnienia/wydarzenia
    @DELETE("api/v1/reminders/{id}")
    suspend fun deleteReminder(
        @Path("id") id: String
    ): Response<Unit>
}