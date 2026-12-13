package pl.zpi.seniorassistant.data.mapper

import pl.zpi.seniorassistant.data.database.ReminderEntity
import pl.zpi.seniorassistant.data.model.Reminder

fun ReminderEntity.toModel(): Reminder = Reminder(
    id = id,
    remoteId = remoteId,
    originalScheduledAt = originalScheduledAt,
    scheduledAt = scheduledAt,
    status = status,
    description = description,
    title = title,
    categoryName = categoryName,
    timeLabel = timeLabel,
    date = date,
    rule = rule,
    isDone = isDone,
    completedAt = completedAt,
    allDay = allDay,
    graceMinutes = graceMinutes
)
