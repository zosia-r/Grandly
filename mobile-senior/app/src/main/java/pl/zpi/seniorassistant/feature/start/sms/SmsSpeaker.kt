package pl.zpi.seniorassistant.feature.start.sms

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import pl.zpi.seniorassistant.core.speech.SpeakerStatus
import pl.zpi.seniorassistant.core.speech.TextSpeaker
import pl.zpi.seniorassistant.core.speech.rememberTextSpeaker
import pl.zpi.seniorassistant.data.model.SmsMessage

@Stable
class SmsSpeaker(private val textSpeaker: TextSpeaker) {
    var speakingId by mutableStateOf<Long?>(null)
        private set

    fun toggle(message: SmsMessage, onUnavailable: () -> Unit) {
        if (textSpeaker.status != SpeakerStatus.READY) {
            onUnavailable()
            return
        }
        if (speakingId == message.id) {
            textSpeaker.stop()
            speakingId = null
            return
        }
        speakingId = message.id
        val started = textSpeaker.speak(
            text = message.body,
            utteranceId = message.id.toString(),
            onFinished = { if (speakingId == message.id) speakingId = null }
        )
        if (!started) speakingId = null
    }
}

@Composable
fun rememberSmsSpeaker(): SmsSpeaker {
    val textSpeaker = rememberTextSpeaker()
    return remember(textSpeaker) { SmsSpeaker(textSpeaker) }
}
