package pl.zpi.seniorassistant.feature.reminders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.zpi.seniorassistant.data.repository.RemindersRepository
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class RemindersViewModel @Inject constructor(
    private val repository: RemindersRepository
): ViewModel() {

    val reminders: StateFlow<List<ReminderItem>> = repository.getAllReminders()
        .map { entities ->
            val sortedList = entities.filter { entity ->
                val category = ReminderCategory.fromName(entity.categoryName)
                category != ReminderCategory.DOCTOR && category != ReminderCategory.BIRTHDAY
            }.map { entity ->
                ReminderItem(
                    id = entity.id,
                    title = entity.title,
                    timeStr = entity.timeLabel,
                    category = ReminderCategory.fromName(entity.categoryName),
                    isDone = entity.isDone
                )
            }.sortedBy { it.timeStr }

            val firstUndoneIndex = sortedList.indexOfFirst { !it.isDone }

            sortedList.mapIndexed { index, item ->
                item.copy(isNext = (index == firstUndoneIndex && !item.isDone))
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun addReminder(
        title: String,
        category: ReminderCategory,
        timeLabel: String,
        reccurrenceType: RecurrenceType
    ) {
        val todayDate = LocalDate.now().toString()
        viewModelScope.launch {
            repository.addReminder(
                title = title,
                categoryName = category.name,
                timeLabel = timeLabel,
                date = todayDate,
                rule = reccurrenceType.ruleValue
            )
        }
    }

    fun toggleTaskDone(reminderId: Long, currentStatus: Boolean) {
        viewModelScope.launch {
            repository.toggleTaskCompletion(reminderId, !currentStatus)
        }
    }

    fun deleteReminder(reminderId: Long) {
        viewModelScope.launch {
            repository.deleteReminder(reminderId)
        }
    }
}