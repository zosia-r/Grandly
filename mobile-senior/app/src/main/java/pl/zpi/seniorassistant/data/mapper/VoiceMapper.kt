package pl.zpi.seniorassistant.data.mapper

import pl.zpi.seniorassistant.data.model.VoiceAvailability
import pl.zpi.seniorassistant.data.model.VoiceRecording
import pl.zpi.seniorassistant.data.model.VoiceSession
import pl.zpi.seniorassistant.data.model.VoiceVariant
import pl.zpi.seniorassistant.data.network.VoiceAvailabilityDto
import pl.zpi.seniorassistant.data.network.VoiceRecordingDto
import pl.zpi.seniorassistant.data.network.VoiceSessionDto
import pl.zpi.seniorassistant.data.network.VoiceVariantDto

fun VoiceSessionDto.toModel(): VoiceSession = VoiceSession(
    id = id,
    status = status,
    recordings = recordings.map { it.toModel() }
)

fun VoiceRecordingDto.toModel(): VoiceRecording = VoiceRecording(
    id = id,
    variant = variant.toModel()
)

fun VoiceVariantDto.toModel(): VoiceVariant = VoiceVariant(
    id = id,
    task = task,
    code = code,
    instructionText = instructionText,
    params = params
)

fun VoiceAvailabilityDto.toModel(): VoiceAvailability = VoiceAvailability(
    available = available,
    reason = reason,
    nextWindowStart = nextWindowStart,
    openSessionId = openSessionId
)
