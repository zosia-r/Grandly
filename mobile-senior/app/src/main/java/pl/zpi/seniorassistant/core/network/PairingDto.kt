package pl.zpi.seniorassistant.core.network

import com.google.gson.annotations.SerializedName

data class PairingClaimRequestDto(
    @SerializedName("code") val code: String
)

data class PairingClaimResponseDto(
    @SerializedName("custom_token") val customToken: String,
    @SerializedName("senior_id") val seniorId: String
)
