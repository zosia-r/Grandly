package pl.zpi.seniorassistant.feature.reminders

import androidx.annotation.StringRes
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.ui.components.ReminderCategory
import java.time.LocalDate

enum class RecurrenceType(@StringRes val displayNameRes: Int, val ruleValue: String?) {
    ONCE(R.string.recurrence_once, null),
    DAILY(R.string.recurrence_daily, "FREQ=DAILY"),
    WEEKLY(R.string.recurrence_weekly, "FREQ=WEEKLY")
}

data class ReminderItem(
    val id: Long,
    val title: String,
    val timeStr: String,
    val category: ReminderCategory,
    val isDone: Boolean,
    val isNext: Boolean = false,
    val allDay: Boolean = false,
    val isMissed: Boolean = false,
    val date: String = LocalDate.now().toString()
)