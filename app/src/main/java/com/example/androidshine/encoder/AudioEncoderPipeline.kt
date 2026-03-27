package com.example.androidshine.encoder

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Encodes PCM audio to Opus via JNI.
 * Delivers encoded Opus frames via [onEncodedFrame].
 */
class AudioEncoderPipeline(private val config: EncoderConfig) {

    companion object {
        private const val TAG = "AudioEncoderPipeline"
        // Opus frame size: 10ms at 48kHz = 480 samples per channel
        const val OPUS_FRAME_SAMPLES = 480
    }

    var onEncodedFrame: ((ByteArray) -> Unit)? = null

    private var encoderHandle: Long = 0
    private var encodeJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO)

    // PCM queue fed by AudioCaptureManager
    private val pcmQueue = java.util.concurrent.LinkedBlockingQueue<ShortArray>(64)

    fun configure() {
        encoderHandle = nativeCreateEncoder(config.audioSampleRate, config.audioChannels, config.audioBitrateBps)
        if (encoderHandle == 0L) {
            Log.e(TAG, "Failed to create Opus encoder")
        }
    }

    fun start() {
        encodeJob = scope.launch { encodeLoop() }
    }

    fun feedPcm(samples: ShortArray) {
        pcmQueue.offer(samples)
    }

    fun stop() {
        encodeJob?.cancel()
        if (encoderHandle != 0L) {
            nativeDestroyEncoder(encoderHandle)
            encoderHandle = 0
        }
    }

    private suspend fun encodeLoop() {
        val frameSize = OPUS_FRAME_SAMPLES * config.audioChannels
        val buffer = ShortArray(frameSize)
        var bufferPos = 0

        while (encodeJob?.isActive == true) {
            val chunk = pcmQueue.poll(100, java.util.concurrent.TimeUnit.MILLISECONDS) ?: continue
            var chunkPos = 0
            while (chunkPos < chunk.size) {
                val toCopy = minOf(frameSize - bufferPos, chunk.size - chunkPos)
                System.arraycopy(chunk, chunkPos, buffer, bufferPos, toCopy)
                bufferPos += toCopy
                chunkPos += toCopy

                if (bufferPos == frameSize) {
                    val encoded = nativeEncodeFrame(encoderHandle, buffer, frameSize)
                    if (encoded != null) onEncodedFrame?.invoke(encoded)
                    bufferPos = 0
                }
            }
        }
    }

    // JNI methods implemented in opus_encoder.cpp
    private external fun nativeCreateEncoder(sampleRate: Int, channels: Int, bitrate: Int): Long
    private external fun nativeDestroyEncoder(handle: Long)
    private external fun nativeEncodeFrame(handle: Long, pcm: ShortArray, frameSize: Int): ByteArray?

    init {
        System.loadLibrary("androidshine")
    }
}
