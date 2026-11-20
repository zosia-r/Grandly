package pl.zpi.seniorassistant.feature.voice

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zpi.seniorassistant.core.speech.SpeakerStatus
import pl.zpi.seniorassistant.core.speech.TextSpeaker

class VoiceExerciseSpeakerTest {

    private val textSpeaker = mockk<TextSpeaker>(relaxed = true)
    private val speaker = VoiceExerciseSpeaker(textSpeaker)

    private fun status(value: SpeakerStatus) {
        every { textSpeaker.status } returns value
    }

    @Test
    fun speakInstruction_doesNothingWhileEngineIsInitializing() {
        status(SpeakerStatus.INITIALIZING)
        var done = 0

        speaker.speakInstruction("Polecenie") { done++ }

        assertEquals(0, done)
        verify(exactly = 0) { textSpeaker.speak(any(), any(), any()) }
    }

    @Test
    fun speakInstruction_skipsStraightToDoneWhenEngineUnavailable() {
        status(SpeakerStatus.UNAVAILABLE)
        var done = 0

        speaker.speakInstruction("Polecenie") { done++ }

        assertEquals(1, done)
        verify(exactly = 0) { textSpeaker.speak(any(), any(), any()) }
    }

    @Test
    fun speakInstruction_speaksTextAndWaitsForEngineToFinish() {
        status(SpeakerStatus.READY)
        every { textSpeaker.speak(any(), any(), any()) } returns true
        var done = 0

        speaker.speakInstruction("Wymień zwierzęta") { done++ }

        assertEquals(0, done)
        verify(exactly = 1) { textSpeaker.speak("Wymień zwierzęta", "voice_instruction", any()) }
    }

    @Test
    fun speakInstruction_callsDoneWhenReadingTheTextFailsToStart() {
        status(SpeakerStatus.READY)
        every { textSpeaker.speak(any(), any(), any()) } returns false
        var done = 0

        speaker.speakInstruction("Polecenie") { done++ }

        assertEquals(1, done)
    }

    @Test
    fun speakInstruction_passesTheDoneCallbackAsFinishedCallback() {
        status(SpeakerStatus.READY)
        var finishedCallback: (() -> Unit)? = null
        every { textSpeaker.speak(any(), any(), any()) } answers {
            finishedCallback = thirdArg()
            true
        }
        var done = 0

        speaker.speakInstruction("Polecenie") { done++ }
        finishedCallback?.invoke()

        assertEquals(1, done)
    }

    @Test
    fun speakMessage_speaksOnlyWhenEngineIsReady() {
        status(SpeakerStatus.UNAVAILABLE)
        speaker.speakMessage("Błąd")
        verify(exactly = 0) { textSpeaker.speak(any(), any(), any()) }

        status(SpeakerStatus.INITIALIZING)
        speaker.speakMessage("Błąd")
        verify(exactly = 0) { textSpeaker.speak(any(), any(), any()) }

        status(SpeakerStatus.READY)
        every { textSpeaker.speak(any(), any(), any()) } returns true
        speaker.speakMessage("Błąd")
        verify(exactly = 1) { textSpeaker.speak("Błąd", "voice_message", any()) }
    }

    @Test
    fun stop_stopsTheEngine() {
        speaker.stop()

        verify(exactly = 1) { textSpeaker.stop() }
    }
}
