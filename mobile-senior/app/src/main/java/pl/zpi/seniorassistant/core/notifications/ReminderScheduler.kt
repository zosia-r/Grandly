package pl.zpi.seniorassistant.core.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import pl.zpi.seniorassistant.data.database.ReminderEntity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

object ReminderScheduler {

    private const val PREFS_NAME = "senior_assistant_prefs"
    private const val KEY_ALARM_CODES = "scheduled_alarm_codes"

    data class Alarm(
        val code: Int,
        val triggerAtMillis: Long,
        val reminder: ReminderEntity
    )

    data class AlarmPlan(
        val alarms: List<Alarm>,
        val cancelCodes: Set<Int>
    )

    fun plan(reminders: List<ReminderEntity>, previousCodes: Set<Int>, nowMillis: Long): AlarmPlan {
        val alarms = reminders.filter { !it.isDone && !it.pendingDelete && !it.allDay && it.status == "PENDING" }
            .mapNotNull { reminder ->
                val trigger = triggerMillis(reminder) ?: return@mapNotNull null
                if (trigger <= nowMillis) null
                else Alarm(requestCode(reminder), trigger, reminder)
            }.distinctBy { it.code }
        return AlarmPlan(alarms, previousCodes - alarms.map { it.code }.toSet())
    }

    fun requestCode(reminder: ReminderEntity): Int {
        val key = if (reminder.remoteId != null) {
            "${reminder.remoteId}|${reminder.originalScheduledAt}"
        } else {
            "local-${reminder.id}"
        }
        return key.hashCode()
    }

    fun triggerMillis(reminder: ReminderEntity): Long? {
        val moment = reminder.scheduledAt?.let {
            try {
                OffsetDateTime.parse(it).toInstant().toEpochMilli()
            } catch (e: DateTimeParseException) {
                null
            }
        }
        return moment ?: parseDateTimeToMillis(reminder.date, reminder.timeLabel)
    }

    @Synchronized
    fun syncAlarms(context: Context, reminders: List<ReminderEntity>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val previous = prefs.getStringSet(KEY_ALARM_CODES, emptySet())
            .orEmpty()
            .mapNotNull { it.toIntOrNull() }
            .toSet()

        val plan = plan(reminders,previous, System.currentTimeMillis())

        plan.cancelCodes.forEach { cancel(context, it) }
        plan.alarms.forEach { schedule(context, it) }

        prefs.edit()
            .putStringSet(KEY_ALARM_CODES, plan.alarms.map {
                it.code.toString()
            }.toSet())
            .apply()
    }

    private fun schedule(context: Context, alarm: Alarm) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        val intent = Intent(context, ReminderNotificationReceiver::class.java).apply {
            putExtra(ReminderNotificationReceiver.EXTRA_REMINDER_ID, alarm.code.toLong())
            putExtra(ReminderNotificationReceiver.EXTRA_ENTITY_ID, alarm.reminder.id)
            putExtra(ReminderNotificationReceiver.EXTRA_TITLE, alarm.reminder.title)
            putExtra(ReminderNotificationReceiver.EXTRA_CATEGORY, alarm.reminder.categoryName)
            putExtra(ReminderNotificationReceiver.EXTRA_TIME_LABEL, alarm.reminder.timeLabel)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            alarm.code,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarm.triggerAtMillis, pendingIntent)
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarm.triggerAtMillis, pendingIntent)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            try {
                alarmManager.set(AlarmManager.RTC_WAKEUP, alarm.triggerAtMillis, pendingIntent)
            } catch (ex: Exception) {
                ex.printStackTrace()
            }
        }
    }

    private fun cancel(context: Context, code: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderNotificationReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            code,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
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
}
