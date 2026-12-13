package pl.zpi.seniorassistant.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import pl.zpi.seniorassistant.R

object ReminderNotifications {
    const val ACTION_REMINDER_ALARM = "pl.zpi.seniorassistant.action.REMINDER_ALARM"

    const val EXTRA_REMINDER_ID = "EXTRA_REMINDER_ID"
    const val EXTRA_TITLE = "EXTRA_TITLE"
    const val EXTRA_CATEGORY = "EXTRA_CATEGORY"
    const val EXTRA_TIME_LABEL = "EXTRA_TIME_LABEL"
    const val EXTRA_ENTITY_ID = "EXTRA_ENTITY_ID"
    const val EXTRA_OPEN_ENTITY_ID = "EXTRA_OPEN_ENTITY_ID"
    const val EXTRA_OPEN_IS_EVENT = "EXTRA_OPEN_IS_EVENT"

    private const val CHANNEL_ID = "senior_reminders_channel"

    fun alarmIntent(context: Context): Intent =
        Intent(ACTION_REMINDER_ALARM).setPackage(context.packageName)

    fun show(context: Context, alarm: Intent) {
        val reminderId = alarm.getLongExtra(EXTRA_REMINDER_ID, -1L)
        val title = alarm.getStringExtra(EXTRA_TITLE) ?: return
        val category = alarm.getStringExtra(EXTRA_CATEGORY) ?: "OTHER"
        val timeLabel = alarm.getStringExtra(EXTRA_TIME_LABEL) ?: ""

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Przypomnienia i Wydarzenia",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Powiadomienia o zaplanowanych przypomnieniach i wydarzeniach w kalendarzu"
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val entityId = alarm.getLongExtra(EXTRA_ENTITY_ID, -1L)
        val isEvent = category.uppercase() in setOf("DOCTOR", "BIRTHDAY", "EVENT")

        val openAppIntent = openAppIntent(context).apply {
            if (entityId >= 0) {
                putExtra(EXTRA_OPEN_ENTITY_ID, entityId)
                putExtra(EXTRA_OPEN_IS_EVENT, isEvent)
            }
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            reminderId.toInt(),
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val headerText = if (isEvent) "Wydarzenie: $title" else "Przypomnienie: $title"
        val contentText = if (timeLabel.isNotBlank()) "Czas na: $title o $timeLabel" else "Czas na: $title"

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(headerText)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        notificationManager.notify(reminderId.toInt(), notification)
    }
}

internal fun openAppIntent(context: Context): Intent =
    Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .setPackage(context.packageName)
        .apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP }
