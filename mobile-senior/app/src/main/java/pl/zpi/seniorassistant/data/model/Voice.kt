package pl.zpi.seniorassistant.data.model

data class VoiceSession(
    val id: String,
    val status: String,
    val recordings: List<VoiceRecording>
)

data class VoiceRecording(
    val id: String,
    val variant: VoiceVariant
)

data class VoiceVariant(
    val id: String,
    val task: String,
    val code: String,
    val instructionText: String,
    val params: Map<String, Any>
)

data class VoiceAvailability(
    val available: Boolean,
    val reason: String?,
    val nextWindowStart: String?,
    val openSessionId: String?
)
