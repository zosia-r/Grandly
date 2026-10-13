package pl.zpi.seniorassistant.feature.reminders

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.zpi.seniorassistant.data.repository.RemindersRepository
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class RemindersViewModel @Inject constructor(
    private val repository: RemindersRepository
) : ViewModel() {

    private val _tasks = MutableStateFlow<List<Task>>(emptyList())
    val tasks: StateFlow<List<Task>> = _tasks.asStateFlow()

    init {
        fetchTasks()
    }

    fun fetchTasks() {
        val todayDate = LocalDate.now().toString()

        viewModelScope.launch {
            repository.getTasks(date = todayDate)
                .catch { e ->
                    Log.e("RemindersError", "Błąd pobierania zadań: ", e)
                }
                .collect { fetchedTasks ->
                    val firstUndoneIndex = fetchedTasks.indexOfFirst { !it.isDone }
                    val tasksWithNextFlag = fetchedTasks.mapIndexed { index, task ->
                        task.copy(isNext = (index == firstUndoneIndex))
                    }
                    _tasks.value = tasksWithNextFlag
                }
        }
    }

    fun markTaskAsDone(taskId: Int) {
        _tasks.update { currentTasks ->
            val updated = currentTasks.map { task ->
                if (task.id == taskId) task.copy(isDone = true) else task
            }
            val nextUndoneIndex = updated.indexOfFirst { !it.isDone }
            updated.mapIndexed { index, task ->
                task.copy(isNext = (index == nextUndoneIndex))
            }
        }

        viewModelScope.launch {
            val currentTimestamp = Instant.now().toString()
            val result = repository.markTaskAsCompleted(taskId, currentTimestamp)

            if (result.isFailure) {
                _tasks.update { currentTasks ->
                    val reverted = currentTasks.map { task ->
                        if (task.id == taskId) task.copy(isDone = false) else task
                    }
                    val nextUndoneIndex = reverted.indexOfFirst { !it.isDone }
                    reverted.mapIndexed { index, task ->
                        task.copy(isNext = (index == nextUndoneIndex))
                    }
                }
            }
        }
    }
}