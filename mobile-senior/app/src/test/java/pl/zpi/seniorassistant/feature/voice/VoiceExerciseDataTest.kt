package pl.zpi.seniorassistant.feature.voice

import pl.zpi.seniorassistant.data.model.VoiceRecording
import pl.zpi.seniorassistant.data.model.VoiceSession
import pl.zpi.seniorassistant.data.model.VoiceVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import pl.zpi.seniorassistant.R

class VoiceExerciseDataTest {

    private fun recording(
        id: String,
        task: String,
        params: Map<String, Any>,
        instruction: String = "Polecenie $id"
    ) = VoiceRecording(
        id = id,
        variant = VoiceVariant(
            id = "variant-$id",
            task = task,
            code = "${task}_CODE",
            instructionText = instruction,
            params = params
        )
    )

    private fun session(vararg recordings: VoiceRecording) = VoiceSession(
        id = "session-1",
        status = "CREATED",
        recordings = recordings.toList()
    )

    @Test
    fun toTaskItems_mapsSftAndPftTimeLimitFromParams() {
        val items = session(
            recording("r1", "SFT", mapOf("category" to "zwierzęta", "time_limit_s" to 45.0)),
            recording("r2", "PFT", mapOf("letter" to "k", "time_limit_s" to 30.0))
        ).toTaskItems()

        assertEquals(2, items.size)
        assertEquals(VoiceTask.SFT, items[0].task)
        assertEquals(45, items[0].durationSeconds)
        assertEquals(0, items[0].minSeconds)
        assertEquals(VoiceTask.PFT, items[1].task)
        assertEquals(30, items[1].durationSeconds)
        assertEquals(0, items[1].minSeconds)
    }

    @Test
    fun toTaskItems_usesDefaultSixtySecondsWhenTimeLimitMissing() {
        val items = session(recording("r1", "SFT", emptyMap())).toTaskItems()

        assertEquals(60, items.single().durationSeconds)
    }

    @Test
    fun toTaskItems_mapsCtdMinMaxAndImageKey() {
        val items = session(
            recording(
                "r3",
                "CTD",
                mapOf("image_key" to "ctd_picnic", "min_s" to 20.0, "max_s" to 120.0)
            )
        ).toTaskItems()

        val ctd = items.single()
        assertEquals(VoiceTask.CTD, ctd.task)
        assertEquals("ctd_picnic", ctd.imageKey)
        assertEquals(20, ctd.minSeconds)
        assertEquals(120, ctd.durationSeconds)
    }

    @Test
    fun toTaskItems_usesCtdDefaultsWhenParamsMissing() {
        val ctd = session(recording("r3", "CTD", mapOf("image_key" to "ctd_picnic"))).toTaskItems().single()

        assertEquals(15, ctd.minSeconds)
        assertEquals(180, ctd.durationSeconds)
    }

    @Test
    fun toTaskItems_keepsRecordingIdInstructionAndOrder() {
        val items = session(
            recording("r1", "SFT", mapOf("time_limit_s" to 60.0), instruction = "Pierwsze"),
            recording("r2", "PFT", mapOf("time_limit_s" to 60.0), instruction = "Drugie"),
            recording("r3", "CTD", mapOf("image_key" to "ctd_cat_rescue"), instruction = "Trzecie")
        ).toTaskItems()

        assertEquals(listOf("r1", "r2", "r3"), items.map { it.recordingId })
        assertEquals(listOf("Pierwsze", "Drugie", "Trzecie"), items.map { it.instruction })
        assertEquals(listOf(VoiceTask.SFT, VoiceTask.PFT, VoiceTask.CTD), items.map { it.task })
    }

    @Test
    fun toTaskItems_imageKeyIsNullForTasksWithoutPicture() {
        val items = session(recording("r1", "SFT", mapOf("category" to "zwierzęta"))).toTaskItems()

        assertNull(items.single().imageKey)
    }

    @Test
    fun toTaskItems_unknownTaskThrows() {
        assertThrows(IllegalArgumentException::class.java) {
            session(recording("r1", "XYZ", emptyMap())).toTaskItems()
        }
    }

    @Test
    fun toTaskItems_emptySessionGivesEmptyList() {
        assertEquals(emptyList<VoiceTaskItem>(), session().toTaskItems())
    }

    @Test
    fun voiceImageRes_mapsEveryKnownPicture() {
        assertEquals(R.drawable.ctd_cookie_theft, voiceImageRes("ctd_cookie_theft"))
        assertEquals(R.drawable.ctd_broken_window, voiceImageRes("ctd_broken_window"))
        assertEquals(R.drawable.ctd_picnic, voiceImageRes("ctd_picnic"))
        assertEquals(R.drawable.ctd_refused_umbrella, voiceImageRes("ctd_refused_umbrella"))
        assertEquals(R.drawable.ctd_cat_rescue, voiceImageRes("ctd_cat_rescue"))
    }

    @Test
    fun voiceImageRes_unknownOrNullKeyGivesNull() {
        assertNull(voiceImageRes("nieznany"))
        assertNull(voiceImageRes(null))
    }
}
