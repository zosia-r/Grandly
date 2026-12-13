package pl.zpi.seniorassistant.data.repository

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

const val VOICE_ALWAYS_AVAILABLE_FOR_TESTING = true

fun voiceReminderPeriodStart(today: LocalDate): LocalDate =
    today.with(TemporalAdjusters.previousOrSame(DayOfWeek.SATURDAY))
