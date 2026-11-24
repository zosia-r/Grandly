
package pl.zpi.seniorassistant.data.mms.pdu

import java.nio.charset.Charset

class MmsPart(
    val contentType: String,
    val data: ByteArray,
    val charset: Int? = null,
    val name: String? = null,
    val contentId: String? = null,
    val contentLocation: String? = null
) {
    val isStoredAsText: Boolean
        get() = contentType == ContentTypes.TEXT_PLAIN || contentType == ContentTypes.SMIL

    val text: String?
        get() = if (isStoredAsText) String(data, MmsCharsets.forMib(charset)) else null
}

class NotificationInd(
    val transactionId: String,
    val contentLocation: String,
    val from: String?,
    val messageSize: Long?
)

class RetrieveConf(
    val from: String?,
    val date: Long?,
    val messageId: String?,
    val subject: String?,
    val contentType: String,
    val parts: List<MmsPart>
)

internal object MmsHeaders {
    const val CONTENT_LOCATION = 0x83
    const val CONTENT_TYPE = 0x84
    const val DATE = 0x85
    const val DELIVERY_REPORT = 0x86
    const val FROM = 0x89
    const val MESSAGE_CLASS = 0x8A
    const val MESSAGE_ID = 0x8B
    const val MESSAGE_TYPE = 0x8C
    const val MMS_VERSION = 0x8D
    const val MESSAGE_SIZE = 0x8E
    const val PRIORITY = 0x8F
    const val READ_REPORT = 0x90
    const val REPORT_ALLOWED = 0x91
    const val STATUS = 0x95
    const val SUBJECT = 0x96
    const val TO = 0x97
    const val TRANSACTION_ID = 0x98

    const val TYPE_SEND_REQ = 0x80
    const val TYPE_NOTIFICATION_IND = 0x82
    const val TYPE_NOTIFYRESP_IND = 0x83
    const val TYPE_RETRIEVE_CONF = 0x84

    const val VERSION_1_2 = 0x12
    const val ADDRESS_PRESENT = 0x80
    const val INSERT_ADDRESS = 0x81
    const val CLASS_PERSONAL = 0x80
    const val PRIORITY_NORMAL = 0x81
    const val VALUE_NO = 0x81
    const val STATUS_RETRIEVED = 0x81

    const val PART_CONTENT_LOCATION = 0x8E
    const val PART_CONTENT_ID = 0xC0

    const val PARAM_CHARSET = 0x81
    const val PARAM_TYPE_INTEGER = 0x83
    const val PARAM_NAME = 0x85
    const val PARAM_FILENAME = 0x86
    const val PARAM_TYPE = 0x89
    const val PARAM_START = 0x8A
    const val PARAM_NAME_V14 = 0x97
    const val PARAM_FILENAME_V14 = 0x98
    const val PARAM_START_V14 = 0x99
}

object ContentTypes {
    const val TEXT_PLAIN = "text/plain"
    const val IMAGE_JPEG = "image/jpeg"
    const val SMIL = "application/smil"
    const val MULTIPART_MIXED = "application/vnd.wap.multipart.mixed"
    const val MULTIPART_RELATED = "application/vnd.wap.multipart.related"
    private const val OCTET_STREAM = "application/octet-stream"

    private val wellKnown = mapOf(
        0x02 to "text/html",
        0x03 to TEXT_PLAIN,
        0x06 to "text/x-vCalendar",
        0x07 to "text/x-vCard",
        0x0C to "multipart/mixed",
        0x0F to "multipart/alternative",
        0x1D to "image/gif",
        0x1E to IMAGE_JPEG,
        0x1F to "image/tiff",
        0x20 to "image/png",
        0x21 to "image/vnd.wap.wbmp",
        0x23 to MULTIPART_MIXED,
        0x26 to "application/vnd.wap.multipart.alternative",
        0x27 to "application/xml",
        0x28 to "text/xml",
        0x33 to MULTIPART_RELATED
    )

    private val codes = wellKnown.entries.associate { (code, type) -> type to code }

    internal fun nameOf(code: Int): String = wellKnown[code] ?: OCTET_STREAM

    internal fun codeOf(type: String): Int? = codes[type]

    fun isMultipart(type: String): Boolean = type.contains("multipart", ignoreCase = true)
}

object MmsCharsets {
    const val UTF_8 = 106

    private val names = mapOf(
        3 to "US-ASCII",
        4 to "ISO-8859-1",
        5 to "ISO-8859-2",
        106 to "UTF-8",
        1000 to "UTF-16BE",
        1015 to "UTF-16",
        2250 to "windows-1250",
        2252 to "windows-1252"
    )

    fun forMib(mib: Int?): Charset {
        val name = names[mib] ?: return Charsets.UTF_8
        return runCatching { Charset.forName(name) }.getOrDefault(Charsets.UTF_8)
    }
}

object MmsAddress {
    private const val PLMN_SUFFIX = "/TYPE=PLMN"

    fun encode(address: String): String =
        if ('@' in address) address
        else address.filter { it.isDigit() || it == '+' } + PLMN_SUFFIX

    fun decode(raw: String): String = raw.substringBefore("/TYPE=").trim()
}
