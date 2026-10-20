package pl.zpi.seniorassistant.core.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pl.zpi.seniorassistant.data.repository.RemindersRepository

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class SyncWorkerTest {

    private lateinit var context: Context
    private val workerParams = mockk<WorkerParameters>(relaxed = true)
    private val repository = mockk<RemindersRepository>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun doWork_returnsSuccessWhenSyncSucceeds() = runTest {
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } returns Unit

        val worker = SyncWorker(context, workerParams, repository)
        val result = worker.doWork()

        assertEquals(Result.success(), result)
        coVerify(exactly = 1) { repository.fetchAndSyncRemindersForRange(any(), any()) }
    }

    @Test
    fun doWork_returnsRetryWhenSyncThrowsException() = runTest {
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } throws RuntimeException("Network error")

        val worker = SyncWorker(context, workerParams, repository)
        val result = worker.doWork()

        assertEquals(Result.retry(), result)
        coVerify(exactly = 1) { repository.fetchAndSyncRemindersForRange(any(), any()) }
    }
}
