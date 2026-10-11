package pl.zpi.seniorassistant.feature.reminders

import com.google.gson.annotations.SerializedName

enum class TaskIcon { PILL, WATER }

data class Task(
    val id: Int,

    @SerializedName("task_title")
    val title: String,

    @SerializedName("time_label")
    val timeLabel: String,

    @SerializedName("icon_type")
    val icon: TaskIcon,

    @SerializedName("is_done")
    val isDone: Boolean,

    val isNext: Boolean = false
)