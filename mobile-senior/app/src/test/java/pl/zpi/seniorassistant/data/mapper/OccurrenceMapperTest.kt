package pl.zpi.seniorassistant.data.mapper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zpi.seniorassistant.data.network.CategoryDto
import pl.zpi.seniorassistant.data.network.OccurrenceDto
import java.time.ZoneId

class OccurrenceMapperTest {

    private val warsaw = ZoneId.of("Europe/Warsaw")

    private fun dto(
        id: String? = null,
        originalScheduledAt: String = "2026-11-02T07:00:00Z",
        scheduledAt: String = originalScheduledAt,
        status: String = "PENDING",
        description: String? = null,
        categoryCode: String = "MEDICATION",
        completedAt: String? = null,
        allDay: Boolean = false,
        graceMinutes: Int? = 30
    ) = OccurrenceDto(
        id = id,
        reminderId = "r1",
        originalScheduledAt = originalScheduledAt,
        scheduledAt = scheduledAt,
        status = status,
        completedAt = completedAt,
        title = "Tabletka",
        description = description,
        category = CategoryDto(
            id = "c1",
            code = categoryCode,
            requiresConfirmation = true,
            graceMinutes = graceMinutes,
            notifyCaregiverOnMiss = true,
            allDay = allDay,
            showInCalendar = false,
            notifyMinutesBefore = emptyList()
        )
    )

    @Test
    fun toEntity_copiesBackendFields() {
        val entity = dto(id = "o1", description = "Po jedzeniu", status = "MISSED").toEntity(warsaw)

        assertEquals(0L, entity.id)
        assertEquals("r1", entity.remoteId)
        assertEquals("2026-11-02T07:00:00Z", entity.originalScheduledAt)
        assertEquals("2026-11-02T07:00:00Z", entity.scheduledAt)
        assertEquals("MISSED", entity.status)
        assertEquals("Tabletka", entity.title)
        assertEquals("Po jedzeniu", entity.description)
        assertEquals("MEDICATION", entity.categoryName)
        assertNull(entity.rule)
        assertNull(entity.localBatchId)
        assertTrue(entity.isSynced)
        assertFalse(entity.pendingDelete)
    }

    @Test
    fun toEntity_copiesCompletedAt() {
        val entity = dto(status = "DONE", completedAt = "2026-11-02T08:31:12Z").toEntity(warsaw)

        assertEquals("2026-11-02T08:31:12Z", entity.completedAt)
    }

    @Test
    fun toEntity_notCompleted_hasNoCompletedAt() {
        assertNull(dto().toEntity(warsaw).completedAt)
    }

    @Test
    fun toEntity_copiesTheGraceMinutesOfTheCategory() {
        assertEquals(30, dto(graceMinutes = 30).toEntity(warsaw).graceMinutes)
        assertEquals(60, dto(graceMinutes = 60).toEntity(warsaw).graceMinutes)
    }

    @Test
    fun toEntity_categoryWithoutALimit_hasNoGraceMinutes() {
        assertNull(dto(categoryCode = "OTHER", graceMinutes = null).toEntity(warsaw).graceMinutes)
    }

    @Test
    fun toEntity_allDayCategory_isMarkedAllDay() {
        assertTrue(dto(categoryCode = "BIRTHDAY", allDay = true).toEntity(warsaw).allDay)
    }

    @Test
    fun toEntity_ordinaryCategory_isNotAllDay() {
        assertFalse(dto().toEntity(warsaw).allDay)
    }

    @Test
    fun toEntity_categoryCodeBecomesCategoryName() {
        assertEquals("DOCTOR", dto(categoryCode = "DOCTOR").toEntity(warsaw).categoryName)
    }

    @Test
    fun toEntity_winterTime_addsOneHour() {
        val entity = dto(scheduledAt = "2026-11-02T07:00:00Z").toEntity(warsaw)

        assertEquals("08:00", entity.timeLabel)
        assertEquals("2026-11-02", entity.date)
    }

    @Test
    fun toEntity_summerTime_addsTwoHours() {
        val entity = dto(scheduledAt = "2026-07-01T06:00:00Z").toEntity(warsaw)

        assertEquals("08:00", entity.timeLabel)
        assertEquals("2026-07-01", entity.date)
    }

    @Test
    fun toEntity_lateEveningUtc_isTheNextDayInTheSeniorsZone() {
        val entity = dto(scheduledAt = "2026-11-02T23:30:00Z").toEntity(warsaw)

        assertEquals("00:30", entity.timeLabel)
        assertEquals("2026-11-03", entity.date)
    }

    @Test
    fun toEntity_zoneWestOfUtc_isThePreviousDay() {
        val entity = dto(scheduledAt = "2026-11-02T01:30:00Z")
            .toEntity(ZoneId.of("America/New_York"))

        assertEquals("20:30", entity.timeLabel)
        assertEquals("2026-11-01", entity.date)
    }

    @Test
    fun toEntity_timeWithOffset_isConvertedToTheSeniorsZone() {
        val entity = dto(scheduledAt = "2026-11-02T09:30:00+01:00").toEntity(warsaw)

        assertEquals("09:30", entity.timeLabel)
        assertEquals("2026-11-02", entity.date)
    }

    @Test
    fun toEntity_timeLabelKeepsLeadingZeros() {
        assertEquals("08:05", dto(scheduledAt = "2026-11-02T07:05:00Z").toEntity(warsaw).timeLabel)
    }

    @Test
    fun toEntity_movedOccurrence_usesScheduledAtForDisplayAndKeepsOriginalAsKey() {
        val entity = dto(
            originalScheduledAt = "2026-11-02T07:00:00Z",
            scheduledAt = "2026-11-02T09:30:00+01:00"
        ).toEntity(warsaw)

        assertEquals("09:30", entity.timeLabel)
        assertEquals("2026-11-02T07:00:00Z", entity.originalScheduledAt)
        assertEquals("2026-11-02T09:30:00+01:00", entity.scheduledAt)
    }

    @Test
    fun toEntity_doneStatus_isDone() {
        assertTrue(dto(status = "DONE").toEntity(warsaw).isDone)
    }

    @Test
    fun toEntity_otherStatuses_areNotDone() {
        listOf("PENDING", "MISSED", "SKIPPED", "CANCELLED").forEach { status ->
            assertFalse(status, dto(status = status).toEntity(warsaw).isDone)
        }
    }
}
