package pl.zpi.seniorassistant.core.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import pl.zpi.seniorassistant.data.repository.VoiceRepository
import pl.zpi.seniorassistant.data.repository.VoiceUploadResult
import java.io.File

@HiltWorker
class VoiceUploadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val repository: VoiceRepository
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val sessionId = inputData.getString(KEY_SESSION_ID) ?: return Result.failure()
        val recordingId = inputData.getString(KEY_RECORDING_ID) ?: return Result.failure()
        val filePath = inputData.getString(KEY_FILE_PATH) ?: return Result.failure()

        val file = File(filePath)
        if (!file.exists()) return Result.failure()

        return when (repository.uploadRecording(sessionId, recordingId, file)) {
            VoiceUploadResult.SUCCESS -> {
                file.delete()
                Result.success()
            }
            VoiceUploadResult.RETRY -> Result.retry()
            VoiceUploadResult.REJECTED -> {
                file.delete()
                Result.failure()
            }
        }
    }

    companion object {
        const val KEY_SESSION_ID = "sessionId"
        const val KEY_RECORDING_ID = "recordingId"
        const val KEY_FILE_PATH = "filePath"
    }
}
