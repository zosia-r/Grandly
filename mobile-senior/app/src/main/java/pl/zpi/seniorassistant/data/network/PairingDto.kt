package pl.zpi.seniorassistant.data.network

import com.google.gson.annotations.SerializedName

data class PairingClaimRequestDto(
    @SerializedName("code") val code: String
)

data class PairingClaimResponseDto(
    @SerializedName("custom_token") val customToken: String,
    @SerializedName("senior_id") val seniorId: String
)

data class StandaloneSeniorRegisterDto(
    @SerializedName("timezone") val timezone: String
)

data class StandaloneSeniorDto(
    @SerializedName("id") val id: String,
    @SerializedName("timezone") val timezone: String,
    @SerializedName("created_at") val createdAt: String
)
