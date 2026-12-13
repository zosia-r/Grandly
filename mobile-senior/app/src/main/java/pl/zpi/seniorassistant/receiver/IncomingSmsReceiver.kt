package pl.zpi.seniorassistant.receiver

import android.app.Service
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.provider.Telephony
import pl.zpi.seniorassistant.core.notifications.MessageNotifier
import pl.zpi.seniorassistant.data.sms.SystemSms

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

        SystemSms.saveIncoming(context, phone, body)
        MessageNotifier.showMessageNotification(context, phone, body)
    }
}

class HeadlessSmsSendService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
}
