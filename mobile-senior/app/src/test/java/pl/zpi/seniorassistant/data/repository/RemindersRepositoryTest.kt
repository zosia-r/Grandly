package pl.zpi.seniorassistant.data.repository

import android.app.AlarmManager
import android.content.Context
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.Runs
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.slot
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.After
import org.junit.Before
import org.junit.Test
import pl.zpi.seniorassistant.data.network.BackendApiService
import pl.zpi.seniorassistant.data.network.CategoryDto
import pl.zpi.seniorassistant.data.network.CreateReminderBodyDto
import pl.zpi.seniorassistant.data.network.OccurrenceDto
import pl.zpi.seniorassistant.data.network.ReminderResponseDto
import pl.zpi.seniorassistant.data.alarm.ReminderScheduler
import pl.zpi.seniorassistant.data.database.CategoryEntity
import pl.zpi.seniorassistant.data.database.ReminderDao
import pl.zpi.seniorassistant.data.database.ReminderEntity
import pl.zpi.seniorassistant.data.mapper.toModel
import okhttp3.ResponseBody.Companion.toResponseBody
import pl.zpi.seniorassistant.data.network.CompleteOccurrenceRequestDto
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class RemindersRepositoryTest {

    private val apiService = mockk<BackendApiService>()
    private val reminderDao = mockk<ReminderDao>()
    private val context = mockk<Context>(relaxed = true) {
        every { getSystemService(Context.ALARM_SERVICE) } returns mockk<AlarmManager>(relaxed = true)
    }
    private val session = mockk<SeniorSession> {
        every { seniorId() } returns "senior-1"
        every { zoneId() } returns ZoneId.of("Europe/Warsaw")
        every { zoneChangedSinceLastFetch() } returns false
        every { rememberFetchZone() } just Runs
    }
    private val categories = mockk<CategoriesRepository> {
        coEvery { idForCode(any()) } returns "cat-1"
        coEvery { find(any(), any()) } returns null
        coEvery { refresh() } returns Unit
    }
    private val repository = RemindersRepository(apiService, reminderDao, context, session, categories)

    private fun occurrenceDto(
        reminderId: String = "r1",
        originalScheduledAt: String = "2025-05-10T06:00:00Z",
        scheduledAt: String = originalScheduledAt,
        status: String = "PENDING",
        title: String = "Leki",
        categoryCode: String = "MEDICATION",
        completedAt: String? = null
    ) = OccurrenceDto(
        id = null,
        reminderId = reminderId,
        originalScheduledAt = originalScheduledAt,
        scheduledAt = scheduledAt,
        status = status,
        completedAt = completedAt,
        title = title,
        description = null,
        category = CategoryDto(
            id = "c1",
            code = categoryCode,
            requiresConfirmation = true,
            graceMinutes = 30,
            notifyCaregiverOnMiss = true,
            allDay = false,
            showInCalendar = false,
            notifyMinutesBefore = emptyList()
        )
    )

    // The scheduler talks to the Android alarm system, which is not available in a plain unit test
    @Before
    fun mockScheduler() {
        mockkObject(ReminderScheduler)
        every { ReminderScheduler.syncAlarms(any(), any()) } just Runs
        coEvery { reminderDao.getAllOnce() } returns emptyList()
        coEvery { reminderDao.attachDoneToRemote(any(), any()) } returns Unit
    }

    @After
    fun unmockScheduler() {
        unmockkObject(ReminderScheduler)
    }

    // Every insertAll is remembered; the batch lookup answers with the last inserted copies
    private val inserted = mutableListOf<List<ReminderEntity>>()

    private fun stubLocalCopies() {
        coEvery { reminderDao.insertAll(capture(inserted)) } returns Unit
        coEvery { reminderDao.getByBatchId(any()) } answers {
            inserted.last().mapIndexed { index, entity -> entity.copy(id = index + 1L) }
        }
        coEvery { reminderDao.deleteByBatchId(any()) } returns Unit
    }

    private fun stubBackendAcceptsReminder() {
        coEvery { apiService.createReminder(any()) } returns ReminderResponseDto(
            id = "r-new", seniorId = "senior-1", categoryId = "cat-1", title = "Aspiryna",
            description = null, startsAtLocal = "2025-05-12T08:00:00", rrule = null, isActive = true
        )
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns emptyList()
        coEvery { apiService.getOccurrences(any(), any(), any()) } returns emptyList()
        coEvery { reminderDao.replaceRemindersForRange(any(), any(), any()) } returns Unit
    }

    private fun unsentCopy(id: Long, batchId: String, date: String) = ReminderEntity(
        id = id,
        title = "Aspiryna",
        categoryName = "MEDICATION",
        timeLabel = "08:00",
        date = date,
        rule = "FREQ=DAILY",
        isSynced = false,
        localBatchId = batchId
    )

    private fun stubCreateAccepted() {
        coEvery { apiService.createReminder(any()) } returns ReminderResponseDto(
            id = "r-new", seniorId = "senior-1", categoryId = "cat-1", title = "Aspiryna",
            description = null, startsAtLocal = "2025-05-12T08:00:00", rrule = null, isActive = true
        )
        coEvery { reminderDao.deleteByBatchId(any()) } returns Unit
    }

    // A row downloaded from the backend that the senior has just marked as done
    private fun doneMark(id: Long = 5L, completedAt: String = "2025-05-12T06:05:00Z") = ReminderEntity(
        id = id,
        remoteId = "r1",
        originalScheduledAt = "2025-05-12T06:00:00Z",
        scheduledAt = "2025-05-12T06:00:00Z",
        status = "DONE",
        title = "Leki",
        categoryName = "MEDICATION",
        timeLabel = "08:00",
        date = "2025-05-12",
        isDone = true,
        completedAt = completedAt,
        isSynced = false
    )

    private fun httpError(code: Int) =
        HttpException(Response.error<Any>(code, "".toResponseBody(null)))

    // A synced row of the series "r1" (one occurrence per day)
    private fun seriesRow(id: Long, day: String) = ReminderEntity(
        id = id,
        remoteId = "r1",
        originalScheduledAt = "2025-05-${day}T06:00:00Z",
        scheduledAt = "2025-05-${day}T06:00:00Z",
        title = "Leki",
        categoryName = "MEDICATION",
        timeLabel = "08:00",
        date = "2025-05-$day",
        isSynced = true
    )

    @Test
    fun getAllReminders_delegatesToDao() = runTest {
        val list = listOf(
            ReminderEntity(
                id = 1L,
                title = "Aspiryna",
                categoryName = "MEDICATION",
                timeLabel = "08:00",
                date = "2025-01-01",
                rule = null,
                isDone = false
            )
        )
        every { reminderDao.getAllReminders() } returns flowOf(list)

        val result = repository.getAllReminders().first()

        assertEquals(list.map { it.toModel() }, result)
        coVerify(exactly = 1) { reminderDao.getAllReminders() }
    }

    @Test
    fun fetchAndSyncRemindersForRange_asksForOccurrencesOfTheSeniorInTheSeniorsZone() = runTest {
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns emptyList()
        coEvery { apiService.getOccurrences(any(), any(), any()) } returns emptyList()
        coEvery { reminderDao.replaceRemindersForRange(any(), any(), any()) } returns Unit

        repository.fetchAndSyncRemindersForRange(
            LocalDate.of(2025, 5, 5),
            LocalDate.of(2025, 5, 11)
        )

        // Monday 00:00 up to (exclusive) the next Monday 00:00, Warsaw summer time is +02:00
        coVerify(exactly = 1) {
            apiService.getOccurrences(
                "senior-1",
                "2025-05-05T00:00:00+02:00",
                "2025-05-12T00:00:00+02:00"
            )
        }
    }

    @Test
    fun fetchAndSyncRemindersForRange_otherZone_changesTheOffsetOfTheRange() = runTest {
        every { session.zoneId() } returns ZoneId.of("America/New_York")
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns emptyList()
        coEvery { apiService.getOccurrences(any(), any(), any()) } returns emptyList()
        coEvery { reminderDao.replaceRemindersForRange(any(), any(), any()) } returns Unit

        repository.fetchAndSyncRemindersForRange(
            LocalDate.of(2025, 5, 5),
            LocalDate.of(2025, 5, 11)
        )

        coVerify(exactly = 1) {
            apiService.getOccurrences(
                "senior-1",
                "2025-05-05T00:00:00-04:00",
                "2025-05-12T00:00:00-04:00"
            )
        }
    }

    @Test
    fun fetchAndSyncRemindersForRange_replacesTheRangeWithMappedOccurrences() = runTest {
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns emptyList()
        coEvery { apiService.getOccurrences(any(), any(), any()) } returns listOf(
            occurrenceDto(originalScheduledAt = "2025-05-10T06:00:00Z", status = "DONE")
        )
        val captured = slot<List<ReminderEntity>>()
        coEvery {
            reminderDao.replaceRemindersForRange("2025-05-05", "2025-05-11", capture(captured))
        } returns Unit

        repository.fetchAndSyncRemindersForRange(
            LocalDate.of(2025, 5, 5),
            LocalDate.of(2025, 5, 11)
        )

        assertEquals(1, captured.captured.size)
        val entity = captured.captured[0]
        assertEquals("r1", entity.remoteId)
        assertEquals("2025-05-10T06:00:00Z", entity.originalScheduledAt)
        assertEquals("Leki", entity.title)
        assertEquals("MEDICATION", entity.categoryName)
        // 06:00Z is 08:00 in Warsaw in May
        assertEquals("08:00", entity.timeLabel)
        assertEquals("2025-05-10", entity.date)
        assertEquals(true, entity.isDone)
        assertEquals(true, entity.isSynced)
    }

    @Test
    fun fetchAndSyncRemindersForRange_noSeniorId_doesNotCallTheBackendOrTouchTheDatabase() = runTest {
        every { session.seniorId() } returns null
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns emptyList()

        repository.fetchAndSyncRemindersForRange(
            LocalDate.of(2025, 5, 5),
            LocalDate.of(2025, 5, 11)
        )

        coVerify(exactly = 0) { apiService.getOccurrences(any(), any(), any()) }
        coVerify(exactly = 0) { reminderDao.replaceRemindersForRange(any(), any(), any()) }
    }

    @Test
    fun fetchAndSyncRemindersForRange_handlesNetworkExceptionGracefully() = runTest {
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns emptyList()
        coEvery { apiService.getOccurrences(any(), any(), any()) } throws IOException("No internet")

        repository.fetchAndSyncRemindersForRange(
            LocalDate.of(2025, 5, 5),
            LocalDate.of(2025, 5, 11)
        )

        coVerify(exactly = 1) { apiService.getOccurrences(any(), any(), any()) }
        coVerify(exactly = 0) { reminderDao.replaceRemindersForRange(any(), any(), any()) }
    }

    @Test
    fun addReminder_copiesTakeTheGraceTimeFromTheCategory() = runTest {
        stubLocalCopies()
        coEvery { apiService.createReminder(any()) } throws IOException("Offline")
        coEvery { categories.find("MEDICATION", any()) } returns CategoryEntity("MEDICATION", "id-med", 30, false)

        repository.addReminder("Aspiryna", "MEDICATION", "08:00", "2025-05-12", "FREQ=DAILY")

        val copies = inserted.single()
        assertEquals(setOf<Int?>(30), copies.map { it.graceMinutes }.toSet())
        assertEquals(setOf(false), copies.map { it.allDay }.toSet())
    }

    @Test
    fun addReminder_copiesTakeTheAllDayFlagFromTheCategory() = runTest {
        stubLocalCopies()
        coEvery { apiService.createReminder(any()) } throws IOException("Offline")
        coEvery { categories.find("BIRTHDAY", any()) } returns CategoryEntity("BIRTHDAY", "id-birthday", null, true)

        repository.addReminder("Urodziny", "BIRTHDAY", "00:00", "2025-05-12", null)

        val copy = inserted.single().single()
        assertEquals(true, copy.allDay)
        assertEquals(null, copy.graceMinutes)
    }

    @Test
    fun addReminder_categoryNotFound_copiesGetNoGraceTimeAndAreNotAllDay() = runTest {
        stubLocalCopies()
        coEvery { apiService.createReminder(any()) } throws IOException("Offline")
        coEvery { categories.find(any(), any()) } returns null

        repository.addReminder("Cos", "SPORT", "08:00", "2025-05-12", null)

        val copy = inserted.single().single()
        assertEquals(null, copy.graceMinutes)
        assertEquals(false, copy.allDay)
    }

    @Test
    fun addReminder_looksTheCategoryUpWithoutTheNetwork() = runTest {
        stubLocalCopies()
        coEvery { apiService.createReminder(any()) } throws IOException("Offline")

        repository.addReminder("Aspiryna", "MEDICATION", "08:00", "2025-05-12", null)

        coVerify(exactly = 1) { categories.find("MEDICATION", false) }
    }

    @Test
    fun addReminder_savesTheCopiesBeforeAskingForTheCategoryIdOverTheNetwork() = runTest {
        stubLocalCopies()
        coEvery { apiService.createReminder(any()) } throws IOException("Offline")

        repository.addReminder("Aspiryna", "MEDICATION", "08:00", "2025-05-12", null)

        coVerifyOrder {
            categories.find("MEDICATION", false)
            reminderDao.insertAll(any())
            categories.idForCode("MEDICATION")
        }
    }

    @Test
    fun addReminder_dailyRule_createsSevenLocalCopiesSharingOneBatchId() = runTest {
        stubLocalCopies()
        coEvery { apiService.createReminder(any()) } throws IOException("Offline")

        repository.addReminder("Aspiryna", "MEDICATION", "08:00", "2025-05-12", "FREQ=DAILY")

        val copies = inserted.single()
        assertEquals(7, copies.size)
        assertEquals("2025-05-12", copies[0].date)
        assertEquals("2025-05-18", copies[6].date)
        assertEquals(1, copies.map { it.localBatchId }.toSet().size)
        assertNotNull(copies[0].localBatchId)
    }

    @Test
    fun addReminder_weeklyRule_createsTwoLocalCopies() = runTest {
        stubLocalCopies()
        coEvery { apiService.createReminder(any()) } throws IOException("Offline")

        repository.addReminder("Lekarz", "DOCTOR", "10:00", "2025-05-12", "FREQ=WEEKLY")

        val copies = inserted.single()
        assertEquals(2, copies.size)
        assertEquals("2025-05-12", copies[0].date)
        assertEquals("2025-05-19", copies[1].date)
    }

    @Test
    fun addReminder_oneTimeReminder_createsOneCopyWithABatchId() = runTest {
        stubLocalCopies()
        coEvery { apiService.createReminder(any()) } throws IOException("Offline")

        repository.addReminder("Lekarz", "DOCTOR", "10:00", "2025-05-12", null)

        val copies = inserted.single()
        assertEquals(1, copies.size)
        assertNotNull(copies[0].localBatchId)
    }

    @Test
    fun addReminder_twoSeparateAdds_getDifferentBatchIds() = runTest {
        stubLocalCopies()
        coEvery { apiService.createReminder(any()) } throws IOException("Offline")

        repeat(2) {
            repository.addReminder("Aspiryna", "MEDICATION", "08:00", "2025-05-12", "FREQ=DAILY")
        }

        assertEquals(2, inserted.size)
        assertNotEquals(inserted[0][0].localBatchId, inserted[1][0].localBatchId)
    }

    @Test
    fun addReminder_sendsOneRequestForTheWholeBatch() = runTest {
        stubLocalCopies()
        stubBackendAcceptsReminder()

        repository.addReminder("Aspiryna", "MEDICATION", "08:00", "2025-05-12", "FREQ=DAILY")

        coVerify(exactly = 1) {
            apiService.createReminder(
                CreateReminderBodyDto(
                    seniorId = "senior-1",
                    categoryId = "cat-1",
                    title = "Aspiryna",
                    description = null,
                    startsAtLocal = "2025-05-12T08:00:00",
                    rrule = "FREQ=DAILY"
                )
            )
        }
    }

    @Test
    fun addReminder_oneTimeReminder_isSentWithoutRule() = runTest {
        stubLocalCopies()
        stubBackendAcceptsReminder()

        repository.addReminder("Lekarz", "DOCTOR", "14:30", "2025-05-12", null)

        coVerify(exactly = 1) {
            apiService.createReminder(
                CreateReminderBodyDto(
                    seniorId = "senior-1",
                    categoryId = "cat-1",
                    title = "Lekarz",
                    description = null,
                    startsAtLocal = "2025-05-12T14:30:00",
                    rrule = null
                )
            )
        }
    }

    @Test
    fun addReminder_startsFromTheEarliestCopy() = runTest {
        stubLocalCopies()
        stubBackendAcceptsReminder()
        // The lookup returns the copies in reverse order
        coEvery { reminderDao.getByBatchId(any()) } answers {
            inserted.last().mapIndexed { index, entity -> entity.copy(id = index + 1L) }.reversed()
        }

        repository.addReminder("Aspiryna", "MEDICATION", "08:00", "2025-05-12", "FREQ=DAILY")

        coVerify(exactly = 1) {
            apiService.createReminder(match { it.startsAtLocal == "2025-05-12T08:00:00" })
        }
    }

    @Test
    fun addReminder_sendsTheIdOfTheCategoryOfTheReminder() = runTest {
        stubLocalCopies()
        stubBackendAcceptsReminder()
        coEvery { categories.idForCode("DOCTOR") } returns "cat-doctor"

        repository.addReminder("Lekarz", "DOCTOR", "14:30", "2025-05-12", null)

        coVerify(exactly = 1) {
            apiService.createReminder(match { it.categoryId == "cat-doctor" })
        }
    }

    @Test
    fun addReminder_backendAccepts_removesTheBatchAndRefreshesTheWeek() = runTest {
        stubLocalCopies()
        stubBackendAcceptsReminder()

        repository.addReminder("Aspiryna", "MEDICATION", "08:00", "2025-05-14", "FREQ=DAILY")

        val batchId = inserted.single()[0].localBatchId!!
        coVerify(exactly = 1) { reminderDao.deleteByBatchId(batchId) }
        // The week of 2025-05-14 starts on Monday 2025-05-12
        coVerify(exactly = 1) {
            apiService.getOccurrences(
                "senior-1",
                "2025-05-12T00:00:00+02:00",
                "2025-05-19T00:00:00+02:00"
            )
        }
    }

    @Test
    fun addReminder_copiesGetAlarmsAtOnce_evenWithoutTheInternet() = runTest {
        stubLocalCopies()
        coEvery { apiService.createReminder(any()) } throws IOException("Offline")

        repository.addReminder("Aspiryna", "MEDICATION", "08:00", "2025-05-12", "FREQ=DAILY")

        // Once, after the copies were saved; nothing changes afterwards because nothing was sent
        verify(exactly = 1) { ReminderScheduler.syncAlarms(context, any()) }
    }

    @Test
    fun addReminder_backendAccepts_alarmsAreRebuiltAfterTheCopiesAreRemoved() = runTest {
        stubLocalCopies()
        stubBackendAcceptsReminder()

        repository.addReminder("Aspiryna", "MEDICATION", "08:00", "2025-05-12", "FREQ=DAILY")

        coVerifyOrder {
            reminderDao.insertAll(any())
            ReminderScheduler.syncAlarms(context, any())
            apiService.createReminder(any())
            reminderDao.deleteByBatchId(any())
            ReminderScheduler.syncAlarms(context, any())
        }
    }

    @Test
    fun addReminder_networkError_keepsTheCopiesAndDoesNotRefresh() = runTest {
        stubLocalCopies()
        coEvery { apiService.createReminder(any()) } throws IOException("Offline")

        repository.addReminder("Aspiryna", "MEDICATION", "08:00", "2025-05-12", "FREQ=DAILY")

        coVerify(exactly = 0) { reminderDao.deleteByBatchId(any()) }
        coVerify(exactly = 0) { apiService.getOccurrences(any(), any(), any()) }
    }

    @Test
    fun addReminder_noSeniorId_sendsNothingAndKeepsTheCopies() = runTest {
        stubLocalCopies()
        every { session.seniorId() } returns null

        repository.addReminder("Aspiryna", "MEDICATION", "08:00", "2025-05-12", "FREQ=DAILY")

        coVerify(exactly = 0) { apiService.createReminder(any()) }
        coVerify(exactly = 0) { reminderDao.deleteByBatchId(any()) }
    }

    @Test
    fun addReminder_unknownCategory_sendsNothingAndKeepsTheCopies() = runTest {
        stubLocalCopies()
        coEvery { categories.idForCode(any()) } returns null

        repository.addReminder("Aspiryna", "MEDICATION", "08:00", "2025-05-12", "FREQ=DAILY")

        coVerify(exactly = 0) { apiService.createReminder(any()) }
        coVerify(exactly = 0) { reminderDao.deleteByBatchId(any()) }
    }

    // The screens close right after "Save", "Done" or "Delete" and cancel the coroutine that
    // started the work; the work must still go through
    @Test
    fun addReminder_cancelledWhileSending_stillFinishesAndLeavesNoCopiesToSendAgain() = runTest {
        stubLocalCopies()
        stubBackendAcceptsReminder()
        val requestStarted = CompletableDeferred<Unit>()
        coEvery { apiService.createReminder(any()) } coAnswers {
            requestStarted.complete(Unit)
            delay(100)
            ReminderResponseDto("r-new", "senior-1", "cat-1", "Aspiryna", null, "2025-05-12T08:00:00", null, true)
        }

        val job = launch {
            repository.addReminder("Aspiryna", "MEDICATION", "08:00", "2025-05-12", "FREQ=DAILY")
        }
        requestStarted.await()
        job.cancel()
        job.join()

        coVerify(exactly = 1) { apiService.createReminder(any()) }
        coVerify(exactly = 1) { reminderDao.deleteByBatchId(any()) }
        coVerify(exactly = 1) { apiService.getOccurrences(any(), any(), any()) }
    }

    @Test
    fun markDone_cancelledWhileSending_stillSavesTheConfirmation() = runTest {
        coEvery { reminderDao.markDone(5L, any()) } returns Unit
        coEvery { reminderDao.getReminderById(5L) } returns doneMark()
        val requestStarted = CompletableDeferred<Unit>()
        coEvery { apiService.completeOccurrence(any(), any()) } coAnswers {
            requestStarted.complete(Unit)
            delay(100)
            occurrenceDto(status = "DONE", completedAt = "2025-05-12T06:05:00Z")
        }
        coEvery { reminderDao.insertReminder(any()) } returns 5L

        val job = launch { repository.markDone(5L) }
        requestStarted.await()
        job.cancel()
        job.join()

        coVerify(exactly = 1) { reminderDao.insertReminder(match { it.isSynced }) }
    }

    @Test
    fun deleteReminder_cancelledWhileSending_stillRemovesTheRows() = runTest {
        val rows = listOf(seriesRow(4, "12"))
        coEvery { reminderDao.getReminderById(4L) } returns rows[0]
        coEvery { reminderDao.getByRemoteId("r1") } returns rows
        coEvery { reminderDao.markReminderForDelete("r1") } returns Unit
        coEvery { reminderDao.deleteByRemoteId("r1") } returns Unit
        val requestStarted = CompletableDeferred<Unit>()
        coEvery { apiService.deleteReminder("r1") } coAnswers {
            requestStarted.complete(Unit)
            delay(100)
            Response.success(Unit)
        }

        val job = launch { repository.deleteReminder(4L) }
        requestStarted.await()
        job.cancel()
        job.join()

        coVerify(exactly = 1) { reminderDao.deleteByRemoteId("r1") }
    }

    @Test
    fun markDone_savesTheMarkAndRebuildsTheAlarms() = runTest {
        coEvery { reminderDao.markDone(5L, any()) } returns Unit
        coEvery { reminderDao.getReminderById(5L) } returns null

        repository.markDone(5L, Instant.parse("2025-05-12T06:05:00Z"))

        coVerify(exactly = 1) { reminderDao.markDone(5L, "2025-05-12T06:05:00Z") }
        // The row is done now, so its alarm is no longer among the wanted ones
        verify(exactly = 1) { ReminderScheduler.syncAlarms(context, any()) }
    }

    @Test
    fun markDone_sendsTheOriginalTimeAndTheTimeOfTheTap() = runTest {
        coEvery { reminderDao.markDone(5L, any()) } returns Unit
        coEvery { reminderDao.getReminderById(5L) } returns doneMark()
        coEvery { apiService.completeOccurrence(any(), any()) } returns
            occurrenceDto(status = "DONE", completedAt = "2025-05-12T06:05:00Z")
        coEvery { reminderDao.insertReminder(any()) } returns 5L

        repository.markDone(5L, Instant.parse("2025-05-12T06:05:00Z"))

        coVerify(exactly = 1) {
            apiService.completeOccurrence(
                "r1",
                CompleteOccurrenceRequestDto("2025-05-12T06:00:00Z", "2025-05-12T06:05:00Z")
            )
        }
    }

    @Test
    fun markDone_backendAccepts_savesTheBackendsStateAsSynced() = runTest {
        coEvery { reminderDao.markDone(5L, any()) } returns Unit
        coEvery { reminderDao.getReminderById(5L) } returns doneMark()
        coEvery { apiService.completeOccurrence(any(), any()) } returns
            occurrenceDto(status = "DONE", completedAt = "2025-05-12T06:05:01Z")
        val saved = slot<ReminderEntity>()
        coEvery { reminderDao.insertReminder(capture(saved)) } returns 5L

        repository.markDone(5L)

        assertEquals(5L, saved.captured.id)
        assertEquals("DONE", saved.captured.status)
        assertEquals("2025-05-12T06:05:01Z", saved.captured.completedAt)
        assertEquals(true, saved.captured.isSynced)
    }

    @Test
    fun markDone_offline_keepsTheMarkWaitingForSending() = runTest {
        coEvery { reminderDao.markDone(5L, any()) } returns Unit
        coEvery { reminderDao.getReminderById(5L) } returns doneMark()
        coEvery { apiService.completeOccurrence(any(), any()) } throws IOException("Offline")

        repository.markDone(5L)

        coVerify(exactly = 0) { reminderDao.insertReminder(any()) }
    }

    @Test
    fun markDone_serverError_keepsTheMarkWaitingForSending() = runTest {
        coEvery { reminderDao.markDone(5L, any()) } returns Unit
        coEvery { reminderDao.getReminderById(5L) } returns doneMark()
        coEvery { apiService.completeOccurrence(any(), any()) } throws httpError(500)

        repository.markDone(5L)

        coVerify(exactly = 0) { reminderDao.insertReminder(any()) }
    }

    @Test
    fun markDone_conflict_dropsThePendingMark() = runTest {
        coEvery { reminderDao.markDone(5L, any()) } returns Unit
        coEvery { reminderDao.getReminderById(5L) } returns doneMark()
        coEvery { apiService.completeOccurrence(any(), any()) } throws httpError(409)
        val saved = slot<ReminderEntity>()
        coEvery { reminderDao.insertReminder(capture(saved)) } returns 5L

        repository.markDone(5L)

        // Marked as synced, so the next fetch replaces it with the backend's state
        assertEquals(true, saved.captured.isSynced)
    }

    @Test
    fun markDone_notFound_dropsThePendingMark() = runTest {
        coEvery { reminderDao.markDone(5L, any()) } returns Unit
        coEvery { reminderDao.getReminderById(5L) } returns doneMark()
        coEvery { apiService.completeOccurrence(any(), any()) } throws httpError(404)
        val saved = slot<ReminderEntity>()
        coEvery { reminderDao.insertReminder(capture(saved)) } returns 5L

        repository.markDone(5L)

        assertEquals(true, saved.captured.isSynced)
    }

    @Test
    fun markDone_rowNotOnTheBackendYet_staysLocalAndSendsNothing() = runTest {
        coEvery { reminderDao.markDone(1L, any()) } returns Unit
        coEvery { reminderDao.getReminderById(1L) } returns
            unsentCopy(1, "b1", "2025-05-12").copy(isDone = true)

        repository.markDone(1L)

        coVerify(exactly = 0) { apiService.completeOccurrence(any(), any()) }
    }

    @Test
    fun markDone_rowMissing_sendsNothing() = runTest {
        coEvery { reminderDao.markDone(99L, any()) } returns Unit
        coEvery { reminderDao.getReminderById(99L) } returns null

        repository.markDone(99L)

        coVerify(exactly = 0) { apiService.completeOccurrence(any(), any()) }
    }

    @Test
    fun deleteReminder_withoutRemoteId_deletesDirectly() = runTest {
        val entity = ReminderEntity(
            id = 3L,
            remoteId = null,
            title = "Test",
            categoryName = "OTHER",
            timeLabel = "10:00",
            date = "2025-05-10"
        )
        coEvery { reminderDao.getReminderById(3L) } returns entity
        coEvery { reminderDao.deleteReminderDirectly(3L) } returns Unit

        repository.deleteReminder(3L)

        coVerify(exactly = 1) { reminderDao.deleteReminderDirectly(3L) }
    }

    @Test
    fun deleteReminder_syncedRow_hidesTheWholeSeriesCancelsAlarmsAndSendsOneRequest() = runTest {
        val rows = listOf(seriesRow(4, "12"), seriesRow(5, "13"), seriesRow(6, "14"))
        coEvery { reminderDao.getReminderById(4L) } returns rows[0]
        coEvery { reminderDao.getByRemoteId("r1") } returns rows
        coEvery { reminderDao.markReminderForDelete("r1") } returns Unit
        coEvery { apiService.deleteReminder("r1") } returns Response.success(Unit)
        coEvery { reminderDao.deleteByRemoteId("r1") } returns Unit

        repository.deleteReminder(4L)

        coVerify(exactly = 1) { reminderDao.markReminderForDelete("r1") }
        coVerify(exactly = 1) { apiService.deleteReminder("r1") }
        coVerify(exactly = 1) { reminderDao.deleteByRemoteId("r1") }
        // Hidden at once, so the alarms of the whole series are rebuilt without it
        coVerifyOrder {
            reminderDao.markReminderForDelete("r1")
            ReminderScheduler.syncAlarms(context, any())
            apiService.deleteReminder("r1")
        }
    }

    @Test
    fun deleteReminder_offline_keepsTheSeriesHiddenForLater() = runTest {
        val rows = listOf(seriesRow(4, "12"), seriesRow(5, "13"))
        coEvery { reminderDao.getReminderById(4L) } returns rows[0]
        coEvery { reminderDao.getByRemoteId("r1") } returns rows
        coEvery { reminderDao.markReminderForDelete("r1") } returns Unit
        coEvery { apiService.deleteReminder("r1") } throws IOException("Offline")

        repository.deleteReminder(4L)

        coVerify(exactly = 1) { reminderDao.markReminderForDelete("r1") }
        coVerify(exactly = 0) { reminderDao.deleteByRemoteId(any()) }
    }

    @Test
    fun deleteReminder_serverError_keepsTheSeriesHiddenForLater() = runTest {
        val rows = listOf(seriesRow(4, "12"))
        coEvery { reminderDao.getReminderById(4L) } returns rows[0]
        coEvery { reminderDao.getByRemoteId("r1") } returns rows
        coEvery { reminderDao.markReminderForDelete("r1") } returns Unit
        coEvery { apiService.deleteReminder("r1") } returns
            Response.error(500, "".toResponseBody(null))

        repository.deleteReminder(4L)

        coVerify(exactly = 0) { reminderDao.deleteByRemoteId(any()) }
    }

    @Test
    fun deleteReminder_alreadyGoneOnTheBackend_removesTheLocalRows() = runTest {
        val rows = listOf(seriesRow(4, "12"))
        coEvery { reminderDao.getReminderById(4L) } returns rows[0]
        coEvery { reminderDao.getByRemoteId("r1") } returns rows
        coEvery { reminderDao.markReminderForDelete("r1") } returns Unit
        coEvery { apiService.deleteReminder("r1") } returns
            Response.error(404, "".toResponseBody(null))
        coEvery { reminderDao.deleteByRemoteId("r1") } returns Unit

        repository.deleteReminder(4L)

        coVerify(exactly = 1) { reminderDao.deleteByRemoteId("r1") }
    }

    @Test
    fun deleteReminder_unsentCopy_deletesTheWholeBatchLocallyWithoutTheNetwork() = runTest {
        val copies = listOf(unsentCopy(3, "b1", "2025-05-12"), unsentCopy(4, "b1", "2025-05-13"))
        coEvery { reminderDao.getReminderById(3L) } returns copies[0]
        coEvery { reminderDao.getByBatchId("b1") } returns copies
        coEvery { reminderDao.deleteByBatchId("b1") } returns Unit

        repository.deleteReminder(3L)

        coVerify(exactly = 1) { reminderDao.deleteByBatchId("b1") }
        coVerify(exactly = 0) { apiService.deleteReminder(any()) }
        coVerifyOrder {
            reminderDao.deleteByBatchId("b1")
            ReminderScheduler.syncAlarms(context, any())
        }
    }

    @Test
    fun deleteReminder_unsentCopy_doesNotTouchOtherBatches() = runTest {
        val copies = listOf(unsentCopy(3, "b1", "2025-05-12"))
        coEvery { reminderDao.getReminderById(3L) } returns copies[0]
        coEvery { reminderDao.getByBatchId("b1") } returns copies
        coEvery { reminderDao.deleteByBatchId("b1") } returns Unit

        repository.deleteReminder(3L)

        coVerify(exactly = 0) { reminderDao.deleteByBatchId("b2") }
        coVerify(exactly = 0) { reminderDao.deleteReminderDirectly(any()) }
    }

    @Test
    fun deleteReminder_rowMissing_stillClearsItAndRebuildsTheAlarms() = runTest {
        coEvery { reminderDao.getReminderById(9L) } returns null
        coEvery { reminderDao.deleteReminderDirectly(9L) } returns Unit

        repository.deleteReminder(9L)

        coVerify(exactly = 1) { reminderDao.deleteReminderDirectly(9L) }
        verify(exactly = 1) { ReminderScheduler.syncAlarms(context, any()) }
    }

    @Test
    fun syncPendingLocalChanges_pendingDeletes_oneRequestPerSeries() = runTest {
        val pending = listOf(
            seriesRow(1, "12").copy(pendingDelete = true),
            seriesRow(2, "13").copy(pendingDelete = true),
            seriesRow(3, "12").copy(remoteId = "r2", pendingDelete = true),
            unsentCopy(4, "b1", "2025-05-12").copy(pendingDelete = true)
        )
        coEvery { reminderDao.getPendingDeleteReminders() } returns pending
        coEvery { reminderDao.getUnsyncedReminders() } returns emptyList()
        coEvery { apiService.deleteReminder(any()) } returns Response.success(Unit)
        coEvery { reminderDao.deleteByRemoteId(any()) } returns Unit
        coEvery { reminderDao.deleteReminderDirectly(any()) } returns Unit

        repository.syncPendingLocalChanges()

        coVerify(exactly = 1) { apiService.deleteReminder("r1") }
        coVerify(exactly = 1) { apiService.deleteReminder("r2") }
        coVerify(exactly = 1) { reminderDao.deleteByRemoteId("r1") }
        coVerify(exactly = 1) { reminderDao.deleteByRemoteId("r2") }
        coVerify(exactly = 1) { reminderDao.deleteReminderDirectly(4L) }
    }

    @Test
    fun syncPendingLocalChanges_failedDelete_keepsTheSeriesAndTriesTheNextOne() = runTest {
        val pending = listOf(
            seriesRow(1, "12").copy(pendingDelete = true),
            seriesRow(3, "12").copy(remoteId = "r2", pendingDelete = true)
        )
        coEvery { reminderDao.getPendingDeleteReminders() } returns pending
        coEvery { reminderDao.getUnsyncedReminders() } returns emptyList()
        coEvery { apiService.deleteReminder("r1") } throws IOException("Offline")
        coEvery { apiService.deleteReminder("r2") } returns Response.success(Unit)
        coEvery { reminderDao.deleteByRemoteId(any()) } returns Unit

        repository.syncPendingLocalChanges()

        coVerify(exactly = 0) { reminderDao.deleteByRemoteId("r1") }
        coVerify(exactly = 1) { reminderDao.deleteByRemoteId("r2") }
    }

    @Test
    fun refreshAlarms_buildsThemFromEverythingInTheDatabase() = runTest {
        val rows = listOf(seriesRow(1, "12"), seriesRow(2, "13"))
        coEvery { reminderDao.getAllOnce() } returns rows

        repository.refreshAlarms()

        verify(exactly = 1) { ReminderScheduler.syncAlarms(context, rows) }
    }

    @Test
    fun refreshAlarms_failingScheduler_doesNotBreakTheCaller() = runTest {
        every { ReminderScheduler.syncAlarms(any(), any()) } throws IllegalStateException("no alarm service")

        repository.refreshAlarms()

        verify(exactly = 1) { ReminderScheduler.syncAlarms(any(), any()) }
    }

    @Test
    fun refreshAlarms_unreadableDatabase_doesNotBreakTheCaller() = runTest {
        coEvery { reminderDao.getAllOnce() } throws IllegalStateException("database closed")

        repository.refreshAlarms()

        verify(exactly = 0) { ReminderScheduler.syncAlarms(any(), any()) }
    }

    @Test
    fun fetchAndSyncRemindersForRange_rebuildsTheAlarmsAfterTheDownload() = runTest {
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns emptyList()
        coEvery { apiService.getOccurrences(any(), any(), any()) } returns emptyList()
        coEvery { reminderDao.replaceRemindersForRange(any(), any(), any()) } returns Unit

        repository.fetchAndSyncRemindersForRange(LocalDate.of(2025, 5, 12), LocalDate.of(2025, 5, 18))

        coVerifyOrder {
            reminderDao.replaceRemindersForRange(any(), any(), any())
            ReminderScheduler.syncAlarms(context, any())
        }
    }

    @Test
    fun fetchAndSyncRemindersForRange_downloadFails_leavesTheAlarmsAlone() = runTest {
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns emptyList()
        coEvery { apiService.getOccurrences(any(), any(), any()) } throws IOException("Offline")

        repository.fetchAndSyncRemindersForRange(LocalDate.of(2025, 5, 12), LocalDate.of(2025, 5, 18))

        verify(exactly = 0) { ReminderScheduler.syncAlarms(any(), any()) }
    }

    @Test
    fun fetchAndSyncRemindersForRange_zoneUnchanged_keepsTheDownloadedRows() = runTest {
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns emptyList()
        coEvery { apiService.getOccurrences(any(), any(), any()) } returns emptyList()
        coEvery { reminderDao.replaceRemindersForRange(any(), any(), any()) } returns Unit

        repository.fetchAndSyncRemindersForRange(LocalDate.of(2025, 5, 12), LocalDate.of(2025, 5, 18))

        coVerify(exactly = 0) { reminderDao.deleteAllSynced() }
        verify(exactly = 1) { session.rememberFetchZone() }
    }

    @Test
    fun fetchAndSyncRemindersForRange_zoneChanged_clearsTheRowsWorkedOutInTheOldZone() = runTest {
        every { session.zoneChangedSinceLastFetch() } returns true
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns emptyList()
        coEvery { apiService.getOccurrences(any(), any(), any()) } returns emptyList()
        coEvery { reminderDao.deleteAllSynced() } returns Unit
        coEvery { reminderDao.replaceRemindersForRange(any(), any(), any()) } returns Unit

        repository.fetchAndSyncRemindersForRange(LocalDate.of(2025, 5, 12), LocalDate.of(2025, 5, 18))

        coVerifyOrder {
            reminderDao.deleteAllSynced()
            apiService.getOccurrences(any(), any(), any())
            reminderDao.replaceRemindersForRange(any(), any(), any())
            session.rememberFetchZone()
        }
    }

    @Test
    fun fetchAndSyncRemindersForRange_downloadFails_doesNotRememberTheZone() = runTest {
        every { session.zoneChangedSinceLastFetch() } returns true
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns emptyList()
        coEvery { reminderDao.deleteAllSynced() } returns Unit
        coEvery { apiService.getOccurrences(any(), any(), any()) } throws IOException("Offline")

        repository.fetchAndSyncRemindersForRange(LocalDate.of(2025, 5, 12), LocalDate.of(2025, 5, 18))

        // Not remembered, so the next download starts from a clean slate again
        verify(exactly = 0) { session.rememberFetchZone() }
    }

    @Test
    fun fetchAndSyncRemindersForRange_noSeniorId_doesNotTouchTheZoneOrTheAlarms() = runTest {
        every { session.seniorId() } returns null
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns emptyList()

        repository.fetchAndSyncRemindersForRange(LocalDate.of(2025, 5, 12), LocalDate.of(2025, 5, 18))

        verify(exactly = 0) { session.rememberFetchZone() }
        verify(exactly = 0) { ReminderScheduler.syncAlarms(any(), any()) }
    }

    @Test
    fun fetchAndSyncRemindersForRange_doesNotBringBackASeriesWaitingForDeletion() = runTest {
        coEvery { reminderDao.getPendingDeleteReminders() } returns
            listOf(seriesRow(1, "12").copy(pendingDelete = true))
        coEvery { reminderDao.getUnsyncedReminders() } returns emptyList()
        // The delete cannot be sent right now
        coEvery { apiService.deleteReminder("r1") } throws IOException("Offline")
        coEvery { apiService.getOccurrences(any(), any(), any()) } returns listOf(
            occurrenceDto(reminderId = "r1", originalScheduledAt = "2025-05-12T06:00:00Z"),
            occurrenceDto(reminderId = "r2", originalScheduledAt = "2025-05-12T07:00:00Z")
        )
        val replaced = slot<List<ReminderEntity>>()
        coEvery { reminderDao.replaceRemindersForRange(any(), any(), capture(replaced)) } returns Unit

        repository.fetchAndSyncRemindersForRange(LocalDate.of(2025, 5, 12), LocalDate.of(2025, 5, 18))

        assertEquals(listOf("r2"), replaced.captured.map { it.remoteId })
    }

    @Test
    fun syncPendingLocalChanges_sendsPendingDeletesAndDoneMarks() = runTest {
        val pendingDelete = ReminderEntity(
            id = 1L, remoteId = "uuid-p1", title = "P", categoryName = "OTHER",
            timeLabel = "10:00", date = "2025-05-10", pendingDelete = true
        )
        coEvery { reminderDao.getPendingDeleteReminders() } returns listOf(pendingDelete)
        coEvery { apiService.deleteReminder("uuid-p1") } returns Response.success(Unit)
        coEvery { reminderDao.deleteByRemoteId("uuid-p1") } returns Unit
        coEvery { reminderDao.getUnsyncedReminders() } returns listOf(doneMark())
        coEvery { apiService.completeOccurrence(any(), any()) } returns
            occurrenceDto(status = "DONE", completedAt = "2025-05-12T06:05:00Z")
        coEvery { reminderDao.insertReminder(any()) } returns 5L

        repository.syncPendingLocalChanges()

        coVerify(exactly = 1) { apiService.deleteReminder("uuid-p1") }
        coVerify(exactly = 1) { reminderDao.deleteByRemoteId("uuid-p1") }
        coVerify(exactly = 1) {
            apiService.completeOccurrence(
                "r1",
                CompleteOccurrenceRequestDto("2025-05-12T06:00:00Z", "2025-05-12T06:05:00Z")
            )
        }
        coVerify(exactly = 0) { apiService.createReminder(any()) }
    }

    @Test
    fun syncPendingLocalChanges_sendsUnsentBatchesAndDoneMarksTogether() = runTest {
        val copies = listOf(unsentCopy(1, "b1", "2025-05-12"))
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns copies + doneMark()
        coEvery { reminderDao.getByBatchId("b1") } returns copies
        stubCreateAccepted()
        coEvery { apiService.completeOccurrence(any(), any()) } returns
            occurrenceDto(status = "DONE", completedAt = "2025-05-12T06:05:00Z")
        coEvery { reminderDao.insertReminder(any()) } returns 5L

        repository.syncPendingLocalChanges()

        coVerify(exactly = 1) { apiService.createReminder(any()) }
        coVerify(exactly = 1) { apiService.completeOccurrence("r1", any()) }
    }

    @Test
    fun syncPendingLocalChanges_unsentCopyMarkedDone_isNotSentAsAConfirmation() = runTest {
        val copy = unsentCopy(1, "b1", "2025-05-12").copy(isDone = true)
        every { session.seniorId() } returns null
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns listOf(copy)
        coEvery { reminderDao.getByBatchId("b1") } returns listOf(copy)

        repository.syncPendingLocalChanges()

        coVerify(exactly = 0) { apiService.completeOccurrence(any(), any()) }
    }

    @Test
    fun syncPendingLocalChanges_failedDoneMark_doesNotStopTheOthers() = runTest {
        val first = doneMark(id = 5L)
        val second = doneMark(id = 6L).copy(
            originalScheduledAt = "2025-05-13T06:00:00Z",
            scheduledAt = "2025-05-13T06:00:00Z",
            date = "2025-05-13"
        )
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns listOf(first, second)
        coEvery { apiService.completeOccurrence(any(), any()) } throws IOException("Offline") andThen
            occurrenceDto(status = "DONE", completedAt = "2025-05-12T06:05:00Z")
        coEvery { reminderDao.insertReminder(any()) } returns 6L

        repository.syncPendingLocalChanges()

        coVerify(exactly = 2) { apiService.completeOccurrence(any(), any()) }
        coVerify(exactly = 1) { reminderDao.insertReminder(any()) }
    }

    @Test
    fun fetchAndSyncRemindersForRange_doesNotOverwriteADoneMarkThatIsNotSentYet() = runTest {
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns listOf(doneMark())
        // Sending fails, so the mark stays pending
        coEvery { apiService.completeOccurrence(any(), any()) } throws IOException("Offline")
        coEvery { apiService.getOccurrences(any(), any(), any()) } returns listOf(
            occurrenceDto(reminderId = "r1", originalScheduledAt = "2025-05-12T06:00:00Z", status = "PENDING"),
            occurrenceDto(reminderId = "r1", originalScheduledAt = "2025-05-13T06:00:00Z", status = "PENDING")
        )
        val replaced = slot<List<ReminderEntity>>()
        coEvery { reminderDao.replaceRemindersForRange(any(), any(), capture(replaced)) } returns Unit

        repository.fetchAndSyncRemindersForRange(LocalDate.of(2025, 5, 12), LocalDate.of(2025, 5, 18))

        // Only the occurrence without a pending mark is taken from the backend
        assertEquals(listOf("2025-05-13T06:00:00Z"), replaced.captured.map { it.originalScheduledAt })
    }

    @Test
    fun fetchAndSyncRemindersForRange_unsentCopies_doNotHideTheBackendsOccurrences() = runTest {
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns emptyList()
        coEvery { apiService.getOccurrences(any(), any(), any()) } returns listOf(
            occurrenceDto(reminderId = "r1", originalScheduledAt = "2025-05-12T06:00:00Z")
        )
        val replaced = slot<List<ReminderEntity>>()
        coEvery { reminderDao.replaceRemindersForRange(any(), any(), capture(replaced)) } returns Unit

        repository.fetchAndSyncRemindersForRange(LocalDate.of(2025, 5, 12), LocalDate.of(2025, 5, 18))

        assertEquals(1, replaced.captured.size)
    }

    private fun doneCopyOfNewReminder(id: Long = 7L, date: String = "2025-05-12") = ReminderEntity(
        id = id,
        remoteId = "r1",
        title = "Leki",
        categoryName = "MEDICATION",
        timeLabel = "08:00",
        date = date,
        isDone = true,
        status = "DONE",
        completedAt = "2025-05-12T06:05:00Z",
        isSynced = false
    )

    @Test
    fun syncPendingLocalChanges_sentBatch_keepsTheDoneCopiesBeforeDroppingTheRest() = runTest {
        val copies = listOf(unsentCopy(1, "b1", "2025-05-12"))
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns copies
        coEvery { reminderDao.getByBatchId("b1") } returns copies
        stubCreateAccepted()

        repository.syncPendingLocalChanges()

        coVerifyOrder {
            reminderDao.attachDoneToRemote("b1", "r-new")
            reminderDao.deleteByBatchId("b1")
        }
    }

    @Test
    fun fetchAndSyncRemindersForRange_doneCopyOfNewReminder_getsTheOccurrenceKeyAndIsSent() = runTest {
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns listOf(doneCopyOfNewReminder())
        coEvery { apiService.getOccurrences(any(), any(), any()) } returns listOf(
            occurrenceDto(reminderId = "r1", originalScheduledAt = "2025-05-12T06:00:00Z"),
            occurrenceDto(reminderId = "r1", originalScheduledAt = "2025-05-13T06:00:00Z")
        )
        coEvery { reminderDao.insertReminder(any()) } returns 7L
        coEvery { apiService.completeOccurrence(any(), any()) } returns occurrenceDto(
            reminderId = "r1",
            originalScheduledAt = "2025-05-12T06:00:00Z",
            status = "DONE",
            completedAt = "2025-05-12T06:05:00Z"
        )
        val replaced = slot<List<ReminderEntity>>()
        coEvery { reminderDao.replaceRemindersForRange(any(), any(), capture(replaced)) } returns Unit

        repository.fetchAndSyncRemindersForRange(LocalDate.of(2025, 5, 12), LocalDate.of(2025, 5, 18))

        assertEquals(listOf("2025-05-13T06:00:00Z"), replaced.captured.map { it.originalScheduledAt })
        coVerify {
            reminderDao.insertReminder(match { it.id == 7L && it.originalScheduledAt == "2025-05-12T06:00:00Z" && !it.isSynced })
        }
        coVerify(exactly = 1) {
            apiService.completeOccurrence(
                "r1",
                CompleteOccurrenceRequestDto("2025-05-12T06:00:00Z", "2025-05-12T06:05:00Z")
            )
        }
    }

    @Test
    fun fetchAndSyncRemindersForRange_doneCopyOfNewReminderMissingOnTheBackend_isDropped() = runTest {
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns listOf(doneCopyOfNewReminder())
        coEvery { apiService.getOccurrences(any(), any(), any()) } returns emptyList()
        coEvery { reminderDao.deleteReminderDirectly(7L) } returns Unit
        coEvery { reminderDao.replaceRemindersForRange(any(), any(), any()) } returns Unit

        repository.fetchAndSyncRemindersForRange(LocalDate.of(2025, 5, 12), LocalDate.of(2025, 5, 18))

        coVerify(exactly = 1) { reminderDao.deleteReminderDirectly(7L) }
        coVerify(exactly = 0) { apiService.completeOccurrence(any(), any()) }
    }

    @Test
    fun fetchAndSyncRemindersForRange_doneCopyOfNewReminderOutsideTheRange_waits() = runTest {
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns listOf(doneCopyOfNewReminder(date = "2025-05-20"))
        coEvery { apiService.getOccurrences(any(), any(), any()) } returns emptyList()
        coEvery { reminderDao.replaceRemindersForRange(any(), any(), any()) } returns Unit

        repository.fetchAndSyncRemindersForRange(LocalDate.of(2025, 5, 12), LocalDate.of(2025, 5, 18))

        coVerify(exactly = 0) { reminderDao.deleteReminderDirectly(any()) }
        coVerify(exactly = 0) { reminderDao.insertReminder(any()) }
    }

    @Test
    fun syncPendingLocalChanges_unsentBatch_isSentOnceNotPerCopy() = runTest {
        val copies = listOf(unsentCopy(1, "b1", "2025-05-12"), unsentCopy(2, "b1", "2025-05-13"))
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns copies
        coEvery { reminderDao.getByBatchId("b1") } returns copies
        stubCreateAccepted()

        repository.syncPendingLocalChanges()

        coVerify(exactly = 1) { apiService.createReminder(any()) }
        coVerify(exactly = 1) { reminderDao.deleteByBatchId("b1") }
    }

    @Test
    fun syncPendingLocalChanges_twoBatches_areSentSeparately() = runTest {
        val first = listOf(unsentCopy(1, "b1", "2025-05-12"))
        val second = listOf(unsentCopy(2, "b2", "2025-05-12"))
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns first + second
        coEvery { reminderDao.getByBatchId("b1") } returns first
        coEvery { reminderDao.getByBatchId("b2") } returns second
        stubCreateAccepted()

        repository.syncPendingLocalChanges()

        coVerify(exactly = 2) { apiService.createReminder(any()) }
        coVerify(exactly = 1) { reminderDao.deleteByBatchId("b1") }
        coVerify(exactly = 1) { reminderDao.deleteByBatchId("b2") }
    }

    @Test
    fun syncPendingLocalChanges_failedBatch_doesNotStopTheNextOne() = runTest {
        val first = listOf(unsentCopy(1, "b1", "2025-05-12"))
        val second = listOf(unsentCopy(2, "b2", "2025-05-12"))
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns first + second
        coEvery { reminderDao.getByBatchId("b1") } returns first
        coEvery { reminderDao.getByBatchId("b2") } returns second
        coEvery { reminderDao.deleteByBatchId(any()) } returns Unit
        coEvery { apiService.createReminder(any()) } throws IOException("Offline") andThen
            ReminderResponseDto("r-new", "senior-1", "cat-1", "Aspiryna", null, "2025-05-12T08:00:00", null, true)

        repository.syncPendingLocalChanges()

        coVerify(exactly = 2) { apiService.createReminder(any()) }
        coVerify(exactly = 0) { reminderDao.deleteByBatchId("b1") }
        coVerify(exactly = 1) { reminderDao.deleteByBatchId("b2") }
    }

    @Test
    fun syncPendingLocalChanges_noSeniorId_keepsTheCopies() = runTest {
        val copies = listOf(unsentCopy(1, "b1", "2025-05-12"))
        every { session.seniorId() } returns null
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns copies
        coEvery { reminderDao.getByBatchId("b1") } returns copies

        repository.syncPendingLocalChanges()

        coVerify(exactly = 0) { apiService.createReminder(any()) }
        coVerify(exactly = 0) { reminderDao.deleteByBatchId(any()) }
    }

    @Test
    fun syncPendingLocalChanges_rowsWithoutBatchId_areNotSent() = runTest {
        val legacy = ReminderEntity(
            id = 1L, title = "Stare", categoryName = "OTHER", timeLabel = "10:00",
            date = "2025-05-10", isSynced = false, localBatchId = null
        )
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns listOf(legacy)

        repository.syncPendingLocalChanges()

        coVerify(exactly = 0) { apiService.createReminder(any()) }
    }

    @Test
    fun syncPendingLocalChanges_batchAlreadySentMeanwhile_sendsNothing() = runTest {
        val copies = listOf(unsentCopy(1, "b1", "2025-05-12"))
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns copies
        // Another call has already sent and removed it
        coEvery { reminderDao.getByBatchId("b1") } returns emptyList()

        repository.syncPendingLocalChanges()

        coVerify(exactly = 0) { apiService.createReminder(any()) }
    }

    @Test
    fun syncPendingLocalChanges_twoCallsAtOnce_sendTheBatchOnlyOnce() = runTest {
        val copies = listOf(unsentCopy(1, "b1", "2025-05-12"))
        var removed = false
        coEvery { reminderDao.getPendingDeleteReminders() } returns emptyList()
        coEvery { reminderDao.getUnsyncedReminders() } returns copies
        coEvery { reminderDao.getByBatchId("b1") } answers { if (removed) emptyList() else copies }
        coEvery { reminderDao.deleteByBatchId("b1") } answers { removed = true }
        // The request takes a while, so the second call arrives while the first is still sending
        coEvery { apiService.createReminder(any()) } coAnswers {
            delay(100)
            ReminderResponseDto("r-new", "senior-1", "cat-1", "Aspiryna", null, "2025-05-12T08:00:00", null, true)
        }

        coroutineScope {
            launch { repository.syncPendingLocalChanges() }
            launch { repository.syncPendingLocalChanges() }
        }

        coVerify(exactly = 1) { apiService.createReminder(any()) }
    }

    @Test
    fun addReminderAndSyncAtOnce_sendTheBatchOnlyOnce() = runTest {
        stubLocalCopies()
        stubBackendAcceptsReminder()
        var removed = false
        coEvery { reminderDao.getByBatchId(any()) } answers {
            if (removed) emptyList()
            else inserted.last().mapIndexed { index, entity -> entity.copy(id = index + 1L) }
        }
        coEvery { reminderDao.deleteByBatchId(any()) } answers { removed = true }
        coEvery { reminderDao.getUnsyncedReminders() } answers {
            if (removed) emptyList() else inserted.lastOrNull().orEmpty()
        }
        coEvery { apiService.createReminder(any()) } coAnswers {
            delay(100)
            ReminderResponseDto("r-new", "senior-1", "cat-1", "Aspiryna", null, "2025-05-12T08:00:00", null, true)
        }

        coroutineScope {
            launch { repository.addReminder("Aspiryna", "MEDICATION", "08:00", "2025-05-12", "FREQ=DAILY") }
            launch { repository.syncPendingLocalChanges() }
        }

        coVerify(exactly = 1) { apiService.createReminder(any()) }
    }
}
