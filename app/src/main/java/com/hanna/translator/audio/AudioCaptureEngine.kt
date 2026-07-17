package com.hanna.translator.audio

import android.Manifest
import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.annotation.RequiresPermission
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.log10
import kotlin.math.sqrt

class AudioCaptureEngine(
    private val listener: Listener
) {
    interface Listener {
        fun onAudioChunk(data: ByteArray, bytesRead: Int, voiceLevel: Float)
        fun onError(error: Throwable)
    }

    private val isRunning = AtomicBoolean(false)
    private var audioRecord: AudioRecord? = null
    private var workerThread: Thread? = null

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    fun start() {
        if (!isRunning.compareAndSet(false, true)) return

        try {
            audioRecord = createAudioRecord()
            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                throw IllegalStateException("AudioRecord is not initialized")
            }

            audioRecord?.startRecording()
            workerThread = Thread(::readAudioLoop, "AudioCaptureThread").apply {
                start()
            }
        } catch (error: Throwable) {
            isRunning.set(false)
            releaseAudioRecord()
            listener.onError(error)
        }
    }

    fun stop() {
        if (!isRunning.compareAndSet(true, false)) return

        workerThread?.interrupt()
        workerThread = null
        releaseAudioRecord()
    }

    @SuppressLint("MissingPermission")
    private fun createAudioRecord(): AudioRecord {
        val minBufferSize = AudioRecord.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )

        if (minBufferSize == AudioRecord.ERROR || minBufferSize == AudioRecord.ERROR_BAD_VALUE) {
            throw IllegalStateException("Unsupported audio format")
        }

        val bufferSize = maxOf(minBufferSize, CHUNK_SIZE_BYTES * 4)

        return AudioRecord.Builder()
            .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE_HZ)
                    .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufferSize)
            .build()
    }

    private fun readAudioLoop() {
        val buffer = ByteArray(CHUNK_SIZE_BYTES)
        val recorder = audioRecord ?: return

        while (isRunning.get()) {
            val bytesRead = recorder.read(buffer, 0, buffer.size, AudioRecord.READ_BLOCKING)

            if (bytesRead > 0) {
                listener.onAudioChunk(
                    data = buffer.copyOf(bytesRead),
                    bytesRead = bytesRead,
                    voiceLevel = calculateVoiceLevel(buffer, bytesRead)
                )
            } else if (bytesRead < 0) {
                listener.onError(IllegalStateException("AudioRecord read error: $bytesRead"))
                stop()
            }
        }
    }

    private fun releaseAudioRecord() {
        val recorder = audioRecord ?: return

        try {
            if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                recorder.stop()
            }
        } catch (_: IllegalStateException) {
            // The recorder can already be stopped by the system while the service is shutting down.
        } finally {
            recorder.release()
            audioRecord = null
        }
    }

    private fun calculateVoiceLevel(buffer: ByteArray, bytesRead: Int): Float {
        var sum = 0.0
        var samples = 0
        var index = 0

        while (index + 1 < bytesRead) {
            val low = buffer[index].toInt() and 0xFF
            val high = buffer[index + 1].toInt()
            val sample = (high shl 8) or low
            sum += sample * sample.toDouble()
            samples++
            index += 2
        }

        if (samples == 0) return 0f

        val rms = (sqrt(sum / samples) / Short.MAX_VALUE).coerceIn(0.0, 1.0)
        if (rms <= 0.00001) return 0f

        val dbFs = 20.0 * log10(rms)
        val normalized = ((dbFs - MIN_DBFS) / (MAX_SPEECH_DBFS - MIN_DBFS)).coerceIn(0.0, 1.0)
        return normalized.toFloat()
    }

    companion object {
        const val SAMPLE_RATE_HZ = 16_000
        const val CHUNK_DURATION_MS = 100
        const val BYTES_PER_SAMPLE = 2
        const val CHUNK_SIZE_BYTES = SAMPLE_RATE_HZ * CHUNK_DURATION_MS / 1000 * BYTES_PER_SAMPLE
        private const val MIN_DBFS = -60.0
        private const val MAX_SPEECH_DBFS = -18.0
    }
}
