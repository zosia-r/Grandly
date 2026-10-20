package pl.zpi.seniorassistant.core.network

import com.google.gson.annotations.SerializedName

data class ReminderDto(
    @SerializedName("id") val id: String,
    @SerializedName("title") val title: String,
    @SerializedName("category") val category: String,
    @SerializedName("time_label") val timeLabel: String,
    @SerializedName("date") val date: String,
    @SerializedName("rrule") val rule: String? = null,
    @SerializedName("is_done") val isDone: Boolean = false
)

data class CreateReminderRequestDto(
    @SerializedName("title") val title: String,
    @SerializedName("category") val category: String,
    @SerializedName("time_label") val timeLabel: String,
    @SerializedName("date") val date: String,
    @SerializedName("rrule") val rule: String? = null
)

data class UpdateStatusRequestDto(
    @SerializedName("is_done") val isDone: Boolean
)
