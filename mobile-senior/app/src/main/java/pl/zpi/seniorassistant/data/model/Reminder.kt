package pl.zpi.seniorassistant.data.model

data class Reminder(
    val id: Long = 0,
    val remoteId: String? = null,
    val originalScheduledAt: String? = null,
    val scheduledAt: String? = null,
    val status: String = "PENDING",
    val description: String? = null,
    val title: String,
    val categoryName: String,
    val timeLabel: String,
    val date: String,
    val rule: String? = null,
    val isDone: Boolean = false,
    val completedAt: String? = null,
    val allDay: Boolean = false,
    val graceMinutes: Int? = null
)
