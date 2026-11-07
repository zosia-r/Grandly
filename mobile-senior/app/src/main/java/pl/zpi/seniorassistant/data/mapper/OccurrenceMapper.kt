package pl.zpi.seniorassistant.data.mapper

import pl.zpi.seniorassistant.core.network.OccurrenceDto
import pl.zpi.seniorassistant.data.database.ReminderEntity
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")

fun OccurrenceDto.toEntity(zone: ZoneId): ReminderEntity {
    val local = OffsetDateTime.parse(scheduledAt).atZoneSameInstant(zone)

    return ReminderEntity(
        remoteId = reminderId,
        originalScheduledAt = originalScheduledAt,
        scheduledAt = scheduledAt,
        status = status,
        title = title,
        description = description,
        categoryName = category.code,
        timeLabel = local.format(TIME_FORMAT),
        date = local.toLocalDate().toString(),
        isDone = status == "DONE",
        completedAt = completedAt,
        allDay = category.allDay,
        isSynced = true,
        graceMinutes = category.graceMinutes
    )
}
