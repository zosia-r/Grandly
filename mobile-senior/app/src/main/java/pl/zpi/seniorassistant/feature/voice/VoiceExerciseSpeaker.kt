package pl.zpi.seniorassistant.feature.voice

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import pl.zpi.seniorassistant.core.speech.SpeakerStatus
import pl.zpi.seniorassistant.core.speech.TextSpeaker
import pl.zpi.seniorassistant.core.speech.rememberTextSpeaker

class VoiceExerciseSpeaker(private val textSpeaker: TextSpeaker) {

    val status get() = textSpeaker.status

    fun speakInstruction(text: String, onDone: () -> Unit) {
        if (status == SpeakerStatus.INITIALIZING) return
        else if (status == SpeakerStatus.UNAVAILABLE) onDone()
        else {
            val isSpeaking = textSpeaker.speak(
                utteranceId = "voice_instruction",
                onFinished = onDone,
                text = text
            )
            if (!isSpeaking) onDone()
        }
    }

    fun speakMessage(text: String) {
        if (status != SpeakerStatus.READY) return
        textSpeaker.speak(text = text, utteranceId = "voice_message")
    }

    fun stop() {
        textSpeaker.stop()
    }

}

@Composable
fun rememberVoiceExerciseSpeaker(): VoiceExerciseSpeaker {
    val textSpeaker = rememberTextSpeaker()
    return remember(textSpeaker) { VoiceExerciseSpeaker(textSpeaker) }
}
