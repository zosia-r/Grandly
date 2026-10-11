package pl.zpi.seniorassistant.data.model

class SmsMessage(
    val id: Long,
    val body: String,
    val timestamp: Long,
    val isFromMe: Boolean
)