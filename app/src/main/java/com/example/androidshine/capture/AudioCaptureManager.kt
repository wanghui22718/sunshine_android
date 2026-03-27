package com.example.androidshine.capture

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.example.androidshine.encoder.AudioEncoderPipeline
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Captures system audio using AudioRecord with REMOTE_SUBMIX source.
 * REMOTE_SUBMIX captures all app audio output (requires CAPTURE_AUDIO_OUTPUT permission,
 * which needs root or system signature to grant).
 */
class AudioCaptureManager(private val encoder: AudioEncoderPipeline) {

    companion object {
        private const val TAG = "AudioCaptureManager"
        private const val SAMPLE_RATE = 48000
        private const val CHANNELS = AudioFormat.CHANNEL_IN_STEREO
        private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
    }

    private var audioRecord: AudioRecord? = null
    private var captureJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO)

    fun start() {
        val minBufSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNELS, ENCODING)
        val bufSize = maxOf(minBufSize, 4096)

        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.REMOTE_SUBMIX,
            SAMPLE_RATE, CHANNELS, ENCODING, bufSize
        )

        if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "AudioRecord init failed, falling back to MIC")
            audioRecord?.release()
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE, CHANNELS, ENCODING, bufSize
            )
        }

        audioRecord?.startRecording()
        captureJob = scope.launch { captureLoop(bufSize) }
        Log.i(TAG, "Audio capture started")
    }

    fun stop() {
        captureJob?.cancel()
        audioRecord?.stop()
        audioRecord?.release()
        audioRecord = null
    }

    private suspend fun captureLoop(bufSize: Int) {
        val buffer = ShortArray(bufSize / 2)
        while (captureJob?.isActive == true) {
            val read = audioRecord?.read(buffer, 0, buffer.size) ?: break
            if (read > 0) {
                encoder.feedPcm(buffer.copyOf(read))
            }
        }
    }
}
