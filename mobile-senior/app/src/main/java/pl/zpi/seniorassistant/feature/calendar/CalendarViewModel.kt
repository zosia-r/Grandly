package pl.zpi.seniorassistant.feature.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.zpi.seniorassistant.data.repository.RemindersRepository
import pl.zpi.seniorassistant.feature.reminders.ReminderCategory
import java.time.LocalDate
import java.time.format.DateTimeParseException
import javax.inject.Inject

@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val repository: RemindersRepository
) : ViewModel() {

    fun loadEventsForWeek(monday: LocalDate) {
        val sunday = monday.plusDays(6)
        viewModelScope.launch {
            repository.fetchAndSyncRemindersForRange(monday, sunday)
        }
    }

    val events: StateFlow<Map<LocalDate, List<CalendarEvent>>> = repository.getAllReminders()
        .map { entities ->
            entities.filter { entity ->
                val category = ReminderCategory.fromName(entity.categoryName)
                category == ReminderCategory.DOCTOR || category == ReminderCategory.BIRTHDAY
            }.mapNotNull { entity ->
                try {
                    val date = LocalDate.parse(entity.date)
                    CalendarEvent(
                        id = entity.id,
                        title = entity.title,
                        timeStr = entity.timeLabel,
                        date = date
                    )
                } catch (e: DateTimeParseException) {
                    null
                }
            }.sortedBy { it.timeStr }
                .groupBy { it.date }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyMap()
        )

    fun addEvent(
        title: String,
        category: ReminderCategory,
        timeLabel: String,
        date: LocalDate
    ) {
        viewModelScope.launch {
            repository.addReminder(
                title = title,
                categoryName = category.name,
                timeLabel = timeLabel,
                date = date.toString(),
                rule = null
            )
        }
    }
}