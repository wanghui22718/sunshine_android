package com.example.androidshine.streaming

import android.util.Log
import com.example.androidshine.encoder.VideoEncoderPipeline
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

/**
 * TCP control server on port 48010.
 * Handles RTSP-like session negotiation with Moonlight client.
 * Moonlight sends RTSP OPTIONS/DESCRIBE/SETUP/PLAY/TEARDOWN.
 */
class ControlServer(
    private val videoEncoder: VideoEncoderPipeline,
    private val videoStreamer: VideoStreamer,
    private val audioStreamer: AudioStreamer
) {

    companion object {
        private const val TAG = "ControlServer"
        const val PORT = 48010
    }

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO)

    var onClientConnected: ((InetAddress) -> Unit)? = null
    var onClientDisconnected: (() -> Unit)? = null

    fun start() {
        serverSocket = ServerSocket(PORT)
        acceptJob = scope.launch { acceptLoop() }
        Log.i(TAG, "ControlServer listening on TCP $PORT")
    }

    fun stop() {
        acceptJob?.cancel()
        serverSocket?.close()
        serverSocket = null
    }

    private suspend fun acceptLoop() {
        while (acceptJob?.isActive == true) {
            try {
                val client = serverSocket?.accept() ?: break
                Log.i(TAG, "Client connected: ${client.inetAddress}")
                scope.launch { handleClient(client) }
            } catch (e: Exception) {
                if (acceptJob?.isActive == true) Log.e(TAG, "Accept error", e)
            }
        }
    }

    private fun handleClient(socket: Socket) {
        val clientAddr = socket.inetAddress
        onClientConnected?.invoke(clientAddr)

        try {
            val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            val writer = PrintWriter(socket.getOutputStream(), true)

            var line: String?
            val requestLines = mutableListOf<String>()

            while (socket.isConnected) {
                line = reader.readLine() ?: break
                if (line.isEmpty()) {
                    // End of RTSP request
                    if (requestLines.isNotEmpty()) {
                        handleRtspRequest(requestLines, writer, clientAddr)
                        requestLines.clear()
                    }
                } else {
                    requestLines.add(line)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Client error", e)
        } finally {
            socket.close()
            onClientDisconnected?.invoke()
        }
    }

    private fun handleRtspRequest(lines: List<String>, writer: PrintWriter, clientAddr: InetAddress) {
        val firstLine = lines.firstOrNull() ?: return
        val cseq = lines.find { it.startsWith("CSeq:") }?.substringAfter("CSeq:")?.trim() ?: "0"

        Log.d(TAG, "RTSP: $firstLine")

        val response = when {
            firstLine.startsWith("OPTIONS") -> rtspOk(cseq, "Public: DESCRIBE, SETUP, TEARDOWN, PLAY, GET_PARAMETER, SET_PARAMETER\r\n")
            firstLine.startsWith("DESCRIBE") -> handleDescribe(cseq, clientAddr)
            firstLine.startsWith("SETUP") -> handleSetup(cseq, lines)
            firstLine.startsWith("PLAY") -> {
                videoEncoder.requestKeyFrame()
                rtspOk(cseq)
            }
            firstLine.startsWith("TEARDOWN") -> {
                onClientDisconnected?.invoke()
                rtspOk(cseq)
            }
            firstLine.startsWith("GET_PARAMETER") -> rtspOk(cseq)
            firstLine.startsWith("SET_PARAMETER") -> rtspOk(cseq)
            else -> "RTSP/1.0 405 Method Not Allowed\r\nCSeq: $cseq\r\n\r\n"
        }
        writer.print(response)
        writer.flush()
    }

    private fun handleDescribe(cseq: String, clientAddr: InetAddress): String {
        val sdp = buildString {
            append("v=0\r\n")
            append("o=- 0 0 IN IP4 ${clientAddr.hostAddress}\r\n")
            append("s=AndroidSunshine\r\n")
            append("t=0 0\r\n")
            append("a=x-nv-video[0].clientViewportWd:1920\r\n")
            append("a=x-nv-video[0].clientViewportHt:1080\r\n")
            append("a=x-nv-video[0].maxFPS:60\r\n")
            append("a=x-nv-video[0].packetSize:1300\r\n")
            append("a=x-nv-video[0].rateControlMode:4\r\n")
            append("a=x-nv-video[0].timeoutLengthMs:7000\r\n")
            append("a=x-nv-video[0].framesWithInvalidRefThreshold:0\r\n")
            append("a=x-nv-audio[0].numChannels:2\r\n")
            append("a=x-nv-audio[0].channelMask:3\r\n")
            append("a=x-nv-audio[0].sampleRate:48000\r\n")
            append("a=x-nv-aqos.qosTrafficType:5\r\n")
        }
        val body = sdp.toByteArray()
        return "RTSP/1.0 200 OK\r\nCSeq: $cseq\r\nContent-Type: application/sdp\r\nContent-Length: ${body.size}\r\n\r\n$sdp"
    }

    private fun handleSetup(cseq: String, lines: List<String>): String {
        return rtspOk(cseq, "Session: SUNSHINE_SESSION\r\n")
    }

    private fun rtspOk(cseq: String, extra: String = "") =
        "RTSP/1.0 200 OK\r\nCSeq: $cseq\r\n${extra}\r\n"
}
