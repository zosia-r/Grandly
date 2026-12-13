package pl.zpi.seniorassistant.core.network

import com.google.gson.annotations.SerializedName

data class WakeUpRequestDto(
    @SerializedName("woke_up_at") val wokeUpAt: String?,
)

data class WakeUpResponseDto(
    @SerializedName("id") val id: String,
    @SerializedName("senior_id") val seniorId: String,
    @SerializedName("local_date") val localDate: String,
    @SerializedName("woke_up_at") val wokeUpAt: String,
)