package pl.zpi.seniorassistant.core.utils

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

fun reminderStartMillis(scheduledAt: String?, date: String, timeLabel: String): Long? {
    val moment = scheduledAt?.let {
        try {
            OffsetDateTime.parse(it).toInstant().toEpochMilli()
        } catch (e: DateTimeParseException) {
            null
        }
    }
    return moment ?: parseDateTimeToMillis(date, timeLabel)
}

private fun parseDateTimeToMillis(dateStr: String, timeStr: String): Long? {
    return try {
        val date = LocalDate.parse(dateStr)
        val timeParts = timeStr.trim().split(":")
        val hour = timeParts.getOrNull(0)?.toIntOrNull() ?: 0
        val minute = timeParts.getOrNull(1)?.toIntOrNull() ?: 0
        val time = LocalTime.of(hour, minute)

        LocalDateTime.of(date, time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    } catch (e: Exception) {
        null
    }
}
