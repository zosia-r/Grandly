package pl.zpi.seniorassistant.core.sync

import android.content.Context
import android.net.Uri
import android.provider.Telephony
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import pl.zpi.seniorassistant.data.mms.MmsStore
import pl.zpi.seniorassistant.data.mms.MmsTransport
import java.io.File

@HiltWorker
class MmsSendWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val transport: MmsTransport,
    private val store: MmsStore
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val messageUri = inputData.getString(KEY_MESSAGE_URI)?.let(Uri::parse) ?: return Result.failure()
        val file = inputData.getString(KEY_FILE_PATH)?.let(::File)

        if (file == null || !file.exists()) {
            Log.w(TAG, "PDU file missing for $messageUri")
            store.moveToBox(messageUri, Telephony.Mms.MESSAGE_BOX_FAILED)
            return Result.failure()
        }

        val sent = try {
            transport.send(file)
        } finally {
            file.delete()
        }

        Log.i(TAG, "MMS $messageUri sent=$sent")
        store.moveToBox(
            messageUri,
            if (sent) Telephony.Mms.MESSAGE_BOX_SENT else Telephony.Mms.MESSAGE_BOX_FAILED
        )
        return Result.success()
    }

    companion object {
        private const val TAG = "MmsSendWorker"
        private const val KEY_MESSAGE_URI = "messageUri"
        private const val KEY_FILE_PATH = "filePath"

        fun enqueue(context: Context, messageUri: Uri, pduFile: File) {
            val request = OneTimeWorkRequestBuilder<MmsSendWorker>()
                .setInputData(
                    workDataOf(
                        KEY_MESSAGE_URI to messageUri.toString(),
                        KEY_FILE_PATH to pduFile.absolutePath
                    )
                )
                .build()
            WorkManager.getInstance(context).enqueue(request)
        }
    }
}
