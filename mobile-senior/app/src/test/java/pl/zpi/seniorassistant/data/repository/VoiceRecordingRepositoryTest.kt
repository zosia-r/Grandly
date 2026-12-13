package pl.zpi.seniorassistant.data.repository

import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zpi.seniorassistant.data.audio.RecordingQualityChecker
import pl.zpi.seniorassistant.data.audio.WavRecorder
import pl.zpi.seniorassistant.data.model.QualityIssue
import java.io.File

class VoiceRecordingRepositoryTest {

    private val recorder = mockk<WavRecorder>()
    private val checker = mockk<RecordingQualityChecker>()
    private val scheduler = mockk<VoiceUploadScheduler>()
    private val repository = VoiceRecordingRepository(recorder, checker, scheduler)

    @Test
    fun checkQuality_usesTheLengthOfTheRecording() {
        val file = File("r.wav")
        every { recorder.durationSeconds(file) } returns 2.0
        every { checker.check(file, 2.0) } returns QualityIssue.TOO_SHORT

        assertEquals(QualityIssue.TOO_SHORT, repository.checkQuality(file))
    }

    @Test
    fun enqueueUpload_andClear_goToTheScheduler() {
        val recordings = listOf("r1" to File("r1.wav"))
        every { scheduler.enqueue(any(), any()) } just Runs
        every { scheduler.clearAll() } just Runs

        repository.enqueueUpload("s1", recordings)
        repository.clearPendingUploads()

        verify(exactly = 1) { scheduler.enqueue("s1", recordings) }
        verify(exactly = 1) { scheduler.clearAll() }
    }
}
