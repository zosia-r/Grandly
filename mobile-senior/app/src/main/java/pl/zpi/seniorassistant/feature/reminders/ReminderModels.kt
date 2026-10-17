package pl.zpi.seniorassistant.feature.reminders

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import pl.zpi.seniorassistant.R

enum class ReminderCategory(
    @StringRes val displayNameRes: Int,
    val icon: ImageVector,
    val color: Color
) {
    MEDICATION(R.string.category_medication, Icons.Default.MedicalServices, Color(0xFF4CAF50)),
    MEASUREMENT(R.string.category_measurement, Icons.Default.Favorite, Color(0xFFE91E63)),
    DOCTOR(R.string.category_doctor, Icons.Default.Event, Color(0xFF8E24AA)),
    BIRTHDAY(R.string.category_birthday, Icons.Default.Cake, Color(0xFFFF9800)),
    OTHER(R.string.category_other, Icons.Default.Notifications, Color(0xFF9E9E9E));

    companion object {
        fun fromName(name: String): ReminderCategory {
            return values().firstOrNull { it.name.equals(name, ignoreCase = true) }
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
    val isNext: Boolean = false
)