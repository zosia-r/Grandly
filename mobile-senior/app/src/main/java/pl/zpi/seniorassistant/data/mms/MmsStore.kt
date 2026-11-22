package pl.zpi.seniorassistant.data.mms

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.Telephony
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import pl.zpi.seniorassistant.data.mms.pdu.ContentTypes
import pl.zpi.seniorassistant.data.mms.pdu.MmsCharsets
import pl.zpi.seniorassistant.data.mms.pdu.MmsPart
import pl.zpi.seniorassistant.data.mms.pdu.NotificationInd
import pl.zpi.seniorassistant.data.mms.pdu.RetrieveConf
import javax.inject.Inject

class MmsStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val resolver get() = context.contentResolver

    fun insertIncoming(conf: RetrieveConf, notification: NotificationInd, subscriptionId: Int): Uri? {
        val sender = conf.from ?: notification.from ?: return null
        val nowSeconds = System.currentTimeMillis() / 1000
        val values = baseValues(sender, Telephony.Mms.MESSAGE_BOX_INBOX, MESSAGE_TYPE_RETRIEVE_CONF) ?: return null
        values.apply {
            put(Telephony.Mms.DATE, nowSeconds)
            put(Telephony.Mms.DATE_SENT, conf.date ?: nowSeconds)
            put(Telephony.Mms.READ, 0)
            put(Telephony.Mms.SEEN, 0)
            put(Telephony.Mms.MESSAGE_ID, conf.messageId)
            put(Telephony.Mms.TRANSACTION_ID, notification.transactionId)
            put(Telephony.Mms.CONTENT_LOCATION, notification.contentLocation)
            put(Telephony.Mms.CONTENT_TYPE, conf.contentType)
            put(Telephony.Mms.SUBSCRIPTION_ID, subscriptionId)
            notification.messageSize?.let { put(Telephony.Mms.MESSAGE_SIZE, it) }
            conf.subject?.let {
                put(Telephony.Mms.SUBJECT, String(it.toByteArray(Charsets.UTF_8), Charsets.ISO_8859_1))
                put(Telephony.Mms.SUBJECT_CHARSET, MmsCharsets.UTF_8)
            }
        }
        return insertMessage(values, sender, ADDRESS_TYPE_FROM, conf.parts)
    }

    fun insertOutgoing(recipient: String, transactionId: String, parts: List<MmsPart>): Uri? {
        val values = baseValues(recipient, Telephony.Mms.MESSAGE_BOX_OUTBOX, MESSAGE_TYPE_SEND_REQ) ?: return null
        values.apply {
            put(Telephony.Mms.DATE, System.currentTimeMillis() / 1000)
            put(Telephony.Mms.READ, 1)
            put(Telephony.Mms.SEEN, 1)
            put(Telephony.Mms.TRANSACTION_ID, transactionId)
            put(Telephony.Mms.CONTENT_TYPE, ContentTypes.MULTIPART_RELATED)
        }
        return insertMessage(values, recipient, ADDRESS_TYPE_TO, parts)
    }

    fun moveToBox(messageUri: Uri, box: Int) {
        try {
            val values = ContentValues().apply { put(Telephony.Mms.MESSAGE_BOX, box) }
            resolver.update(messageUri, values, null, null)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update MMS box", e)
        }
    }

    private fun baseValues(address: String, box: Int, messageType: Int): ContentValues? {
        val threadId = try {
            Telephony.Threads.getOrCreateThreadId(context, address)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to resolve thread for MMS", e)
            return null
        }
        return ContentValues().apply {
            put(Telephony.Mms.THREAD_ID, threadId)
            put(Telephony.Mms.MESSAGE_BOX, box)
            put(Telephony.Mms.MESSAGE_TYPE, messageType)
            put(Telephony.Mms.MMS_VERSION, MMS_VERSION)
            put(Telephony.Mms.MESSAGE_CLASS, MESSAGE_CLASS_PERSONAL)
            put(Telephony.Mms.PRIORITY, PRIORITY_NORMAL)
            put(Telephony.Mms.DELIVERY_REPORT, VALUE_NO)
            put(Telephony.Mms.READ_REPORT, VALUE_NO)
        }
    }

    private fun insertMessage(values: ContentValues, address: String, addressType: Int, parts: List<MmsPart>): Uri? {
        return try {
            val messageUri = resolver.insert(Telephony.Mms.CONTENT_URI, values) ?: return null
            val messageId = ContentUris.parseId(messageUri)
            insertAddress(messageId, address, addressType)
            if (addressType == ADDRESS_TYPE_TO) insertAddress(messageId, INSERT_ADDRESS_TOKEN, ADDRESS_TYPE_FROM)
            parts.forEach { insertPart(messageId, it) }
            messageUri
        } catch (e: Exception) {
            Log.e(TAG, "Failed to store MMS", e)
            null
        }
    }

    private fun insertAddress(messageId: Long, address: String, type: Int) {
        val values = ContentValues().apply {
            put(Telephony.Mms.Addr.MSG_ID, messageId)
            put(Telephony.Mms.Addr.ADDRESS, address)
            put(Telephony.Mms.Addr.TYPE, type)
            put(Telephony.Mms.Addr.CHARSET, MmsCharsets.UTF_8)
        }
        resolver.insert(Uri.parse("content://mms/$messageId/addr"), values)
    }

    private fun insertPart(messageId: Long, part: MmsPart) {
        val values = ContentValues().apply {
            put(Telephony.Mms.Part.MSG_ID, messageId)
            put(Telephony.Mms.Part.CONTENT_TYPE, part.contentType)
            part.charset?.let { put(Telephony.Mms.Part.CHARSET, it) }
            part.name?.let {
                put(Telephony.Mms.Part.NAME, it)
                put(Telephony.Mms.Part.FILENAME, it)
            }
            part.contentId?.let { put(Telephony.Mms.Part.CONTENT_ID, it) }
            part.contentLocation?.let { put(Telephony.Mms.Part.CONTENT_LOCATION, it) }
            part.text?.let { put(Telephony.Mms.Part.TEXT, it) }
        }
        val partUri = resolver.insert(Uri.parse("content://mms/$messageId/part"), values) ?: return
        if (!part.isStoredAsText) {
            resolver.openOutputStream(partUri)?.use { it.write(part.data) }
        }
    }

    companion object {
        private const val TAG = "MmsStore"
        const val MESSAGE_TYPE_SEND_REQ = 128
        const val MESSAGE_TYPE_RETRIEVE_CONF = 132
        private const val ADDRESS_TYPE_FROM = 137
        private const val ADDRESS_TYPE_TO = 151
        private const val INSERT_ADDRESS_TOKEN = "insert-address-token"
        private const val MMS_VERSION = 18
        private const val MESSAGE_CLASS_PERSONAL = "personal"
        private const val PRIORITY_NORMAL = 129
        private const val VALUE_NO = 129
    }
}
