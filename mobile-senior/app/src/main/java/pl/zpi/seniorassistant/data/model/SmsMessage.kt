package pl.zpi.seniorassistant.data.model

class SmsMessage(
    val id: Long,
    val body: String,
    val timestamp: Long,
    val isFromMe: Boolean,
    val isMms: Boolean = false,
    val attachments: List<MessageAttachment> = emptyList(),
    val status: MessageStatus = MessageStatus.DONE
) {
    val key: String get() = if (isMms) "mms_$id" else "sms_$id"
}

enum class MessageStatus { DONE, SENDING, FAILED }
