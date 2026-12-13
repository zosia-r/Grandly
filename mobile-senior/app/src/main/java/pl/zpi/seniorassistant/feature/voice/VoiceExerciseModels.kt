package pl.zpi.seniorassistant.feature.voice

import pl.zpi.seniorassistant.data.model.QualityIssue

enum class VoiceTask() { SFT, PFT, CTD}

data class VoiceTaskItem(
    val recordingId: String,
    val task: VoiceTask,
    val instruction: String,
    val imageKey: String?,
    val durationSeconds: Int,
    val minSeconds: Int
)

sealed interface TaskPhase {
    object ReadingInstruction: TaskPhase
    object ReadyToStart: TaskPhase
    object Running: TaskPhase
    object Completed: TaskPhase
    data class Rejected(val issue: QualityIssue): TaskPhase
}

data class VoiceExerciseUiState(
    val sessionId: String?,
    val tasks: List<VoiceTaskItem>,
    val currentIndex: Int,
    val phase: TaskPhase,
    val secondsLeft: Int,
    val isExerciseFinished: Boolean,
    val isLoading: Boolean,
    val loadError: Boolean
)
