package pl.zpi.seniorassistant.core.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import android.telephony.SubscriptionManager
import android.util.Log
import pl.zpi.seniorassistant.core.sync.MmsDownloadWorker
import pl.zpi.seniorassistant.data.mms.MmsTransport
import pl.zpi.seniorassistant.data.mms.pdu.MmsPduParser

class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
        if (intent.type != MMS_MIME_TYPE) return

        val pdu = intent.getByteArrayExtra(EXTRA_DATA) ?: return
        val notification = MmsPduParser.parseNotificationInd(pdu)
        if (notification == null) {
            Log.w(TAG, "Ignoring WAP push that is not an MMS notification")
            return
        }

        MmsDownloadWorker.enqueue(context, notification, subscriptionId(intent))
    }

    private fun subscriptionId(intent: Intent): Int {
        val legacy = intent.getIntExtra(EXTRA_LEGACY_SUBSCRIPTION, MmsTransport.NO_SUBSCRIPTION)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            intent.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, legacy)
        } else {
            legacy
        }
    }

    private companion object {
        const val TAG = "MmsReceiver"
        const val MMS_MIME_TYPE = "application/vnd.wap.mms-message"
        const val EXTRA_DATA = "data"
        const val EXTRA_LEGACY_SUBSCRIPTION = "subscription"
    }
}
