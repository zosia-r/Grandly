package pl.zpi.seniorassistant.feature.reminders

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.ui.theme.BrandMid
import pl.zpi.seniorassistant.ui.theme.StatusGray
import pl.zpi.seniorassistant.ui.theme.StatusGreen
import pl.zpi.seniorassistant.ui.theme.StatusAmber
import pl.zpi.seniorassistant.ui.theme.StatusBlue
import pl.zpi.seniorassistant.ui.theme.StatusPink
import java.time.LocalDate

enum class ReminderCategory(
    @StringRes val displayNameRes: Int,
    val icon: ImageVector,
    val color: Color
) {
    MEDICATION(R.string.category_medication, Icons.Default.MedicalServices, StatusGreen.strong),
    MEASUREMENT(R.string.category_measurement, Icons.Default.Favorite, StatusPink.strong),
    DOCTOR(R.string.category_doctor, Icons.Default.Event, BrandMid),
    BIRTHDAY(R.string.category_birthday, Icons.Default.Cake, StatusAmber.strong),
    EVENT(R.string.category_event, Icons.Default.CalendarMonth, StatusBlue.strong),
    OTHER(R.string.category_other, Icons.Default.Notifications, StatusGray.strong);

    companion object {
        fun fromName(name: String): ReminderCategory {
            return ReminderCategory.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
                ?: OTHER
        }
    }
}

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