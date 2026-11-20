package pl.zpi.seniorassistant.feature.voice

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import kotlin.math.sqrt

private const val WAV_HEADER_SIZE = 44
private const val MIN_DURATION_SECONDS = 3.0
private const val WINDOW_SAMPLES = 480
private const val SPEECH_RMS = 500.0
private const val MIN_SPEECH_RATIO = 0.05
private const val LOUDEST_WINDOWS_RATIO = 0.10
private const val MIN_PEAK_RMS = 1000.0

enum class QualityIssue { TOO_SHORT, SILENCE, TOO_QUIET }

class RecordingQualityChecker @Inject constructor() {

    fun check(file: File, durationSeconds: Double): QualityIssue? {
        if (durationSeconds < MIN_DURATION_SECONDS) return QualityIssue.TOO_SHORT

        val bytes = file.readBytes()
        if (bytes.size <= WAV_HEADER_SIZE) return QualityIssue.SILENCE

        val samples = ByteBuffer.wrap(bytes, WAV_HEADER_SIZE, bytes.size - WAV_HEADER_SIZE)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer()
        val total = samples.remaining()

        val windowRms = mutableListOf<Double>()
        for (start in 0 until total step WINDOW_SAMPLES) {
            val end = minOf(start + WINDOW_SAMPLES, total)
            var sumOfSquares = 0.0
            for (i in start until end) {
                val sample = samples.get(i).toDouble()
                sumOfSquares += sample * sample
            }
            windowRms.add(sqrt(sumOfSquares / (end - start)))
        }

        val speechRatio = windowRms.count { it > SPEECH_RMS }.toDouble() / windowRms.size
        if (speechRatio < MIN_SPEECH_RATIO) return QualityIssue.SILENCE

        val loudestCount = (windowRms.size * LOUDEST_WINDOWS_RATIO).toInt().coerceAtLeast(1)
        val peakRms = windowRms.sortedDescending().take(loudestCount).average()
        if (peakRms < MIN_PEAK_RMS) return QualityIssue.TOO_QUIET

        return null
    }
}
