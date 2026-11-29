package pl.zpi.seniorassistant.core.network

import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import pl.zpi.seniorassistant.feature.voice.VoiceAvailabilityDto
import pl.zpi.seniorassistant.feature.voice.VoiceConsentRequestDto
import pl.zpi.seniorassistant.feature.voice.VoiceConsentStatusDto
import pl.zpi.seniorassistant.feature.voice.VoiceRecordingDto
import pl.zpi.seniorassistant.feature.voice.VoiceSessionDto
import retrofit2.Response
import retrofit2.http.*

interface BackendApiService {

    @POST("api/v1/pairing/claim")
    suspend fun claimPairingCode(
        @Body request: PairingClaimRequestDto
    ): PairingClaimResponseDto

    @POST("api/v1/standalone-seniors/")
    suspend fun registerStandaloneSenior(@Body body: StandaloneSeniorRegisterDto): StandaloneSeniorDto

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

    @GET("api/v1/voice/consent")
    suspend fun getVoiceConsent(): VoiceConsentStatusDto

    @POST("api/v1/voice/consent")
    suspend fun grantVoiceConsent(@Body body: VoiceConsentRequestDto): Response<Unit>

    @DELETE("api/v1/voice/consent")
    suspend fun withdrawVoiceConsent(): Response<Unit>

    @GET("api/v1/voice/availability")
    suspend fun getVoiceAvailability(): Response<VoiceAvailabilityDto>

    @POST("api/v1/voice/sessions")
    suspend fun startVoiceSession(): Response<VoiceSessionDto>

    @Multipart
    @PUT("api/v1/voice/sessions/{sessionId}/recordings/{recordingId}")
    suspend fun uploadVoiceRecording(
        @Path("sessionId") sessionId: String,
        @Path("recordingId") recordingId: String,
        @Part file: MultipartBody.Part,
        @Part("quality_status") qualityStatus: RequestBody,
        @Part("quality_reason") qualityReason: RequestBody?
    ): Response<VoiceRecordingDto>

    @POST("api/v1/voice/sessions/{sessionId}/complete")
    suspend fun completeVoiceSession(
        @Path("sessionId") sessionId: String
    ): Response<VoiceSessionDto>

    @POST("api/v1/wake-ups/")
    suspend fun checkIn(@Body body: WakeUpRequestDto): WakeUpResponseDto
}
