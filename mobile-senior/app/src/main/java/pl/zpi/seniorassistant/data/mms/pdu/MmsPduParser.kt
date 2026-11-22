package pl.zpi.seniorassistant.data.mms.pdu

import android.util.Log

object MmsPduParser {
    private const val TAG = "MmsPduParser"

    fun parseNotificationInd(pdu: ByteArray): NotificationInd? = try {
        val headers = parseHeaders(WspReader(pdu))
        val transactionId = headers.transactionId
        val contentLocation = headers.contentLocation
        if (headers.messageType != MmsHeaders.TYPE_NOTIFICATION_IND || transactionId == null || contentLocation == null) {
            null
        } else {
            NotificationInd(transactionId, contentLocation, headers.from, headers.messageSize)
        }
    } catch (e: MmsPduException) {
        Log.w(TAG, "Invalid notification PDU", e)
        null
    }

    fun parseRetrieveConf(pdu: ByteArray): RetrieveConf? = try {
        val headers = parseHeaders(WspReader(pdu))
        val contentType = headers.contentType
        val body = headers.body
        if (headers.messageType != MmsHeaders.TYPE_RETRIEVE_CONF || contentType == null || body == null) {
            null
        } else {
            val parts = if (ContentTypes.isMultipart(contentType.mediaType)) {
                parseMultipart(body)
            } else {
                listOf(MmsPart(contentType.mediaType, body.rest(), contentType.charset, contentType.name))
            }
            RetrieveConf(
                from = headers.from,
                date = headers.date,
                messageId = headers.messageId,
                subject = headers.subject,
                contentType = contentType.mediaType,
                parts = parts
            )
        }
    } catch (e: MmsPduException) {
        Log.w(TAG, "Invalid retrieve-conf PDU", e)
        null
    }

    private class Headers {
        var messageType: Int? = null
        var transactionId: String? = null
        var contentLocation: String? = null
        var from: String? = null
        var messageSize: Long? = null
        var date: Long? = null
        var messageId: String? = null
        var subject: String? = null
        var contentType: ContentType? = null
        var body: WspReader? = null
    }

    private class ContentType(
        val mediaType: String,
        val charset: Int? = null,
        val name: String? = null
    )

    private fun parseHeaders(reader: WspReader): Headers {
        val headers = Headers()
        try {
            readHeaderFields(reader, headers)
        } catch (e: MmsPduException) {
            if (headers.contentType != null) throw e
            Log.w(TAG, "Stopped reading headers early", e)
        }
        return headers
    }

    private fun readHeaderFields(reader: WspReader, headers: Headers) {
        while (reader.hasMore) {
            val field = reader.octet()
            if (field < 0x80) {
                if (field != 0) reader.skipUntilNull()
                reader.skipValue()
                continue
            }
            when (field) {
                MmsHeaders.MESSAGE_TYPE -> headers.messageType = reader.octet()
                MmsHeaders.TRANSACTION_ID -> headers.transactionId = reader.textString()
                MmsHeaders.CONTENT_LOCATION -> headers.contentLocation = reader.textString()
                MmsHeaders.FROM -> headers.from = readFrom(reader)
                MmsHeaders.MESSAGE_SIZE -> headers.messageSize = reader.longInteger()
                MmsHeaders.DATE -> headers.date = reader.longInteger()
                MmsHeaders.MESSAGE_ID -> headers.messageId = reader.textString()
                MmsHeaders.SUBJECT -> headers.subject = reader.encodedString()
                MmsHeaders.CONTENT_TYPE -> {
                    headers.contentType = readContentType(reader)
                    headers.body = reader
                    break
                }
                else -> reader.skipValue()
            }
        }
    }

    private fun readFrom(reader: WspReader): String? {
        val length = reader.valueLength()
        val stop = reader.position + length
        val token = reader.octet()
        val address = if (token == MmsHeaders.ADDRESS_PRESENT && reader.position < stop) {
            MmsAddress.decode(reader.encodedString())
        } else {
            null
        }
        reader.seek(stop)
        return address?.takeIf { it.isNotEmpty() }
    }

    private fun readContentType(reader: WspReader): ContentType {
        val first = reader.peek()
        if (first >= 0x80) return ContentType(ContentTypes.nameOf(reader.octet() and 0x7F))
        if (first > 31) return ContentType(reader.textString())

        val length = reader.valueLength()
        val stop = reader.position + length
        val mediaType = readMediaType(reader)
        var charset: Int? = null
        var name: String? = null
        var filename: String? = null

        while (reader.position < stop) {
            val key = reader.peek()
            if (key < 0x80) {
                reader.textString()
                reader.skipValue()
                continue
            }
            reader.octet()
            when (key) {
                MmsHeaders.PARAM_CHARSET -> charset = readCharset(reader)
                MmsHeaders.PARAM_NAME, MmsHeaders.PARAM_NAME_V14 -> name = reader.textString()
                MmsHeaders.PARAM_FILENAME, MmsHeaders.PARAM_FILENAME_V14 -> filename = reader.textString()
                else -> reader.skipValue()
            }
        }
        reader.seek(stop)
        return ContentType(mediaType, charset, name ?: filename)
    }

    private fun readCharset(reader: WspReader): Int? {
        if (reader.peek() in 32..127) {
            reader.textString()
            return null
        }
        return reader.integerValue().toInt()
    }

    private fun readMediaType(reader: WspReader): String {
        val first = reader.peek()
        return when {
            first >= 0x80 -> ContentTypes.nameOf(reader.octet() and 0x7F)
            first > 31 -> reader.textString()
            else -> ContentTypes.nameOf(reader.longInteger().toInt())
        }
    }

    private fun parseMultipart(reader: WspReader): List<MmsPart> {
        val count = reader.uintvar().toInt()
        val parts = ArrayList<MmsPart>(count)
        repeat(count) {
            val headersLength = reader.uintvar().toInt()
            val dataLength = reader.uintvar().toInt()
            val headersEnd = reader.position + headersLength
            val type = readContentType(reader)
            var contentId: String? = null
            var contentLocation: String? = null

            while (reader.position < headersEnd) {
                val field = reader.octet()
                when {
                    field == MmsHeaders.PART_CONTENT_ID -> contentId = reader.textString()
                    field == MmsHeaders.PART_CONTENT_LOCATION -> contentLocation = reader.textString()
                    field < 0x80 -> {
                        if (field != 0) reader.skipUntilNull()
                        reader.skipValue()
                    }
                    else -> reader.skipValue()
                }
            }
            reader.seek(headersEnd)

            parts.add(
                MmsPart(
                    contentType = type.mediaType,
                    data = reader.bytes(dataLength),
                    charset = type.charset,
                    name = type.name ?: contentLocation,
                    contentId = contentId,
                    contentLocation = contentLocation
                )
            )
        }
        return parts
    }
}
