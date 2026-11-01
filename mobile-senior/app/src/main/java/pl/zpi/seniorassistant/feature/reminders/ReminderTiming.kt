package pl.zpi.seniorassistant.feature.reminders

import pl.zpi.seniorassistant.core.notifications.ReminderScheduler
import pl.zpi.seniorassistant.data.database.ReminderEntity
import java.util.concurrent.TimeUnit
private const val NEXT_HIGHLIGHT_MINUTES = 15L

private fun minutesToMillis(minutes: Long): Long = TimeUnit.MINUTES.toMillis(minutes)

fun isMissed(reminder: ReminderEntity, nowMillis: Long): Boolean {
    val limitMinutes = reminder.graceMinutes ?: return false
    val start = ReminderScheduler.triggerMillis(reminder) ?: return false
    return nowMillis > start + minutesToMillis(limitMinutes.toLong())
}

fun isExpired(reminder: ReminderEntity, nowMillis: Long): Boolean {
    val start = ReminderScheduler.triggerMillis(reminder) ?: return false
    return nowMillis > start + minutesToMillis(NEXT_HIGHLIGHT_MINUTES)
}
