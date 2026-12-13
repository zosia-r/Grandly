package pl.zpi.seniorassistant.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import pl.zpi.seniorassistant.data.repository.VoiceRepository

@HiltWorker
class VoiceCompleteWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val repository: VoiceRepository
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val sessionId = inputData.getString(VoiceUploadWorker.KEY_SESSION_ID) ?: return Result.failure()

        return if (repository.completeSession(sessionId)) {
            Result.success()
        } else if (runAttemptCount >= MAX_ATTEMPTS) {
            Result.failure()
        } else {
            Result.retry()
        }
    }

    private companion object {
        const val MAX_ATTEMPTS = 5
    }
}
