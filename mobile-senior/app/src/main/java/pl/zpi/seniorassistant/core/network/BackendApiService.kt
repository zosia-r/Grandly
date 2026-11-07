package pl.zpi.seniorassistant.core.network

import retrofit2.Response
import retrofit2.http.*

interface BackendApiService {

    // Exchange code for a token; no login necessary
    @POST("api/v1/pairing/claim")
    suspend fun claimPairingCode(
        @Body request: PairingClaimRequestDto
    ): PairingClaimResponseDto

    // Logged-in senior data
    @GET("api/v1/seniors/{id}")
    suspend fun getSenior(
        @Path("id") seniorId: String
    ): SeniorDto

    // Reminder instances in [from, to); from/to are ISO with an offset, e.g. 2026-11-02T00:00:00+01:00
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

    // The senior confirms one occurrence
    @POST("api/v1/reminders/{reminderId}/occurrences/complete")
    suspend fun completeOccurrence(
        @Path("reminderId") reminderId: String,
        @Body body: CompleteOccurrenceRequestDto
    ): OccurrenceDto

    // Deletes the whole series, not a single occurrence
    @DELETE("api/v1/reminders/{reminderId}")
    suspend fun deleteReminder(@Path("reminderId") reminderId: String): Response<Unit>
}
