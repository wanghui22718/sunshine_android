package com.example.androidshine.streaming

import android.content.Intent
import android.util.Log
import com.example.androidshine.capture.AudioCaptureManager
import com.example.androidshine.capture.ScreenCaptureManager
import com.example.androidshine.encoder.AudioEncoderPipeline
import com.example.androidshine.encoder.EncoderConfig
import com.example.androidshine.encoder.VideoEncoderPipeline
import com.example.androidshine.input.InputInjector
import java.net.InetAddress

/**
 * Manages the lifecycle of a single streaming session with one Moonlight client.
 */
class StreamSession(
    private val config: EncoderConfig,
    private val projectionResultCode: Int,
    private val projectionData: Intent,
    private val screenCapture: ScreenCaptureManager,
    private val inputInjector: InputInjector
) {

    companion object {
        private const val TAG = "StreamSession"
    }

    private val videoEncoder = VideoEncoderPipeline(config)
    private val audioEncoder = AudioEncoderPipeline(config)
    private val videoStreamer = VideoStreamer()
    private val audioStreamer = AudioStreamer()
    val controlServer = ControlServer(videoEncoder, videoStreamer, audioStreamer)
    val inputReceiver = InputReceiver(inputInjector)
    private val audioCaptureManager = AudioCaptureManager(audioEncoder)

    var isActive = false
        private set

    fun start(clientAddress: InetAddress) {
        Log.i(TAG, "Starting stream session to $clientAddress")

        // Configure and start encoders
        videoEncoder.configure()
        audioEncoder.configure()

        // Wire up encoder output to streamers
        videoEncoder.onEncodedData = { data, isKeyFrame ->
            videoStreamer.sendFrame(data, isKeyFrame)
        }
        audioEncoder.onEncodedFrame = { data ->
            audioStreamer.sendFrame(data)
        }

        // Connect streamers to client
        videoStreamer.connect(clientAddress)
        audioStreamer.connect(clientAddress)

        // Start screen capture feeding into video encoder
        screenCapture.startCapture(
            projectionResultCode, projectionData,
            videoEncoder.inputSurface,
            config.width, config.height, 320
        )

        // Start audio capture
        audioEncoder.start()
        audioCaptureManager.start()

        // Start video encoder drain loop
        videoEncoder.start()

        // Start input receiver
        inputReceiver.start()

        // Start control server
        controlServer.start()
        controlServer.onClientDisconnected = { stop() }

        isActive = true
        Log.i(TAG, "Stream session active")
    }

    fun stop() {
        if (!isActive) return
        isActive = false
        Log.i(TAG, "Stopping stream session")

        controlServer.stop()
        inputReceiver.stop()
        screenCapture.stop()
        audioCaptureManager.stop()
        videoEncoder.stop()
        audioEncoder.stop()
        videoStreamer.disconnect()
        audioStreamer.disconnect()
    }
}
