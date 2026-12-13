package pl.zpi.seniorassistant.core.sync

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.core.notifications.MessageNotifier
import pl.zpi.seniorassistant.data.mms.MmsStore
import pl.zpi.seniorassistant.data.mms.MmsTransport
import pl.zpi.seniorassistant.data.mms.pdu.ContentTypes
import pl.zpi.seniorassistant.data.mms.pdu.MmsPduComposer
import pl.zpi.seniorassistant.data.mms.pdu.MmsPduParser
import pl.zpi.seniorassistant.data.mms.pdu.NotificationInd
import pl.zpi.seniorassistant.data.mms.pdu.RetrieveConf
import java.util.concurrent.TimeUnit

@HiltWorker
class MmsDownloadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val transport: MmsTransport,
    private val store: MmsStore
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val notification = readNotification() ?: return Result.failure()
        val subscriptionId = inputData.getInt(KEY_SUBSCRIPTION_ID, MmsTransport.NO_SUBSCRIPTION)

        val pdu = transport.download(notification.contentLocation, subscriptionId)
        val conf = pdu?.let(MmsPduParser::parseRetrieveConf)
        if (conf == null) {
            Log.w(TAG, "Download failed: tr=${notification.transactionId} attempt=$runAttemptCount")
            if (runAttemptCount + 1 < MAX_ATTEMPTS) return Result.retry()
            notification.from?.let {
                MessageNotifier.showMessageNotification(
                    applicationContext,
                    it,
                    applicationContext.getString(R.string.mms_download_failed)
                )
            }
            return Result.failure()
        }

        val messageUri = store.insertIncoming(conf, notification, subscriptionId)
        if (messageUri == null) {
            Log.e(TAG, "Could not store MMS tr=${notification.transactionId}")
            return Result.failure()
        }

        transport.send(MmsPduComposer.notifyRespInd(notification.transactionId), subscriptionId)

        val sender = conf.from ?: notification.from
        if (sender != null) {
            MessageNotifier.showMessageNotification(applicationContext, sender, notificationBody(conf))
        }
        return Result.success()
    }

    private fun readNotification(): NotificationInd? {
        val transactionId = inputData.getString(KEY_TRANSACTION_ID) ?: return null
        val contentLocation = inputData.getString(KEY_CONTENT_LOCATION) ?: return null
        val size = inputData.getLong(KEY_MESSAGE_SIZE, -1L).takeIf { it >= 0 }
        return NotificationInd(transactionId, contentLocation, inputData.getString(KEY_FROM), size)
    }

    private fun notificationBody(conf: RetrieveConf): String {
        val text = conf.parts
            .filter { it.contentType == ContentTypes.TEXT_PLAIN }
            .mapNotNull { it.text?.trim()?.takeIf(String::isNotEmpty) }
            .joinToString("\n")
        val hasImage = conf.parts.any { it.contentType.startsWith("image/") }
        val photoLabel = applicationContext.getString(R.string.mms_photo)
        return when {
            hasImage && text.isNotEmpty() -> "$photoLabel\n$text"
            hasImage -> photoLabel
            text.isNotEmpty() -> text
            else -> photoLabel
        }
    }

    companion object {
        private const val TAG = "MmsDownloadWorker"
        private const val MAX_ATTEMPTS = 5
        private const val KEY_TRANSACTION_ID = "transactionId"
        private const val KEY_CONTENT_LOCATION = "contentLocation"
        private const val KEY_FROM = "from"
        private const val KEY_MESSAGE_SIZE = "messageSize"
        private const val KEY_SUBSCRIPTION_ID = "subscriptionId"

        fun enqueue(context: Context, notification: NotificationInd, subscriptionId: Int) {
            val request = OneTimeWorkRequestBuilder<MmsDownloadWorker>()
                .setInputData(
                    workDataOf(
                        KEY_TRANSACTION_ID to notification.transactionId,
                        KEY_CONTENT_LOCATION to notification.contentLocation,
                        KEY_FROM to notification.from,
                        KEY_MESSAGE_SIZE to (notification.messageSize ?: -1L),
                        KEY_SUBSCRIPTION_ID to subscriptionId
                    )
                )
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "mms_download_${notification.transactionId}",
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }
}
