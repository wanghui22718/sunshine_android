package com.example.androidshine.encoder

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.util.Log
import android.view.Surface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Configures and runs a MediaCodec hardware video encoder.
 * Encoded NAL units are delivered via [onEncodedData].
 */
class VideoEncoderPipeline(private val config: EncoderConfig) {

    companion object {
        private const val TAG = "VideoEncoderPipeline"
        private const val TIMEOUT_US = 10_000L
    }

    private lateinit var codec: MediaCodec
    lateinit var inputSurface: Surface
        private set

    var onEncodedData: ((ByteArray, Boolean) -> Unit)? = null  // (data, isKeyFrame)

    private var drainJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO)

    fun configure() {
        val mime = if (config.useHevc) MediaFormat.MIMETYPE_VIDEO_HEVC
                   else MediaFormat.MIMETYPE_VIDEO_AVC

        val format = MediaFormat.createVideoFormat(mime, config.width, config.height).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, config.bitrateBps)
            setInteger(MediaFormat.KEY_FRAME_RATE, config.fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            setInteger(MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            // Low-latency hints
            setInteger(MediaFormat.KEY_LATENCY, 0)
            setInteger(MediaFormat.KEY_PRIORITY, 0)
            // Qualcomm low-latency extension (ignored on other SoCs)
            try { setInteger("vendor.qti-ext-enc-low-latency.enable", 1) } catch (_: Exception) {}
        }

        codec = MediaCodec.createEncoderByType(mime)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        inputSurface = codec.createInputSurface()
        Log.i(TAG, "VideoEncoder configured: ${config.width}x${config.height}@${config.fps} ${mime}")
    }

    fun start() {
        codec.start()
        drainJob = scope.launch { drainLoop() }
    }

    fun requestKeyFrame() {
        val params = android.os.Bundle().apply {
            putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0)
        }
        codec.setParameters(params)
    }

    fun stop() {
        drainJob?.cancel()
        try { codec.stop() } catch (_: Exception) {}
        try { codec.release() } catch (_: Exception) {}
        try { inputSurface.release() } catch (_: Exception) {}
    }

    private suspend fun drainLoop() {
        val bufferInfo = MediaCodec.BufferInfo()
        while (drainJob?.isActive == true) {
            val outIndex = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
            if (outIndex >= 0) {
                val isKeyFrame = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0
                val buf = codec.getOutputBuffer(outIndex) ?: continue
                val data = ByteArray(bufferInfo.size)
                buf.get(data)
                codec.releaseOutputBuffer(outIndex, false)
                onEncodedData?.invoke(data, isKeyFrame)
            }
        }
    }
}
