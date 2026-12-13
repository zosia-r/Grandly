package pl.zpi.seniorassistant.data.sms

import android.content.ContentValues
import android.content.Context
import android.provider.Telephony
import android.telephony.SmsManager

object SystemSms {

    fun send(context: Context, number: String, message: String) {
        if (number.isBlank() || message.isBlank()) return

        try {
            val smsManager = context.getSystemService(SmsManager::class.java)
            smsManager?.sendTextMessage(number, null, message, null, null)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun saveSent(context: Context, phoneNumber: String, body: String) {
        save(context, phoneNumber, body, read = 1, type = Telephony.Sms.MESSAGE_TYPE_SENT)
    }

    fun saveIncoming(context: Context, phoneNumber: String, body: String) {
        save(context, phoneNumber, body, read = 0, type = Telephony.Sms.MESSAGE_TYPE_INBOX)
    }

    private fun save(context: Context, phoneNumber: String, body: String, read: Int, type: Int) {
        try {
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, phoneNumber)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, System.currentTimeMillis())
                put(Telephony.Sms.READ, read)
                put(Telephony.Sms.TYPE, type)
            }
            context.contentResolver.insert(Telephony.Sms.CONTENT_URI, values)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
