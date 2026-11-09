package pl.zpi.seniorassistant.core.network

import retrofit2.Response
import retrofit2.http.*

interface BackendApiService {

    @POST("api/v1/pairing/claim")
    suspend fun claimPairingCode(
        @Body request: PairingClaimRequestDto
    ): PairingClaimResponseDto

    @GET("api/v1/seniors/{id}")
    suspend fun getSenior(
        @Path("id") seniorId: String
    ): SeniorDto

    @GET("api/v1/seniors/{seniorId}/occurrences")
    suspend fun getOccurrences(
        @Path("seniorId") seniorId: String,
        @Query("from") from: String,
        @Query("to") to: String
    ): List<OccurrenceDto>

    @GET("api/v1/categories/")
    suspend fun getCategories(): List<CategoryDto>

    @POST("api/v1/reminders/")
    suspend fun createReminder(@Body body: CreateReminderBodyDto): ReminderResponseDto

    @POST("api/v1/reminders/{reminderId}/occurrences/complete")
    suspend fun completeOccurrence(
        @Path("reminderId") reminderId: String,
        @Body body: CompleteOccurrenceRequestDto
    ): OccurrenceDto

    @DELETE("api/v1/reminders/{reminderId}")
    suspend fun deleteReminder(@Path("reminderId") reminderId: String): Response<Unit>

    @POST("api/v1/alerts/sos")
    suspend fun sendSos(): Response<Unit>
}
