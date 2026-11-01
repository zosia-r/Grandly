package pl.zpi.seniorassistant.core.sync


import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.*
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import pl.zpi.seniorassistant.core.utils.endOfWeek
import pl.zpi.seniorassistant.core.utils.startOfWeek
import pl.zpi.seniorassistant.data.repository.RemindersRepository
import java.time.LocalDate
import java.util.concurrent.TimeUnit

@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val repository: RemindersRepository
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        repository.refreshAlarms()
        return try {
            val today = LocalDate.now()
            repository.fetchAndSyncRemindersForRange(today.startOfWeek(), today.endOfWeek())
            Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "reminders_periodic_sync_work"

        fun schedulePeriodicSync(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val syncRequest = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                syncRequest
            )
        }
    }
}