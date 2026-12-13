package pl.zpi.seniorassistant.feature.reminders

import pl.zpi.seniorassistant.core.utils.reminderStartMillis
import pl.zpi.seniorassistant.data.model.Reminder
import java.util.concurrent.TimeUnit
private const val NEXT_HIGHLIGHT_MINUTES = 15L

private fun minutesToMillis(minutes: Long): Long = TimeUnit.MINUTES.toMillis(minutes)

fun isMissed(reminder: Reminder, nowMillis: Long): Boolean {
    val limitMinutes = reminder.graceMinutes ?: return false
    val start = reminder.startMillis() ?: return false
    return nowMillis > start + minutesToMillis(limitMinutes.toLong())
}

fun isExpired(reminder: Reminder, nowMillis: Long): Boolean {
    val start = reminder.startMillis() ?: return false
    return nowMillis > start + minutesToMillis(NEXT_HIGHLIGHT_MINUTES)
}

private fun Reminder.startMillis(): Long? = reminderStartMillis(scheduledAt, date, timeLabel)
