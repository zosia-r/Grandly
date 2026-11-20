package pl.zpi.seniorassistant.feature.voice

import com.google.gson.annotations.SerializedName

data class VoiceSessionDto(
    @SerializedName("id") val id: String,
    @SerializedName("status") val status: String,
    @SerializedName("recordings") val recordings: List<VoiceRecordingDto>
)

data class VoiceRecordingDto(
    @SerializedName("id") val id: String,
    @SerializedName("variant") val variant: VoiceVariantDto
)

data class VoiceVariantDto(
    @SerializedName("id") val id: String,
    @SerializedName("task") val task: String,
    @SerializedName("code") val code: String,
    @SerializedName("instruction_text") val instructionText: String,
    @SerializedName("params") val params: Map<String, Any>
)

data class VoiceAvailabilityDto(
    @SerializedName("available") val available: Boolean,
    @SerializedName("reason") val reason: String?,
    @SerializedName("next_window_start") val nextWindowStart: String?,
    @SerializedName("open_session_id") val openSessionId: String?
)

data class VoiceConsentStatusDto(
    @SerializedName("state") val state: String
)

data class VoiceConsentRequestDto(
    @SerializedName("consent_text_version") val consentTextVersion: String
)
