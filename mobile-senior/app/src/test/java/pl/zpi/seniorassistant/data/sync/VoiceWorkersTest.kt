package pl.zpi.seniorassistant.data.sync

import android.content.Context
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import pl.zpi.seniorassistant.data.repository.VoiceRepository
import pl.zpi.seniorassistant.data.repository.VoiceUploadResult
import java.io.File

class VoiceWorkersTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val context = mockk<Context>(relaxed = true)
    private val repository = mockk<VoiceRepository>()

    private fun params(
        data: androidx.work.Data,
        attempt: Int = 0
    ): WorkerParameters = mockk<WorkerParameters>(relaxed = true) {
        every { inputData } returns data
        every { runAttemptCount } returns attempt
    }

    private fun uploadWorker(data: androidx.work.Data) =
        VoiceUploadWorker(context, params(data), repository)

    private fun completeWorker(data: androidx.work.Data, attempt: Int = 0) =
        VoiceCompleteWorker(context, params(data, attempt), repository)

    private fun uploadData(file: File, sessionId: String? = "s1", recordingId: String? = "r1") = workDataOf(
        VoiceUploadWorker.KEY_SESSION_ID to sessionId,
        VoiceUploadWorker.KEY_RECORDING_ID to recordingId,
        VoiceUploadWorker.KEY_FILE_PATH to file.absolutePath
    )

    private fun recordedFile(): File = folder.newFile("nagranie.wav").also { it.writeBytes(ByteArray(10)) }

    @Test
    fun upload_missingSessionOrRecordingIdFails() = runTest {
        val file = recordedFile()

        assertEquals(Result.failure(), uploadWorker(uploadData(file, sessionId = null)).doWork())
        assertEquals(Result.failure(), uploadWorker(uploadData(file, recordingId = null)).doWork())
        assertTrue(file.exists())
    }

    @Test
    fun upload_missingFilePathFails() = runTest {
        val data = workDataOf(
            VoiceUploadWorker.KEY_SESSION_ID to "s1",
            VoiceUploadWorker.KEY_RECORDING_ID to "r1"
        )

        assertEquals(Result.failure(), uploadWorker(data).doWork())
    }

    @Test
    fun upload_fileThatNoLongerExistsFailsWithoutCallingBackend() = runTest {
        val file = File(folder.root, "nie-ma.wav")

        val result = uploadWorker(uploadData(file)).doWork()

        assertEquals(Result.failure(), result)
        coVerify(exactly = 0) { repository.uploadRecording(any(), any(), any(), any(), any()) }
    }

    @Test
    fun upload_successDeletesLocalFile() = runTest {
        val file = recordedFile()
        coEvery { repository.uploadRecording("s1", "r1", file, any(), any()) } returns VoiceUploadResult.SUCCESS

        val result = uploadWorker(uploadData(file)).doWork()

        assertEquals(Result.success(), result)
        assertFalse(file.exists())
    }

    @Test
    fun upload_retryKeepsLocalFileForNextAttempt() = runTest {
        val file = recordedFile()
        coEvery { repository.uploadRecording(any(), any(), any(), any(), any()) } returns VoiceUploadResult.RETRY

        val result = uploadWorker(uploadData(file)).doWork()

        assertEquals(Result.retry(), result)
        assertTrue(file.exists())
    }

    @Test
    fun upload_rejectedDeletesLocalFileAndFails() = runTest {
        val file = recordedFile()
        coEvery { repository.uploadRecording(any(), any(), any(), any(), any()) } returns VoiceUploadResult.REJECTED

        val result = uploadWorker(uploadData(file)).doWork()

        assertEquals(Result.failure(), result)
        assertFalse(file.exists())
    }

    @Test
    fun complete_missingSessionIdFails() = runTest {
        assertEquals(Result.failure(), completeWorker(workDataOf()).doWork())
    }

    @Test
    fun complete_successFinishesWork() = runTest {
        coEvery { repository.completeSession("s1") } returns true

        val result = completeWorker(workDataOf(VoiceUploadWorker.KEY_SESSION_ID to "s1")).doWork()

        assertEquals(Result.success(), result)
    }

    @Test
    fun complete_failureIsRetriedUpToFiveAttempts() = runTest {
        coEvery { repository.completeSession("s1") } returns false
        val data = workDataOf(VoiceUploadWorker.KEY_SESSION_ID to "s1")

        for (attempt in 0..4) {
            assertEquals("próba $attempt", Result.retry(), completeWorker(data, attempt).doWork())
        }
        assertEquals(Result.failure(), completeWorker(data, attempt = 5).doWork())
    }
}
