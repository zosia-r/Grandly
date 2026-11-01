package pl.zpi.seniorassistant.core.utils

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters


private const val DAYS_IN_WEEK = 7

fun LocalDate.startOfWeek(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

fun LocalDate.endOfWeek(): LocalDate = startOfWeek().plusDays((DAYS_IN_WEEK - 1).toLong())

fun LocalDate.daysOfWeek(): List<LocalDate> {
    val monday = startOfWeek()
    return (0 until DAYS_IN_WEEK).map { monday.plusDays(it.toLong()) }
}
