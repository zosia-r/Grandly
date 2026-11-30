package pl.zpi.seniorassistant.core.notifications

import android.app.Service
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.provider.Telephony
import kotlinx.coroutines.flow.MutableStateFlow

object SmsNotificationRouter {
    val pendingPhoneNumber = MutableStateFlow<String?>(null)

    fun saveSentSmsToSystemDb(context: Context, phoneNumber: String, body: String) {
        try {
            val values = ContentValues().apply {
                    put(Telephony.Sms.ADDRESS, phoneNumber)
                    put(Telephony.Sms.BODY, body)
                    put(Telephony.Sms.DATE, System.currentTimeMillis())
                    put(Telephony.Sms.READ, 1)
                    put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT)
                }
            context.contentResolver.insert(Telephony.Sms.CONTENT_URI, values)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

class IncomingSmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Telephony.Sms.Intents.SMS_DELIVER_ACTION && action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val isDefaultSms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            roleManager?.isRoleHeld(RoleManager.ROLE_SMS) == true
        } else {
            Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
        }

        if (isDefaultSms && action == Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        if (!isDefaultSms && action == Telephony.Sms.Intents.SMS_DELIVER_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        deliver(context, messages.map { it.displayOriginatingAddress to it.displayMessageBody })
    }

    internal fun deliver(context: Context, parts: List<Pair<String?, String?>>) {
        if (parts.isEmpty()) return

        var senderNumber: String? = null
        val fullBody = StringBuilder()

        for ((sender, body) in parts) {
            senderNumber = sender
            fullBody.append(body)
        }

        val phone = senderNumber ?: return
        val body = fullBody.toString()

        saveIncomingSmsToSystemDb(context, phone, body)
        MessageNotifier.showMessageNotification(context, phone, body)
    }

    private fun saveIncomingSmsToSystemDb(context: Context, phoneNumber: String, body: String) {
        try {
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, phoneNumber)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, System.currentTimeMillis())
                put(Telephony.Sms.READ, 0)
                put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
            }
            context.contentResolver.insert(Telephony.Sms.CONTENT_URI, values)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

class HeadlessSmsSendService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
}
