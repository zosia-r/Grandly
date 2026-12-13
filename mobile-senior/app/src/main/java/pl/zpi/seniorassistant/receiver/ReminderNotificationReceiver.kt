package pl.zpi.seniorassistant.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import pl.zpi.seniorassistant.MainActivity
import pl.zpi.seniorassistant.R

class ReminderNotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
        val title = intent.getStringExtra(EXTRA_TITLE) ?: return
        val category = intent.getStringExtra(EXTRA_CATEGORY) ?: "OTHER"
        val timeLabel = intent.getStringExtra(EXTRA_TIME_LABEL) ?: ""

        val channelId = "senior_reminders_channel"
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Przypomnienia i Wydarzenia",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Powiadomienia o zaplanowanych przypomnieniach i wydarzeniach w kalendarzu"
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val entityId = intent.getLongExtra(EXTRA_ENTITY_ID, -1L)
        val isEvent = category.uppercase() in setOf("DOCTOR", "BIRTHDAY", "EVENT")

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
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

        val notification = NotificationCompat.Builder(context, channelId)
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

    companion object {
        const val EXTRA_REMINDER_ID = "EXTRA_REMINDER_ID"
        const val EXTRA_TITLE = "EXTRA_TITLE"
        const val EXTRA_CATEGORY = "EXTRA_CATEGORY"
        const val EXTRA_TIME_LABEL = "EXTRA_TIME_LABEL"
        const val EXTRA_ENTITY_ID = "EXTRA_ENTITY_ID"
        const val EXTRA_OPEN_ENTITY_ID = "EXTRA_OPEN_ENTITY_ID"
        const val EXTRA_OPEN_IS_EVENT = "EXTRA_OPEN_IS_EVENT"
    }
}
