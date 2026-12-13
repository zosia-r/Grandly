package pl.zpi.seniorassistant.feature.common

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

fun isInThePast(date: LocalDate, hour: Int, minute: Int, allDay: Boolean, now: LocalDateTime): Boolean {
    if (allDay) return date.isBefore(now.toLocalDate())
    val picked = LocalDateTime.of(date, LocalTime.of(hour, minute))
    return picked.isBefore(now.truncatedTo(ChronoUnit.MINUTES))
}
