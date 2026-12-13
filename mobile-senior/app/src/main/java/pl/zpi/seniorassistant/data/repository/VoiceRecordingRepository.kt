package pl.zpi.seniorassistant.data.repository

import kotlinx.coroutines.CoroutineScope
import pl.zpi.seniorassistant.data.audio.RecordingQualityChecker
import pl.zpi.seniorassistant.data.audio.WavRecorder
import pl.zpi.seniorassistant.data.model.QualityIssue
import java.io.File
import javax.inject.Inject

class VoiceRecordingRepository @Inject constructor(
    private val recorder: WavRecorder,
    private val checker: RecordingQualityChecker,
    private val uploadScheduler: VoiceUploadScheduler
) {
    fun startRecording(scope: CoroutineScope): File = recorder.start(scope)

    suspend fun stopRecording(): File? = recorder.stop()

    fun checkQuality(file: File): QualityIssue? = checker.check(file, recorder.durationSeconds(file))

    fun release() = recorder.release()

    fun enqueueUpload(sessionId: String, recordings: List<Pair<String, File>>) =
        uploadScheduler.enqueue(sessionId, recordings)

    fun clearPendingUploads() = uploadScheduler.clearAll()
}
