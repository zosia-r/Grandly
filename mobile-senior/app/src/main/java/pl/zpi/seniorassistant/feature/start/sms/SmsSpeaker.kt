package pl.zpi.seniorassistant.feature.start.sms

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.core.speech.SpeakerStatus
import pl.zpi.seniorassistant.core.speech.TextSpeaker
import pl.zpi.seniorassistant.core.speech.rememberTextSpeaker
import pl.zpi.seniorassistant.data.model.SmsMessage

@Stable
class SmsSpeaker(
    private val textSpeaker: TextSpeaker,
    private val photoLabel: String
) {
    var speakingId by mutableStateOf<String?>(null)
        private set

    fun toggle(message: SmsMessage, onUnavailable: () -> Unit) {
        if (textSpeaker.status != SpeakerStatus.READY) {
            onUnavailable()
            return
        }
        if (speakingId == message.key) {
            textSpeaker.stop()
            speakingId = null
            return
        }
        val text = spokenText(message)
        if (text.isBlank()) return
        speakingId = message.key
        val started = textSpeaker.speak(
            text = text,
            utteranceId = message.key,
            onFinished = { if (speakingId == message.key) speakingId = null }
        )
        if (!started) speakingId = null
    }

    private fun spokenText(message: SmsMessage): String = listOfNotNull(
        photoLabel.takeIf { message.attachments.isNotEmpty() },
        message.body.takeIf { it.isNotBlank() }
    ).joinToString(". ")
}

@Composable
fun rememberSmsSpeaker(): SmsSpeaker {
    val textSpeaker = rememberTextSpeaker()
    val photoLabel = stringResource(R.string.mms_photo_spoken)
    return remember(textSpeaker, photoLabel) { SmsSpeaker(textSpeaker, photoLabel) }
}
