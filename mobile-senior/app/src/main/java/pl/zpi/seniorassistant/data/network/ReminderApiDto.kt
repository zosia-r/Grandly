package pl.zpi.seniorassistant.data.network

import com.google.gson.annotations.SerializedName

data class ReminderResponseDto(
    @SerializedName("id") val id: String,
    @SerializedName("senior_id") val seniorId: String,
    @SerializedName("category_id") val categoryId: String,
    @SerializedName("title") val title: String,
    @SerializedName("description") val description: String?,
    @SerializedName("starts_at_local") val startsAtLocal: String,
    @SerializedName("rrule") val rrule: String?,
    @SerializedName("is_active") val isActive: Boolean
)

data class CreateReminderBodyDto(
    @SerializedName("senior_id") val seniorId: String,
    @SerializedName("category_id") val categoryId: String,
    @SerializedName("title") val title: String,
    @SerializedName("description") val description: String? = null,
    @SerializedName("starts_at_local") val startsAtLocal: String,
    @SerializedName("rrule") val rrule: String? = null
)

