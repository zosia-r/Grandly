package pl.zpi.seniorassistant.data.repository

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.BaseColumns
import android.provider.Telephony
import android.telephony.SmsManager
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.zpi.seniorassistant.core.sync.MmsSendWorker
import pl.zpi.seniorassistant.core.utils.PhoneUtils
import pl.zpi.seniorassistant.data.mms.MmsFileProvider
import pl.zpi.seniorassistant.data.mms.MmsImagePreparer
import pl.zpi.seniorassistant.data.mms.MmsStore
import pl.zpi.seniorassistant.data.mms.pdu.ContentTypes
import pl.zpi.seniorassistant.data.mms.pdu.MmsCharsets
import pl.zpi.seniorassistant.data.mms.pdu.MmsPart
import pl.zpi.seniorassistant.data.mms.pdu.MmsPduComposer
import pl.zpi.seniorassistant.data.model.MessageAttachment
import pl.zpi.seniorassistant.data.model.MessageStatus
import pl.zpi.seniorassistant.data.model.SmsMessage
import java.util.UUID
import javax.inject.Inject

const val MMS_MAX_IMAGES = 5

class MmsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val imagePreparer: MmsImagePreparer,
    private val store: MmsStore
) {
    suspend fun getMessagesForNumber(phoneNumber: String): List<SmsMessage> = withContext(Dispatchers.IO) {
        try {
            val threadIds = findThreadIds(phoneNumber)
            if (threadIds.isEmpty()) return@withContext emptyList()
            val rows = queryMessages(threadIds)
            if (rows.isEmpty()) return@withContext emptyList()
            val parts = queryParts(rows.map { it.id })
            rows.map { row -> row.toMessage(parts[row.id].orEmpty()) }
        } catch (e: Exception) {
            Log.e(TAG, "Error reading MMS", e)
            emptyList()
        }
    }

    suspend fun sendMms(phoneNumbers: List<String>, imageUris: List<Uri>, text: String): Int = withContext(Dispatchers.IO) {
        if (phoneNumbers.isEmpty() || imageUris.isEmpty()) return@withContext 0
        val budget = (maxMessageSize() - MESSAGE_OVERHEAD_BYTES) / imageUris.size
        val images = imageUris.mapNotNull { imagePreparer.prepare(it, budget) }
        if (images.size != imageUris.size) return@withContext 0
        val parts = buildParts(images, text.trim())
        phoneNumbers.count { queueMessage(it, parts) }
    }

    private fun queueMessage(phoneNumber: String, parts: List<MmsPart>): Boolean {
        val transactionId = "T" + UUID.randomUUID().toString().replace("-", "").take(TRANSACTION_ID_LENGTH)
        val pdu = MmsPduComposer.sendReq(phoneNumber, transactionId, parts)
        val messageUri = store.insertOutgoing(phoneNumber, transactionId, parts) ?: return false

        val file = MmsFileProvider.newFile(context, "send")
        try {
            file.writeBytes(pdu)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to write MMS PDU", e)
            store.moveToBox(messageUri, Telephony.Mms.MESSAGE_BOX_FAILED)
            return false
        }
        MmsSendWorker.enqueue(context, messageUri, file)
        return true
    }

    private fun maxMessageSize(): Int {
        val carrierLimit = try {
            val manager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            @Suppress("DEPRECATION")
            manager.carrierConfigValues.getInt(SmsManager.MMS_CONFIG_MAX_MESSAGE_SIZE, DEFAULT_MAX_MESSAGE_BYTES)
        } catch (e: Exception) {
            DEFAULT_MAX_MESSAGE_BYTES
        }
        return carrierLimit.coerceIn(MIN_MAX_MESSAGE_BYTES, MAX_MAX_MESSAGE_BYTES)
    }

    private class MessageRow(val id: Long, val dateSeconds: Long, val box: Int)

    private class PartRow(val id: Long, val contentType: String, val text: String?)

    private fun findThreadIds(phoneNumber: String): List<Long> {
        val addressIds = mutableSetOf<String>()
        context.contentResolver.query(
            CANONICAL_ADDRESSES_URI,
            arrayOf(BaseColumns._ID, Telephony.CanonicalAddressesColumns.ADDRESS),
            null,
            null,
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                if (PhoneUtils.isSamePhoneNumber(cursor.getString(1), phoneNumber)) {
                    addressIds.add(cursor.getLong(0).toString())
                }
            }
        }
        if (addressIds.isEmpty()) return emptyList()

        val threadIds = mutableListOf<Long>()
        context.contentResolver.query(
            THREADS_URI,
            arrayOf(Telephony.Threads._ID, Telephony.Threads.RECIPIENT_IDS),
            null,
            null,
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val recipients = cursor.getString(1).orEmpty().trim().split(" ")
                if (recipients.size == 1 && recipients[0] in addressIds) {
                    threadIds.add(cursor.getLong(0))
                }
            }
        }
        return threadIds
    }

    private fun queryMessages(threadIds: List<Long>): List<MessageRow> {
        val rows = mutableListOf<MessageRow>()
        context.contentResolver.query(
            Telephony.Mms.CONTENT_URI,
            arrayOf(Telephony.Mms._ID, Telephony.Mms.DATE, Telephony.Mms.MESSAGE_BOX),
            "${Telephony.Mms.THREAD_ID} IN (${threadIds.joinToString(",")}) AND ${Telephony.Mms.MESSAGE_TYPE} IN (?, ?)",
            arrayOf(
                MmsStore.MESSAGE_TYPE_SEND_REQ.toString(),
                MmsStore.MESSAGE_TYPE_RETRIEVE_CONF.toString()
            ),
            "${Telephony.Mms.DATE} ASC"
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(Telephony.Mms._ID)
            val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Mms.DATE)
            val boxIdx = cursor.getColumnIndexOrThrow(Telephony.Mms.MESSAGE_BOX)
            while (cursor.moveToNext()) {
                rows.add(MessageRow(cursor.getLong(idIdx), cursor.getLong(dateIdx), cursor.getInt(boxIdx)))
            }
        }
        return rows
    }

    private fun queryParts(messageIds: List<Long>): Map<Long, List<PartRow>> {
        val parts = mutableMapOf<Long, MutableList<PartRow>>()
        messageIds.chunked(QUERY_CHUNK).forEach { chunk ->
            context.contentResolver.query(
                PART_URI,
                arrayOf(
                    Telephony.Mms.Part._ID,
                    Telephony.Mms.Part.MSG_ID,
                    Telephony.Mms.Part.CONTENT_TYPE,
                    Telephony.Mms.Part.TEXT
                ),
                "${Telephony.Mms.Part.MSG_ID} IN (${chunk.joinToString(",")})",
                null,
                "${Telephony.Mms.Part._ID} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(Telephony.Mms.Part._ID)
                val messageIdx = cursor.getColumnIndexOrThrow(Telephony.Mms.Part.MSG_ID)
                val typeIdx = cursor.getColumnIndexOrThrow(Telephony.Mms.Part.CONTENT_TYPE)
                val textIdx = cursor.getColumnIndexOrThrow(Telephony.Mms.Part.TEXT)
                while (cursor.moveToNext()) {
                    val part = PartRow(
                        id = cursor.getLong(idIdx),
                        contentType = cursor.getString(typeIdx).orEmpty().lowercase(),
                        text = cursor.getString(textIdx)
                    )
                    parts.getOrPut(cursor.getLong(messageIdx)) { mutableListOf() }.add(part)
                }
            }
        }
        return parts
    }

    private fun MessageRow.toMessage(parts: List<PartRow>): SmsMessage {
        val body = parts
            .filter { it.contentType == ContentTypes.TEXT_PLAIN }
            .mapNotNull { it.text?.trim()?.takeIf(String::isNotEmpty) }
            .joinToString("\n")
        val attachments = parts
            .filter { it.contentType.startsWith("image/") }
            .map { MessageAttachment(Uri.withAppendedPath(PART_URI, it.id.toString()), it.contentType) }
        val status = when (box) {
            Telephony.Mms.MESSAGE_BOX_OUTBOX -> MessageStatus.SENDING
            Telephony.Mms.MESSAGE_BOX_FAILED -> MessageStatus.FAILED
            else -> MessageStatus.DONE
        }
        return SmsMessage(
            id = id,
            body = body,
            timestamp = dateSeconds * 1000,
            isFromMe = box != Telephony.Mms.MESSAGE_BOX_INBOX,
            isMms = true,
            attachments = attachments,
            status = status
        )
    }

    private fun buildParts(images: List<ByteArray>, text: String): List<MmsPart> {
        val imageParts = images.mapIndexed { index, data ->
            val name = "image${index + 1}.jpg"
            MmsPart(
                contentType = ContentTypes.IMAGE_JPEG,
                data = data,
                name = name,
                contentId = "<image${index + 1}>",
                contentLocation = name
            )
        }
        val textPart = text.takeIf { it.isNotEmpty() }?.let {
            MmsPart(
                contentType = ContentTypes.TEXT_PLAIN,
                data = it.toByteArray(Charsets.UTF_8),
                charset = MmsCharsets.UTF_8,
                name = TEXT_NAME,
                contentId = "<text>",
                contentLocation = TEXT_NAME
            )
        }
        val smilPart = MmsPart(
            contentType = ContentTypes.SMIL,
            data = buildSmil(imageParts.mapNotNull { it.contentLocation }, hasText = textPart != null)
                .toByteArray(Charsets.UTF_8),
            charset = MmsCharsets.UTF_8,
            name = SMIL_NAME,
            contentId = "<smil>",
            contentLocation = SMIL_NAME
        )
        return listOf(smilPart) + imageParts + listOfNotNull(textPart)
    }

    private fun buildSmil(imageNames: List<String>, hasText: Boolean): String {
        val textRegion = if (hasText) "<region id=\"Text\" top=\"70%\" left=\"0\" height=\"30%\" width=\"100%\" fit=\"scroll\"/>" else ""
        val slides = imageNames.mapIndexed { index, name ->
            val textElement = if (hasText && index == 0) "<text src=\"$TEXT_NAME\" region=\"Text\"/>" else ""
            "<par dur=\"5000ms\"><img src=\"$name\" region=\"Image\"/>$textElement</par>"
        }.joinToString("")
        return "<smil><head><layout><root-layout/>" +
            "<region id=\"Image\" top=\"0\" left=\"0\" height=\"${if (hasText) "70%" else "100%"}\" width=\"100%\" fit=\"meet\"/>" +
            textRegion +
            "</layout></head><body>" +
            slides +
            "</body></smil>"
    }

    private companion object {
        const val TAG = "MmsRepository"
        const val QUERY_CHUNK = 200
        const val TRANSACTION_ID_LENGTH = 16
        const val MESSAGE_OVERHEAD_BYTES = 16 * 1024
        const val DEFAULT_MAX_MESSAGE_BYTES = 300 * 1024
        const val MIN_MAX_MESSAGE_BYTES = 100 * 1024
        const val MAX_MAX_MESSAGE_BYTES = 1024 * 1024
        const val TEXT_NAME = "text.txt"
        const val SMIL_NAME = "smil.xml"
        val PART_URI: Uri by lazy { Uri.parse("content://mms/part") }
        val CANONICAL_ADDRESSES_URI: Uri by lazy { Uri.parse("content://mms-sms/canonical-addresses") }
        val THREADS_URI: Uri by lazy { Uri.parse("content://mms-sms/conversations?simple=true") }
    }
}
