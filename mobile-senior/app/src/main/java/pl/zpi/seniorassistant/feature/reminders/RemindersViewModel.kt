package pl.zpi.seniorassistant.feature.reminders

import pl.zpi.seniorassistant.ui.components.ReminderCategory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.coroutineScope
import pl.zpi.seniorassistant.core.utils.endOfWeek
import pl.zpi.seniorassistant.core.utils.startOfWeek
import pl.zpi.seniorassistant.data.repository.RemindersRepository
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import kotlin.time.Duration.Companion.milliseconds

private val MIN_REFRESH_INDICATOR = 500.milliseconds

@HiltViewModel
class RemindersViewModel @Inject constructor(
    private val repository: RemindersRepository,
    private val clock: Clock
): ViewModel() {

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val timer = flow {
        while(true) {
            emit(clock.millis())
            delay(TimeUnit.MINUTES.toMillis(1).milliseconds)
        }
    }

    fun refreshCurrentWeek() {
        viewModelScope.launch { fetchCurrentWeek() }
    }
    fun pullToRefresh() {
        val fetch = viewModelScope.launch { fetchCurrentWeek() }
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

    private val loadedReminders: StateFlow<List<ReminderItem>?> = repository.getAllReminders()
        .combine(timer) { entities, now ->
            buildReminderItems(entities, now,
                Instant.ofEpochMilli(now).atZone(clock.zone).toLocalDate().toString())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    val reminders: StateFlow<List<ReminderItem>> = loadedReminders
        .map { it.orEmpty() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val isLoading: StateFlow<Boolean> = loadedReminders
        .map { it == null }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = true
        )

    fun addReminder(
        title: String,
        category: ReminderCategory,
        timeLabel: String,
        recurrence: RecurrenceType,
        date: LocalDate = LocalDate.now()
    ) {
        viewModelScope.launch {
            repository.addReminder(
                title = title,
                categoryName = category.name,
                timeLabel = timeLabel,
                date = date.toString(),
                rule = recurrence.ruleValue
            )
        }
    }

    fun toggleTaskDone(reminderId: Long, currentStatus: Boolean) {
        if (currentStatus) return
        viewModelScope.launch {
            repository.markDone(reminderId)
        }
    }

    fun deleteReminder(reminderId: Long) {
        viewModelScope.launch {
            repository.deleteReminder(reminderId)
        }
    }

    private suspend fun fetchCurrentWeek() {
        val today = LocalDate.now()
        repository.fetchAndSyncRemindersForRange(today.startOfWeek(), today.endOfWeek())
    }
}
