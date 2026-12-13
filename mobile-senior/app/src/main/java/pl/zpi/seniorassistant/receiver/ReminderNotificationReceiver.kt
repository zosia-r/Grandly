package pl.zpi.seniorassistant.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import pl.zpi.seniorassistant.core.notifications.ReminderNotifications

class ReminderNotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        ReminderNotifications.show(context, intent)
    }
}
