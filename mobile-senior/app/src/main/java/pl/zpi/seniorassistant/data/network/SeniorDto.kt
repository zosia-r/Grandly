package pl.zpi.seniorassistant.core.network

import com.google.gson.annotations.SerializedName

data class SeniorDto(
    @SerializedName("id") val id: String?,
    @SerializedName("first_name") val firstName: String?,
    @SerializedName("last_name") val lastName: String?,
    @SerializedName("timezone") val timezone: String?,
    @SerializedName("caregiver_phone") val caregiverPhone: String? = null,
    @SerializedName("wake_up_alert_time") val wakeUpAlertTime: String? = null
)
