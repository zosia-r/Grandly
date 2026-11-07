package pl.zpi.seniorassistant.core.network

import com.google.gson.annotations.SerializedName

data class OccurrenceDto(
    @SerializedName("id") val id: String?,
    @SerializedName("reminder_id") val reminderId: String,
    @SerializedName("original_scheduled_at") val originalScheduledAt: String,
    @SerializedName("scheduled_at") val scheduledAt: String,
    @SerializedName("status") val status: String,
    @SerializedName("completed_at") val completedAt: String?,
    @SerializedName("title") val title: String,
    @SerializedName("description") val description: String?,
    @SerializedName("category") val category: CategoryDto
)

data class CompleteOccurrenceRequestDto(
    @SerializedName("original_scheduled_at") val originalScheduledAt: String,
    @SerializedName("completed_at") val completedAt: String? = null
)

data class CategoryDto(
    @SerializedName("id") val id: String,
    @SerializedName("code") val code: String,
    @SerializedName("requires_confirmation") val requiresConfirmation: Boolean,
    @SerializedName("grace_minutes") val graceMinutes: Int?,
    @SerializedName("notify_caregiver_on_miss") val notifyCaregiverOnMiss: Boolean,
    @SerializedName("all_day") val allDay: Boolean,
    @SerializedName("show_in_calendar") val showInCalendar: Boolean,
    @SerializedName("notify_minutes_before") val notifyMinutesBefore: List<Int>
)