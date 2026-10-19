package pl.zpi.seniorassistant.data.repository

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach
import pl.zpi.seniorassistant.core.network.*
import pl.zpi.seniorassistant.core.notifications.ReminderScheduler
import pl.zpi.seniorassistant.data.database.ReminderDao
import pl.zpi.seniorassistant.data.database.ReminderEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RemindersRepository @Inject constructor(
    private val apiService: BackendApiService,
    private val reminderDao: ReminderDao,
    @ApplicationContext private val context: Context
) {
    fun getAllReminders(): Flow<List<ReminderEntity>> {
        return reminderDao.getAllReminders().onEach { reminders ->
            ReminderScheduler.scheduleAllUpcomingNotifications(context, reminders)
        }
    }

    suspend fun fetchAndSyncRemindersForRange(startDate: LocalDate, endDate: LocalDate) {
        syncPendingLocalChanges()

        try {
            val startStr = startDate.toString()
            val endStr = endDate.toString()

            val remoteReminders = apiService.getRemindersForRange(startStr, endStr)

            val entities = remoteReminders.map { dto ->
                ReminderEntity(
                    remoteId = dto.id,
                    title = dto.title,
                    categoryName = dto.category,
                    timeLabel = dto.timeLabel,
                    date = dto.date,
                    rule = dto.rule,
                    isDone = dto.isDone,
                    isSynced = true,
                    pendingDelete = false
                )
            }

            reminderDao.replaceRemindersForRange(startStr, endStr, entities)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun addReminder(
        title: String,
        categoryName: String,
        timeLabel: String,
        date: String,
        rule: String?
    ) {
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

        val localEntities = datesToCreate.map { d ->
            ReminderEntity(
                title = title,
                categoryName = categoryName,
                timeLabel = timeLabel,
                date = d.toString(),
                rule = rule,
                isDone = false,
                isSynced = false
            )
        }
        reminderDao.insertAll(localEntities)

        try {
            val responseDto = apiService.createReminder(
                CreateReminderRequestDto(
                    title = title,
                    category = categoryName,
                    timeLabel = timeLabel,
                    date = date,
                    rule = rule
                )
            )

            val monday = startDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val sunday = monday.plusDays(6)
            fetchAndSyncRemindersForRange(monday, sunday)

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun toggleTaskCompletion(id: Long, isDone: Boolean) {
        reminderDao.updateTaskCompletion(id, isDone)

        if (isDone) {
            ReminderScheduler.cancelNotification(context, id)
        }

        val unsyncedList = reminderDao.getUnsyncedReminders()
        val entity = unsyncedList.find { it.id == id } ?: return

        if (entity.remoteId != null) {
            try {
                val response = apiService.updateReminderStatus(
                    entity.remoteId,
                    UpdateStatusRequestDto(isDone)
                )
                if (response.isSuccessful) {
                    reminderDao.insertReminder(entity.copy(isSynced = true))
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    suspend fun deleteReminder(id: Long) {
        val entity = reminderDao.getReminderById(id)
        if (entity != null) {
            deleteReminder(id, entity)
        } else {
            ReminderScheduler.cancelNotification(context, id)
            reminderDao.deleteReminderDirectly(id)
        }
    }

    suspend fun deleteReminder(id: Long, entity: ReminderEntity) {
        ReminderScheduler.cancelNotification(context, id)
        if (entity.remoteId == null) {
            reminderDao.deleteReminderDirectly(id)
        } else {
            reminderDao.markForDelete(id)
            try {
                val response = apiService.deleteReminder(entity.remoteId)
                if (response.isSuccessful) {
                    reminderDao.deleteReminderDirectly(id)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    suspend fun syncPendingLocalChanges() {
        val pendingDeletes = reminderDao.getPendingDeleteReminders()
        for (item in pendingDeletes) {
            if (item.remoteId != null) {
                try {
                    val res = apiService.deleteReminder(item.remoteId)
                    if (res.isSuccessful) {
                        reminderDao.deleteReminderDirectly(item.id)
                    }
                } catch (_: Exception) {}
            } else {
                reminderDao.deleteReminderDirectly(item.id)
            }
        }

        val unsynced = reminderDao.getUnsyncedReminders()
        for (item in unsynced) {
            if (item.remoteId == null) {
                try {
                    val dto = apiService.createReminder(
                        CreateReminderRequestDto(
                            title = item.title,
                            category = item.categoryName,
                            timeLabel = item.timeLabel,
                            date = item.date,
                            rule = item.rule
                        )
                    )
                    reminderDao.insertReminder(
                        item.copy(remoteId = dto.id, isSynced = true)
                    )
                } catch (_: Exception) {}
            } else {
                try {
                    val res = apiService.updateReminderStatus(
                        item.remoteId,
                        UpdateStatusRequestDto(item.isDone)
                    )
                    if (res.isSuccessful) {
                        reminderDao.insertReminder(item.copy(isSynced = true))
                    }
                } catch (_: Exception) {}
            }
        }
    }
}
