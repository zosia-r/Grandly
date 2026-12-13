package pl.zpi.seniorassistant.data.audio

import pl.zpi.seniorassistant.data.model.QualityIssue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class RecordingQualityCheckerTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val checker = RecordingQualityChecker()

    private val sampleRate = 16_000
    private val windowSamples = 480

    private fun wav(samples: ShortArray): File {
        val buffer = ByteBuffer.allocate(44 + samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put(ByteArray(44))
        samples.forEach { buffer.putShort(it) }
        return folder.newFile().also { it.writeBytes(buffer.array()) }
    }

    private fun constant(amplitude: Int, seconds: Int): ShortArray =
        ShortArray(sampleRate * seconds) { amplitude.toShort() }

    private fun loudThenSilent(loudWindows: Int, totalWindows: Int, amplitude: Int): ShortArray =
        ShortArray(totalWindows * windowSamples) { index ->
            if (index / windowSamples < loudWindows) amplitude.toShort() else 0
        }

    @Test
    fun recordingShorterThanThreeSeconds_isTooShort() {
        val file = wav(constant(amplitude = 8000, seconds = 1))

        assertEquals(QualityIssue.TOO_SHORT, checker.check(file, durationSeconds = 2.9))
    }

    @Test
    fun recordingOfExactlyThreeSeconds_isNotTooShort() {
        val file = wav(constant(amplitude = 8000, seconds = 3))

        assertNull(checker.check(file, durationSeconds = 3.0))
    }

    @Test
    fun fileWithOnlyHeader_isSilence() {
        val file = folder.newFile().also { it.writeBytes(ByteArray(44)) }

        assertEquals(QualityIssue.SILENCE, checker.check(file, durationSeconds = 10.0))
    }

    @Test
    fun allZeroSamples_isSilence() {
        val file = wav(constant(amplitude = 0, seconds = 5))

        assertEquals(QualityIssue.SILENCE, checker.check(file, durationSeconds = 5.0))
    }

    @Test
    fun veryQuietNoise_isSilence() {
        val file = wav(constant(amplitude = 300, seconds = 5))

        assertEquals(QualityIssue.SILENCE, checker.check(file, durationSeconds = 5.0))
    }

    @Test
    fun audibleButWeakSpeech_isTooQuiet() {
        val file = wav(constant(amplitude = 700, seconds = 5))

        assertEquals(QualityIssue.TOO_QUIET, checker.check(file, durationSeconds = 5.0))
    }

    @Test
    fun loudContinuousSpeech_isAccepted() {
        val file = wav(constant(amplitude = 8000, seconds = 5))

        assertNull(checker.check(file, durationSeconds = 5.0))
    }

    @Test
    fun speechInTenPercentOfWindows_isAccepted() {
        val file = wav(loudThenSilent(loudWindows = 20, totalWindows = 200, amplitude = 8000))

        assertNull(checker.check(file, durationSeconds = 6.0))
    }

    @Test
    fun speechInLessThanFivePercentOfWindows_isSilence() {
        val file = wav(loudThenSilent(loudWindows = 4, totalWindows = 200, amplitude = 8000))

        assertEquals(QualityIssue.SILENCE, checker.check(file, durationSeconds = 6.0))
    }

    @Test
    fun negativeSamplesCountAsLoudAsPositiveOnes() {
        val file = wav(constant(amplitude = -8000, seconds = 5))

        assertNull(checker.check(file, durationSeconds = 5.0))
    }

    @Test
    fun lengthIsCheckedBeforeContent() {
        val file = wav(constant(amplitude = 0, seconds = 1))

        assertEquals(QualityIssue.TOO_SHORT, checker.check(file, durationSeconds = 1.0))
    }
}
