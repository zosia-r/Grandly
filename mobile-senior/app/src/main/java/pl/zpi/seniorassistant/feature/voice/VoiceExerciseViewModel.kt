package pl.zpi.seniorassistant.feature.voice

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.zpi.seniorassistant.data.model.QualityIssue
import pl.zpi.seniorassistant.data.repository.VoiceRecordingRepository
import pl.zpi.seniorassistant.data.repository.VoiceReminderRepository
import pl.zpi.seniorassistant.data.repository.VoiceRepository
import java.io.File
import javax.inject.Inject

@HiltViewModel
class VoiceExerciseViewModel(
    private val recordingRepository: VoiceRecordingRepository,
    private val repository: VoiceRepository,
    private val reminderRepository: VoiceReminderRepository,
    private val defaultDispatcher: CoroutineDispatcher
): ViewModel() {
    @Inject
    constructor(
        recordingRepository: VoiceRecordingRepository,
        repository: VoiceRepository,
        reminderRepository: VoiceReminderRepository
    ) : this(recordingRepository, repository, reminderRepository, Dispatchers.Default)

    private val recordings = mutableMapOf<String, File>()

    private val _uiState = MutableStateFlow(
        VoiceExerciseUiState(
            sessionId = null,
            tasks = emptyList(),
            currentIndex = 0,
            phase = TaskPhase.ReadingInstruction,
            secondsLeft = 0,
            isExerciseFinished = false,
            isLoading = true,
            loadError = false
        )
    )
    val uiState: StateFlow<VoiceExerciseUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null

    init {
        loadSession()
    }

    fun loadSession() {
        _uiState.update { it.copy(isLoading = true, loadError = false) }
        viewModelScope.launch {
            val session = repository.startSession()
            val tasks = try {
                session?.toTaskItems().orEmpty()
            } catch (e: IllegalArgumentException) {
                emptyList()
            }
            if (session == null || tasks.isEmpty()) {
                _uiState.update { it.copy(isLoading = false, loadError = true) }
                return@launch
            }
            _uiState.update {
                it.copy(
                    sessionId = session.id,
                    tasks = tasks,
                    currentIndex = 0,
                    phase = TaskPhase.ReadingInstruction,
                    secondsLeft = tasks[0].durationSeconds,
                    isLoading = false,
                    loadError = false
                )
            }
        }
    }

    fun onInstructionRead() {
        if (_uiState.value.phase == TaskPhase.ReadingInstruction) {
            _uiState.update { it.copy(phase = TaskPhase.ReadyToStart) }
        }
    }

    fun onStartClick() {
        if (_uiState.value.phase != TaskPhase.ReadyToStart && _uiState.value.phase !is TaskPhase.Rejected) return

        val state = _uiState.value
        val task = state.tasks.getOrNull(state.currentIndex) ?: return

        _uiState.update { it.copy(phase = TaskPhase.Running, secondsLeft = task.durationSeconds) }
        recordingRepository.startRecording(viewModelScope)
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while(_uiState.value.secondsLeft > 0) {
                delay(1000)
                _uiState.update { it.copy(secondsLeft = it.secondsLeft - 1) }
            }
            finishRecording(task)
        }
    }

    fun onFinishEarly() {
        val state = _uiState.value
        if (state.phase != TaskPhase.Running) return
        val task = state.tasks.getOrNull(state.currentIndex) ?: return
        if (task.task != VoiceTask.CTD) return
        if (task.durationSeconds - state.secondsLeft < task.minSeconds) return

        timerJob?.cancel()
        timerJob = viewModelScope.launch { finishRecording(task) }
    }

    private suspend fun finishRecording(task: VoiceTaskItem) {
        val file = recordingRepository.stopRecording()
        if (file == null) {
            _uiState.update { it.copy(phase = TaskPhase.Rejected(QualityIssue.SILENCE)) }
            return
        }
        val issue = withContext(defaultDispatcher) {
            recordingRepository.checkQuality(file)
        }
        if (issue == null) {
            recordings[task.recordingId] = file
            _uiState.update { it.copy(phase = TaskPhase.Completed) }
        } else {
            file.delete()
            _uiState.update { it.copy(phase = TaskPhase.Rejected(issue)) }
        }
    }

    fun onNextTask() {
        if (_uiState.value.phase == TaskPhase.Completed) {
            if (_uiState.value.currentIndex == _uiState.value.tasks.size - 1) {
                val sessionId = _uiState.value.sessionId
                if (sessionId != null) {
                    recordingRepository.enqueueUpload(sessionId, recordings.toList())
                    recordings.clear()
                } else {
                    Log.w("VoiceExerciseVM", "No sessionId at the end of the exercise, ${recordings.size} recordings not uploaded")
                }
                reminderRepository.markCompleted()
                _uiState.update { it.copy(isExerciseFinished = true) }
            } else {
                _uiState.update {
                    it.copy(
                        currentIndex = it.currentIndex + 1,
                        phase = TaskPhase.ReadingInstruction,
                        secondsLeft = it.tasks[it.currentIndex + 1].durationSeconds
                    )
                }
            }
        }
    }

    override fun onCleared() {
        recordingRepository.release()
        super.onCleared()
    }
}
