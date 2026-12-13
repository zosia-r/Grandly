package pl.zpi.seniorassistant.data.sync

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import pl.zpi.seniorassistant.data.audio.VOICE_DIR_NAME
import pl.zpi.seniorassistant.data.repository.VoiceUploadScheduler
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject

private const val BACKOFF_SECONDS = 30L
private const val VOICE_UPLOAD_TAG = "voice_upload"

class WorkManagerVoiceUploadScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) : VoiceUploadScheduler {
    override fun enqueue(sessionId: String, recordings: List<Pair<String, File>>) {
        if (recordings.isEmpty()) {
            Log.w("WorkManagerVoiceUploadScheduler", "Nothing to upload: session=$sessionId has no recordings")
            return
        }
        Log.i("WorkManagerVoiceUploadScheduler", "Enqueuing ${recordings.size} uploads: session=$sessionId")

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val uploads = recordings.map { (recordingId, file) ->
            OneTimeWorkRequestBuilder<VoiceUploadWorker>()
                .addTag(VOICE_UPLOAD_TAG)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
                .setInputData(
                    workDataOf(
                        VoiceUploadWorker.KEY_SESSION_ID to sessionId,
                        VoiceUploadWorker.KEY_RECORDING_ID to recordingId,
                        VoiceUploadWorker.KEY_FILE_PATH to file.absolutePath
                    )
                )
                .build()
        }

        val complete = OneTimeWorkRequestBuilder<VoiceCompleteWorker>()
            .addTag(VOICE_UPLOAD_TAG)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .setInputData(workDataOf(VoiceUploadWorker.KEY_SESSION_ID to sessionId))
            .build()

        WorkManager.getInstance(context)
            .beginUniqueWork("voice_session_$sessionId", ExistingWorkPolicy.KEEP, uploads)
            .then(complete)
            .enqueue()
    }

    override fun clearAll() {
        WorkManager.getInstance(context).cancelAllWorkByTag(VOICE_UPLOAD_TAG)
        File(context.filesDir, VOICE_DIR_NAME).deleteRecursively()
    }
}
