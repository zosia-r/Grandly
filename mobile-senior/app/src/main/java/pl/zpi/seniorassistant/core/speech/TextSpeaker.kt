package pl.zpi.seniorassistant.core.speech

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
import java.util.Locale

private const val SPEECH_RATE = 0.9f

enum class SpeakerStatus { INITIALIZING, READY, UNAVAILABLE }

@Stable
class TextSpeaker {
    var status by mutableStateOf(SpeakerStatus.INITIALIZING)
        private set

    private var engine: TextToSpeech? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val onFinishedCallbacks = mutableMapOf<String, () -> Unit>()

    private val progressListener = object : UtteranceProgressListener() {
        private fun finish(utteranceId: String?) {
            mainHandler.post {
                onFinishedCallbacks.remove(utteranceId)?.invoke()
            }
        }

        override fun onStart(utteranceId: String?) {}

        override fun onDone(utteranceId: String?) = finish(utteranceId)

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) = finish(utteranceId)

        override fun onStop(utteranceId: String?, interrupted: Boolean) = finish(utteranceId)
    }

    internal fun attach(context: Context) {
        status = SpeakerStatus.INITIALIZING
        var created: TextToSpeech? = null
        created = TextToSpeech(context) { initStatus ->
            val result = if (initStatus == TextToSpeech.SUCCESS) {
                created?.setLanguage(Locale.getDefault())
            } else {
                null
            }
            status = if (result != null &&
                result != TextToSpeech.LANG_MISSING_DATA &&
                result != TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                created?.setSpeechRate(SPEECH_RATE)
                created?.setOnUtteranceProgressListener(progressListener)
                SpeakerStatus.READY
            } else {
                SpeakerStatus.UNAVAILABLE
            }
        }
        engine = created
    }

    internal fun release() {
        engine?.stop()
        engine?.shutdown()
        engine = null
        onFinishedCallbacks.clear()
        status = SpeakerStatus.UNAVAILABLE
    }

    fun speak(text: String, utteranceId: String, onFinished: () -> Unit = {}): Boolean {
        val tts = engine
        if (status != SpeakerStatus.READY || tts == null) return false
        onFinishedCallbacks[utteranceId] = onFinished
        val result = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result == TextToSpeech.ERROR) {
            onFinishedCallbacks.remove(utteranceId)
            return false
        }
        return true
    }

    fun stop() {
        engine?.stop()
    }
}

@Composable
fun rememberTextSpeaker(): TextSpeaker {
    val context = LocalContext.current
    val speaker = remember { TextSpeaker() }
    DisposableEffect(context) {
        speaker.attach(context)
        onDispose { speaker.release() }
    }
    return speaker
}
