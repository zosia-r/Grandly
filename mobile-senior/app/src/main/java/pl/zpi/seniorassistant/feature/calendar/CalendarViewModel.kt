package pl.zpi.seniorassistant.feature.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.coroutineScope
import pl.zpi.seniorassistant.core.utils.endOfWeek
import pl.zpi.seniorassistant.core.utils.startOfWeek
import pl.zpi.seniorassistant.data.repository.RemindersRepository
import pl.zpi.seniorassistant.ui.components.ReminderCategory
import java.time.LocalDate
import java.time.format.DateTimeParseException
import javax.inject.Inject
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Duration.Companion.milliseconds

private val CALENDAR_CATEGORIES = setOf(
    ReminderCategory.DOCTOR,
    ReminderCategory.BIRTHDAY,
    ReminderCategory.EVENT
)

private val MIN_REFRESH_INDICATOR = 500.milliseconds

@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val repository: RemindersRepository
) : ViewModel() {

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()
    fun loadEventsForWeek(monday: LocalDate) {
        viewModelScope.launch { fetchWeekOf(monday) }
    }

    fun pullToRefresh(monday: LocalDate) {
        val fetch = viewModelScope.launch { fetchWeekOf(monday) }
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                coroutineScope {
                    launch { delay(MIN_REFRESH_INDICATOR) }
                    withTimeoutOrNull(2_000.milliseconds) { fetch.join() }
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    val events: StateFlow<Map<LocalDate, List<CalendarEvent>>> = repository.getAllReminders()
        .map { entities ->
            entities.filter { entity ->
                ReminderCategory.fromName(entity.categoryName) in CALENDAR_CATEGORIES
            }.mapNotNull { entity ->
                try {
                    val date = LocalDate.parse(entity.date)
                    CalendarEvent(
                        id = entity.id,
                        title = entity.title,
                        timeStr = entity.timeLabel,
                        date = date,
                        allDay = entity.allDay,
                        categoryName = entity.categoryName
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

    fun getEvent(id: Long): StateFlow<CalendarEvent?> {
        return repository.getAllReminders()
            .map { entities ->
                entities.firstOrNull { it.id == id }?.let { entity ->
                    try {
                        val date = LocalDate.parse(entity.date)
                        CalendarEvent(
                            id = entity.id,
                            title = entity.title,
                            timeStr = entity.timeLabel,
                            date = date,
                            allDay = entity.allDay,
                            categoryName = entity.categoryName
                        )
                    } catch (e: DateTimeParseException) {
                        null
                    }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = null
            )
    }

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

    fun deleteEvent(id: Long) {
        viewModelScope.launch {
            repository.deleteReminder(id)
        }
    }

    fun markEventDone(id: Long) {
        viewModelScope.launch {
            repository.markDone(id)
        }
    }

    private suspend fun fetchWeekOf(date: LocalDate) {
        repository.fetchAndSyncRemindersForRange(date.startOfWeek(), date.endOfWeek())
    }
}
