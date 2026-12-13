package pl.zpi.seniorassistant.feature.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import javax.inject.Inject

const val VOICE_DIR_NAME = "voice"
private const val SAMPLE_RATE = 16_000
private const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
private const val CHANNELS_NUMBER = 1
private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
private const val WAV_HEADER_SIZE = 44
private const val BITS_PER_SAMPLE = 16
private const val BYTES_PER_SECOND = SAMPLE_RATE * CHANNELS_NUMBER * BITS_PER_SAMPLE / 8


class WavRecorder @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var audioRecord: AudioRecord? = null
    private var recordingJob: Job? = null
    private var currentFile: File? = null

    @SuppressLint("MissingPermission")
    fun start(scope: CoroutineScope): File {
        val dir = File(context.filesDir, VOICE_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, "${UUID.randomUUID()}.wav")
        currentFile = file
        val bufferSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL, ENCODING) * 2

        val record = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            SAMPLE_RATE,
            CHANNEL,
            ENCODING,
            bufferSize
        )
        audioRecord = record
        record.startRecording()

        recordingJob = scope.launch(Dispatchers.IO) {
            FileOutputStream(file).use { out ->
                out.write(ByteArray(WAV_HEADER_SIZE))
                val buffer = ByteArray(bufferSize)
                while (isActive) {
                    val read = record.read(buffer, 0, bufferSize)
                    if (read > 0) out.write(buffer, 0, read)
                }
            }
        }
        return file
    }

    suspend fun stop(): File? {
        recordingJob?.cancelAndJoin()
        audioRecord?.stop()
        audioRecord?.release()
        audioRecord = null

        val file = currentFile ?: return null
        val dataSize = (file.length() - WAV_HEADER_SIZE).toInt()

        withContext(Dispatchers.IO) {
            writeWavHeader(file, dataSize)
        }
        currentFile = null
        recordingJob = null
        return file
    }

    private fun writeWavHeader(file: File, dataSize: Int) {
        val bytesPerSample = BITS_PER_SAMPLE / 8
        val blockAlign = CHANNELS_NUMBER * bytesPerSample

        val header = ByteBuffer.allocate(WAV_HEADER_SIZE).order(
            ByteOrder.LITTLE_ENDIAN
        ).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1.toShort())
            putShort(CHANNELS_NUMBER.toShort())
            putInt(SAMPLE_RATE)
            putInt(BYTES_PER_SECOND)
            putShort(blockAlign.toShort())
            putShort(BITS_PER_SAMPLE.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.write(header.array())
        }
    }

    fun durationSeconds(file: File): Double {
        val dataSize = (file.length() - WAV_HEADER_SIZE).toInt()
        return dataSize.toDouble() / BYTES_PER_SECOND

    }

    fun release() {
        recordingJob?.cancel()
        audioRecord?.stop()
        audioRecord?.release()
        currentFile?.delete()
        recordingJob = null
        audioRecord = null
        currentFile = null
    }
}
