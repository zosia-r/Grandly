package pl.zpi.seniorassistant.data.repository

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import pl.zpi.seniorassistant.data.network.*
import pl.zpi.seniorassistant.data.alarm.ReminderScheduler
import pl.zpi.seniorassistant.core.utils.endOfWeek
import pl.zpi.seniorassistant.core.utils.startOfWeek
import pl.zpi.seniorassistant.data.database.ReminderDao
import pl.zpi.seniorassistant.data.database.ReminderEntity
import pl.zpi.seniorassistant.data.mapper.toEntity
import pl.zpi.seniorassistant.data.mapper.toModel
import pl.zpi.seniorassistant.data.model.Reminder
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import java.time.Instant

@Singleton
class RemindersRepository @Inject constructor(
    private val apiService: BackendApiService,
    private val reminderDao: ReminderDao,
    @ApplicationContext private val context: Context,
    private val session: SeniorSession,
    private val categories: CategoriesRepository
) {
    private val sendMutex = Mutex()

    fun getAllReminders(): Flow<List<Reminder>> =
        reminderDao.getAllReminders().map { rows -> rows.map { it.toModel() } }

    suspend fun refreshAlarms() {
        try {
            ReminderScheduler.syncAlarms(context, reminderDao.getAllOnce())
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun fetchAndSyncRemindersForRange(startDate: LocalDate, endDate: LocalDate) {
        syncPendingLocalChanges()
        val seniorId = session.seniorId() ?: return
        val zone = session.zoneId()

        val from = startDate.atStartOfDay(zone).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        val to = endDate.plusDays(1).atStartOfDay(zone).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

        try {
            if (session.zoneChangedSinceLastFetch()) {
                reminderDao.deleteAllSynced()
            }
            val unsynced = reminderDao.getUnsyncedReminders()

            val deletedReminders = reminderDao.getPendingDeleteReminders()
                .mapNotNull { it.remoteId }
                .toSet()

            val fetched = apiService.getOccurrences(seniorId, from, to)
                .map { it.toEntity(zone) }

            val resolvedMarks = resolveDoneMarksOfNewReminders(unsynced, fetched, startDate, endDate)

            val pendingMarks = (unsynced + resolvedMarks)
                .filter { it.remoteId != null && it.originalScheduledAt != null }
                .map { it.remoteId to it.originalScheduledAt }
                .toSet()

            val entities = fetched
                .filterNot { (it.remoteId to it.originalScheduledAt) in pendingMarks }
                .filterNot { it.remoteId in deletedReminders }

            reminderDao.replaceRemindersForRange(startDate.toString(), endDate.toString(), entities)
            session.rememberFetchZone()
            refreshAlarms()
            resolvedMarks.forEach { sendDoneMark(it) }
        } catch (e: CancellationException) {
            throw e
        }
        catch (e: Exception) {
            e.printStackTrace()
        }
        categories.refresh()
    }

    suspend fun addReminder(
        title: String,
        categoryName: String,
        timeLabel: String,
        date: String,
        rule: String?
    ) {
        withContext(NonCancellable) {
            val category = categories.find(categoryName, fetchIfMissing = false)
            val startDate = LocalDate.parse(date)

            val datesToCreate = mutableListOf<LocalDate>()
            when (rule) {
                "FREQ=DAILY" -> {
                    for (i in 0..6) {
                        datesToCreate.add(startDate.plusDays(i.toLong()))
                    }
                }
                "FREQ=WEEKLY" -> {
                    datesToCreate.add(startDate)
                    datesToCreate.add(startDate.plusWeeks(1))
                }
                else -> {
                    datesToCreate.add(startDate)
                }
            }
            val batchId = UUID.randomUUID().toString()

            val localEntities = datesToCreate.map { d ->
                ReminderEntity(
                    title = title,
                    categoryName = categoryName,
                    timeLabel = timeLabel,
                    date = d.toString(),
                    rule = rule,
                    isDone = false,
                    isSynced = false,
                    localBatchId = batchId,
                    graceMinutes = category?.graceMinutes,
                    allDay = category?.allDay ?: false
                )
            }
            reminderDao.insertAll(localEntities)
            refreshAlarms()

            if (sendBatch(batchId)) {
                fetchAndSyncRemindersForRange(startDate.startOfWeek(), startDate.endOfWeek())
            }
        }
    }

    suspend fun markDone(id: Long, completedAt: Instant = Instant.now()) {
        withContext(NonCancellable) {
            reminderDao.markDone(id, completedAt.toString())
            refreshAlarms()

            val row = reminderDao.getReminderById(id) ?: return@withContext
            sendDoneMark(row)
        }
    }

    suspend fun deleteReminder(id: Long) {
        withContext(NonCancellable) {
            val entity = reminderDao.getReminderById(id)
            if (entity != null) {
                deleteReminder(id, entity)
            } else {
                reminderDao.deleteReminderDirectly(id)
                refreshAlarms()
            }
        }
    }

    suspend fun deleteReminder(id: Long, entity: ReminderEntity) {
        val remoteId = entity.remoteId
        if (remoteId == null) {
            deleteUnsentCopies(entity)
            return
        }
        reminderDao.markReminderForDelete(remoteId)
        refreshAlarms()
        sendDelete(remoteId)
    }

    suspend fun syncPendingLocalChanges() {
        val pendingDeletes = reminderDao.getPendingDeleteReminders()
        pendingDeletes
            .filter { it.remoteId == null }
            .forEach { reminderDao.deleteReminderDirectly(it.id) }

        pendingDeletes
            .mapNotNull { it.remoteId }
            .distinct()
            .forEach { sendDelete(it) }

        val unsynced = reminderDao.getUnsyncedReminders()

        unsynced
            .filter { it.remoteId == null }
            .mapNotNull { it.localBatchId }
            .distinct()
            .forEach { sendBatch(it) }

        unsynced
            .filter { it.remoteId != null && it.isDone }
            .forEach { sendDoneMark(it) }
    }

    private suspend fun sendBatch(batchId: String): Boolean = sendMutex.withLock{
        val batch = reminderDao.getByBatchId(batchId)
        val first = batch.minByOrNull{ it.date } ?: return@withLock false
        val seniorId = session.seniorId() ?: return@withLock false
        val categoryId = categories.idForCode(first.categoryName) ?: return@withLock false

        try {
            val created = apiService.createReminder(
                CreateReminderBodyDto(
                    seniorId = seniorId,
                    categoryId = categoryId,
                    title = first.title,
                    startsAtLocal = "${first.date}T${first.timeLabel}:00",
                    rrule = first.rule
                )
            )
            reminderDao.attachDoneToRemote(batchId, created.id)
            reminderDao.deleteByBatchId(batchId)
            refreshAlarms()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private suspend fun resolveDoneMarksOfNewReminders(
        unsynced: List<ReminderEntity>,
        fetched: List<ReminderEntity>,
        startDate: LocalDate,
        endDate: LocalDate
    ): List<ReminderEntity> {
        val first = startDate.toString()
        val last = endDate.toString()
        val awaiting = unsynced.filter {
            it.remoteId != null && it.originalScheduledAt == null && it.date >= first && it.date <= last
        }
        val resolved = mutableListOf<ReminderEntity>()
        awaiting.forEach { row ->
            val match = fetched.firstOrNull {
                it.remoteId == row.remoteId && it.date == row.date && it.timeLabel == row.timeLabel
            }
            if (match == null) {
                reminderDao.deleteReminderDirectly(row.id)
            } else {
                val updated = row.copy(
                    originalScheduledAt = match.originalScheduledAt,
                    scheduledAt = match.scheduledAt
                )
                reminderDao.insertReminder(updated)
                resolved.add(updated)
            }
        }
        return resolved
    }

    private suspend fun sendDoneMark(item: ReminderEntity): Boolean {
        val reminderId = item.remoteId ?: return false
        val originalScheduledAt = item.originalScheduledAt ?: return false

        return try {
            val confirmed = apiService.completeOccurrence(
                reminderId,
                CompleteOccurrenceRequestDto(originalScheduledAt, item.completedAt)
            )
            reminderDao.insertReminder(
                item.copy(
                    status = confirmed.status,
                    isDone = confirmed.status == "DONE",
                    completedAt = confirmed.completedAt,
                    isSynced = true
                )
            )
            true
        } catch (e: HttpException) {
            if (e.code() == 404 || e.code() == 409) {
                reminderDao.insertReminder(item.copy(isSynced = true))
            }
            false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private suspend fun deleteUnsentCopies(entity: ReminderEntity) {
        val batchId = entity.localBatchId
        if (batchId == null) {
            reminderDao.deleteReminderDirectly(entity.id)
            refreshAlarms()
            return
        }

        sendMutex.withLock {
            reminderDao.deleteByBatchId(batchId)
            refreshAlarms()
        }
    }

    private suspend fun sendDelete(remoteId: String): Boolean {
        return try {
            val response = apiService.deleteReminder(remoteId)
            if (response.isSuccessful || response.code() == 404) {
                reminderDao.deleteByRemoteId(remoteId)
                true
            } else {
                false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
}

