package pl.zpi.seniorassistant.core.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pl.zpi.seniorassistant.data.repository.RemindersRepository
import java.time.DayOfWeek
import java.time.LocalDate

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

    @Before
    fun stubAlarms() {
        coEvery { repository.refreshAlarms() } returns Unit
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

    @Test
    fun doWork_rebuildsTheAlarmsBeforeTryingTheNetwork() = runTest {
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } returns Unit

        SyncWorker(context, workerParams, repository).doWork()

        coVerifyOrder {
            repository.refreshAlarms()
            repository.fetchAndSyncRemindersForRange(any(), any())
        }
    }

    @Test
    fun doWork_noInternet_stillRebuildsTheAlarms() = runTest {
        coEvery { repository.fetchAndSyncRemindersForRange(any(), any()) } throws RuntimeException("Offline")

        val result = SyncWorker(context, workerParams, repository).doWork()

        assertEquals(Result.retry(), result)
        coVerify(exactly = 1) { repository.refreshAlarms() }
    }

    @Test
    fun doWork_fetchesTheCurrentWeekFromMondayToSunday() = runTest {
        val monday = slot<LocalDate>()
        val sunday = slot<LocalDate>()
        coEvery { repository.fetchAndSyncRemindersForRange(capture(monday), capture(sunday)) } returns Unit

        SyncWorker(context, workerParams, repository).doWork()

        assertEquals(DayOfWeek.MONDAY, monday.captured.dayOfWeek)
        assertEquals(monday.captured.plusDays(6), sunday.captured)
        assertTrue(!LocalDate.now().isBefore(monday.captured))
        assertTrue(!LocalDate.now().isAfter(sunday.captured))
    }
}
