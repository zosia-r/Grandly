package pl.zpi.seniorassistant.feature.reminders

import pl.zpi.seniorassistant.data.model.Reminder
import pl.zpi.seniorassistant.ui.components.ReminderCategory

fun buildReminderItems(reminderList: List<Reminder>, nowMillis: Long, todaysDate: String): List<ReminderItem> {
    val rows = reminderList
        .filter { it.date == todaysDate && !it.isDone }
        .sortedBy { it.timeLabel }

    val items = rows.map {
        ReminderItem(
            id = it.id,
            title = it.title,
            timeStr = it.timeLabel,
            category = ReminderCategory.fromName(it.categoryName),
            isDone = it.isDone,
            allDay = it.allDay,
            isMissed = isMissed(it, nowMillis),
            date = it.date
        )
    }

    val nextIndex = rows.indexOfFirst { !isExpired(it, nowMillis) && !isMissed(it, nowMillis) }

    return items.mapIndexed { index, item -> item.copy(isNext = index == nextIndex) }
}