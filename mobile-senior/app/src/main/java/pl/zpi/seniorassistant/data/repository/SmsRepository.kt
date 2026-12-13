package pl.zpi.seniorassistant.data.repository

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import pl.zpi.seniorassistant.core.utils.PhoneUtils
import pl.zpi.seniorassistant.data.model.SmsMessage
import pl.zpi.seniorassistant.data.sms.SystemSms
import javax.inject.Inject

class SmsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mmsRepository: MmsRepository
) {
    suspend fun getRecentSmsSenders(): List<String> = withContext(Dispatchers.IO) {
        val senders = mutableSetOf<String>()
        try {
            val cursor = context.contentResolver.query(
                android.provider.Telephony.Sms.CONTENT_URI,
                arrayOf(android.provider.Telephony.Sms.ADDRESS),
                null,
                null,
                "${android.provider.Telephony.Sms.DATE} DESC LIMIT 50"
            )
            cursor?.use {
                val addressIdx = it.getColumnIndex(android.provider.Telephony.Sms.ADDRESS)
                if (addressIdx >= 0) {
                    while (it.moveToNext()) {
                        val address = it.getString(addressIdx)
                        if (!address.isNullOrBlank()) {
                            senders.add(address)
                            if (senders.size >= 10) break
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("SmsRepository", "Error getting recent SMS senders", e)
        }
        return@withContext senders.toList()
    }

    suspend fun getMessagesForNumber(phoneNumber: String): List<SmsMessage> = withContext(Dispatchers.IO) {
        val messages = mutableListOf<SmsMessage>()
        val cleanDigits = phoneNumber.replace(Regex("\\D"), "")
        val lastDigits = if (cleanDigits.length > 9) cleanDigits.takeLast(9) else cleanDigits

        val isAlphanumeric = PhoneUtils.isAlphanumericSender(phoneNumber)

        val selection = when {
            isAlphanumeric -> "${android.provider.Telephony.Sms.ADDRESS} = ? COLLATE NOCASE"
            lastDigits.isNotEmpty() -> "${android.provider.Telephony.Sms.ADDRESS} LIKE ?"
            else -> null
        }

        val selectionArgs = when {
            isAlphanumeric -> arrayOf(phoneNumber.trim())
            lastDigits.isNotEmpty() -> arrayOf("%$lastDigits%")
            else -> null
        }

        val cursor = context.contentResolver.query(
            android.provider.Telephony.Sms.CONTENT_URI,
            arrayOf(
                android.provider.Telephony.Sms._ID,
                android.provider.Telephony.Sms.ADDRESS,
                android.provider.Telephony.Sms.BODY,
                android.provider.Telephony.Sms.DATE,
                android.provider.Telephony.Sms.TYPE
            ),
            selection,
            selectionArgs,
            "${android.provider.Telephony.Sms.DATE} ASC"
        )

        cursor?.use {
            val idIdx = it.getColumnIndexOrThrow(android.provider.Telephony.Sms._ID)
            val addressIdx = it.getColumnIndexOrThrow(android.provider.Telephony.Sms.ADDRESS)
            val bodyIdx = it.getColumnIndexOrThrow(android.provider.Telephony.Sms.BODY)
            val dateIdx = it.getColumnIndexOrThrow(android.provider.Telephony.Sms.DATE)
            val typeIdx = it.getColumnIndexOrThrow(android.provider.Telephony.Sms.TYPE)

            while (it.moveToNext()) {
                val senderAddress = it.getString(addressIdx) ?: ""
                if (PhoneUtils.isSamePhoneNumber(senderAddress, phoneNumber)) {
                    val type = it.getInt(typeIdx)
                    messages.add(
                        SmsMessage(
                            id = it.getLong(idIdx),
                            body = it.getString(bodyIdx) ?: "",
                            timestamp = it.getLong(dateIdx),
                            isFromMe = (type == android.provider.Telephony.Sms.MESSAGE_TYPE_SENT)
                        )
                    )
                }
            }
        }
        return@withContext (messages + mmsRepository.getMessagesForNumber(phoneNumber)).sortedBy { it.timestamp }
    }

    fun sendSms(phoneNumber: String, body: String) {
        SystemSms.send(context, phoneNumber, body)
        SystemSms.saveSent(context, phoneNumber, body)
    }

    fun observeMessageChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        context.contentResolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, observer)
        context.contentResolver.registerContentObserver(Telephony.Mms.CONTENT_URI, true, observer)
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }
}
