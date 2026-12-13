package pl.zpi.seniorassistant.data.mapper

import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zpi.seniorassistant.data.database.ReminderEntity
import pl.zpi.seniorassistant.data.model.Reminder
import pl.zpi.seniorassistant.data.model.VoiceAvailability
import pl.zpi.seniorassistant.data.model.VoiceRecording
import pl.zpi.seniorassistant.data.model.VoiceSession
import pl.zpi.seniorassistant.data.model.VoiceVariant
import pl.zpi.seniorassistant.data.network.VoiceAvailabilityDto
import pl.zpi.seniorassistant.data.network.VoiceRecordingDto
import pl.zpi.seniorassistant.data.network.VoiceSessionDto
import pl.zpi.seniorassistant.data.network.VoiceVariantDto

class ModelMappersTest {

    @Test
    fun reminderEntity_toModel_keepsTheDataAndDropsSyncState() {
        val entity = ReminderEntity(
            id = 7L,
            remoteId = "r7",
            originalScheduledAt = "2025-05-12T06:00:00Z",
            scheduledAt = "2025-05-12T06:30:00Z",
            status = "DONE",
            description = "opis",
            title = "Leki",
            categoryName = "MEDICATION",
            timeLabel = "08:30",
            date = "2025-05-12",
            rule = "FREQ=DAILY",
            isDone = true,
            isSynced = true,
            pendingDelete = true,
            localBatchId = "b1",
            completedAt = "2025-05-12T06:35:00Z",
            allDay = false,
            graceMinutes = 30
        )

        assertEquals(
            Reminder(
                id = 7L,
                remoteId = "r7",
                originalScheduledAt = "2025-05-12T06:00:00Z",
                scheduledAt = "2025-05-12T06:30:00Z",
                status = "DONE",
                description = "opis",
                title = "Leki",
                categoryName = "MEDICATION",
                timeLabel = "08:30",
                date = "2025-05-12",
                rule = "FREQ=DAILY",
                isDone = true,
                completedAt = "2025-05-12T06:35:00Z",
                allDay = false,
                graceMinutes = 30
            ),
            entity.toModel()
        )
    }

    @Test
    fun voiceSessionDto_toModel_mapsRecordingsAndVariants() {
        val params = mapOf<String, Any>("time_limit_s" to 60.0)
        val dto = VoiceSessionDto(
            id = "s1",
            status = "CREATED",
            recordings = listOf(VoiceRecordingDto("r1", VoiceVariantDto("v1", "SFT", "SFT_1", "Powiedz", params)))
        )

        assertEquals(
            VoiceSession("s1", "CREATED", listOf(VoiceRecording("r1", VoiceVariant("v1", "SFT", "SFT_1", "Powiedz", params)))),
            dto.toModel()
        )
    }

    @Test
    fun voiceAvailabilityDto_toModel_keepsAllFields() {
        assertEquals(
            VoiceAvailability(false, "WINDOW_CLOSED", "2026-11-21T10:00:00+01:00", "s9"),
            VoiceAvailabilityDto(false, "WINDOW_CLOSED", "2026-11-21T10:00:00+01:00", "s9").toModel()
        )
    }
}
