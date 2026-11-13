package pl.zpi.seniorassistant.feature.start.sms

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import pl.zpi.seniorassistant.data.model.SmsMessage
import java.util.Locale

private const val SPEECH_RATE = 0.9f

@Stable
class SmsSpeaker {
    var speakingId by mutableStateOf<Long?>(null)
        private set

    private var available by mutableStateOf(false)
    private var engine: TextToSpeech? = null

    private val progressListener = object : UtteranceProgressListener() {
        private fun clear(utteranceId: String?) {
            Handler(Looper.getMainLooper()).post {
                if (speakingId?.toString() == utteranceId) speakingId = null
            }
        }

        override fun onStart(utteranceId: String?) {}

        override fun onDone(utteranceId: String?) = clear(utteranceId)

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) = clear(utteranceId)

        override fun onStop(utteranceId: String?, interrupted: Boolean) = clear(utteranceId)
    }

    internal fun attach(context: Context) {
        var created: TextToSpeech? = null
        created = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = created?.setLanguage(Locale.getDefault())
                if (result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED) {
                    created?.setSpeechRate(SPEECH_RATE)
                    created?.setOnUtteranceProgressListener(progressListener)
                    available = true
                }
            }
        }
        engine = created
    }

    internal fun release() {
        engine?.stop()
        engine?.shutdown()
        engine = null
        available = false
        speakingId = null
    }

    fun toggle(message: SmsMessage, onUnavailable: () -> Unit) {
        val tts = engine
        if (!available || tts == null) {
            onUnavailable()
        } else if (speakingId == message.id) {
            tts.stop()
            speakingId = null
        } else {
            speakingId = message.id
            val result = tts.speak(message.body, TextToSpeech.QUEUE_FLUSH, null, message.id.toString())
            if (result == TextToSpeech.ERROR) speakingId = null
        }
    }
}

@Composable
fun rememberSmsSpeaker(): SmsSpeaker {
    val context = LocalContext.current
    val speaker = remember { SmsSpeaker() }
    DisposableEffect(context) {
        speaker.attach(context)
        onDispose { speaker.release() }
    }
    return speaker
}
