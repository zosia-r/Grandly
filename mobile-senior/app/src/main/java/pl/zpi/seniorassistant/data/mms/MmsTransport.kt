package pl.zpi.seniorassistant.data.mms

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

class MmsTransport @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun send(file: File, subscriptionId: Int = NO_SUBSCRIPTION): Boolean {
        val uri = MmsFileProvider.uriFor(context, file)
        val resultCode = awaitResult { pendingIntent ->
            smsManager(subscriptionId).sendMultimediaMessage(context, uri, null, null, pendingIntent)
        }
        Log.i(TAG, "Send finished with result=$resultCode")
        return resultCode == Activity.RESULT_OK
    }

    suspend fun send(pdu: ByteArray, subscriptionId: Int = NO_SUBSCRIPTION): Boolean {
        val file = MmsFileProvider.newFile(context, "send")
        return try {
            withContext(Dispatchers.IO) { file.writeBytes(pdu) }
            send(file, subscriptionId)
        } finally {
            file.delete()
        }
    }

    suspend fun download(locationUrl: String, subscriptionId: Int = NO_SUBSCRIPTION): ByteArray? {
        val file = MmsFileProvider.newFile(context, "download")
        return try {
            val uri = MmsFileProvider.uriFor(context, file)
            val resultCode = awaitResult { pendingIntent ->
                smsManager(subscriptionId).downloadMultimediaMessage(context, locationUrl, uri, null, pendingIntent)
            }
            Log.i(TAG, "Download finished with result=$resultCode size=${file.length()}")
            if (resultCode != null && resultCode != Activity.RESULT_OK) return null
            withContext(Dispatchers.IO) {
                if (file.exists() && file.length() > 0) file.readBytes() else null
            }
        } finally {
            file.delete()
        }
    }

    private suspend fun awaitResult(start: (PendingIntent) -> Unit): Int? {
        val requestId = UUID.randomUUID().toString()
        val result = MmsResultBus.register(requestId)

        val intent = Intent(context, MmsResultReceiver::class.java)
            .setAction("$ACTION_RESULT.$requestId")
            .putExtra(MmsResultReceiver.EXTRA_REQUEST_ID, requestId)
        val flags = PendingIntent.FLAG_ONE_SHOT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val pendingIntent = PendingIntent.getBroadcast(context, requestId.hashCode(), intent, flags)

        try {
            start(pendingIntent)
        } catch (e: Exception) {
            Log.e(TAG, "MMS request failed to start", e)
            MmsResultBus.cancel(requestId)
            return null
        }

        return try {
            withTimeoutOrNull(TIMEOUT_MS.milliseconds) { result.await() }
        } finally {
            MmsResultBus.cancel(requestId)
        }
    }

    private fun smsManager(subscriptionId: Int): SmsManager {
        val hasSubscription = subscriptionId != NO_SUBSCRIPTION
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(SmsManager::class.java)
            if (hasSubscription) manager.createForSubscriptionId(subscriptionId) else manager
        } else {
            @Suppress("DEPRECATION")
            if (hasSubscription) SmsManager.getSmsManagerForSubscriptionId(subscriptionId) else SmsManager.getDefault()
        }
    }

    companion object {
        private const val TAG = "MmsTransport"
        private const val TIMEOUT_MS = 5 * 60 * 1000L
        private const val ACTION_RESULT = "pl.zpi.seniorassistant.MMS_RESULT"
        const val NO_SUBSCRIPTION = SubscriptionManager.INVALID_SUBSCRIPTION_ID
    }
}
