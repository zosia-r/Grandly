package pl.zpi.seniorassistant.data.repository

import android.util.Log
import kotlinx.coroutines.CancellationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import pl.zpi.seniorassistant.data.network.BackendApiService
import pl.zpi.seniorassistant.data.mapper.toModel
import pl.zpi.seniorassistant.data.model.VoiceAvailability
import pl.zpi.seniorassistant.data.model.VoiceSession
import pl.zpi.seniorassistant.data.network.VoiceConsentRequestDto
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

enum class VoiceUploadResult { SUCCESS, RETRY, REJECTED }

enum class VoiceConsentState { NONE, ACTIVE, EXPIRED, WITHDRAWN }

const val VOICE_CONSENT_TEXT_VERSION = "v1"

private val PERMANENT_UPLOAD_ERRORS = setOf(404, 409, 422)

@Singleton
class VoiceRepository @Inject constructor(
    private val api: BackendApiService
) {
    suspend fun startSession(): VoiceSession? {
        try {
            val apiResult = api.startVoiceSession()
            return if (apiResult.isSuccessful) apiResult.body()?.toModel()
            else null
        } catch (e: CancellationException) {
            throw e
        } catch(e: Exception) {
            Log.w("VoiceRepository", "Voice session start failed", e)
            return null
        }
    }

    suspend fun getAvailability(): VoiceAvailability? {
        return try {
            val response = api.getVoiceAvailability()
            if (response.isSuccessful) response.body()?.toModel() else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("VoiceRepository", "Availability failed", e)
            null
        }
    }

    suspend fun uploadRecording(
        sessionId: String,
        recordingId: String,
        file: File,
        qualityStatus: String = "OK",
        qualityReason: String? = null
    ): VoiceUploadResult {
        return try {
            val filePart = MultipartBody.Part.createFormData(
                "file",
                file.name,
                file.asRequestBody("audio/wav".toMediaType())
            )
            val textType = "text/plain".toMediaType()
            val response = api.uploadVoiceRecording(
                sessionId = sessionId,
                recordingId = recordingId,
                file = filePart,
                qualityStatus = qualityStatus.toRequestBody(textType),
                qualityReason = qualityReason?.toRequestBody(textType)
            )
            when {
                response.isSuccessful -> {
                    Log.i("VoiceRepository", "Recording uploaded: session=$sessionId recording=$recordingId code=${response.code()}")
                    VoiceUploadResult.SUCCESS
                }
                response.code() in PERMANENT_UPLOAD_ERRORS -> {
                    Log.w("VoiceRepository", "Recording rejected: ${response.code()}")
                    VoiceUploadResult.REJECTED
                }
                else -> {
                    Log.w("VoiceRepository", "Recording upload failed: ${response.code()}")
                    VoiceUploadResult.RETRY
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("VoiceRepository", "Recording upload failed", e)
            VoiceUploadResult.RETRY
        }
    }

    suspend fun completeSession(sessionId: String): Boolean {
        return try {
            val response = api.completeVoiceSession(sessionId)
            if (!response.isSuccessful) {
                Log.w("VoiceRepository", "Session complete rejected: ${response.code()}")
            }
            response.isSuccessful
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("VoiceRepository", "Session complete failed", e)
            false
        }
    }

    suspend fun getConsentState(): VoiceConsentState? {
        return try {
            val state = api.getVoiceConsent().state
            VoiceConsentState.values().firstOrNull { it.name == state }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("VoiceRepository", "Consent state failed", e)
            null
        }
    }

    suspend fun grantConsent(): Boolean {
        return try {
            api.grantVoiceConsent(VoiceConsentRequestDto(VOICE_CONSENT_TEXT_VERSION)).isSuccessful
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("VoiceRepository", "Granting consent failed", e)
            false
        }
    }

    suspend fun withdrawConsent(): Boolean {
        return try {
            api.withdrawVoiceConsent().isSuccessful
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("VoiceRepository", "Withdrawing consent failed", e)
            false
        }
    }
}
