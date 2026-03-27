package com.example.androidshine.streaming

import android.util.Log
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger

/**
 * Sends Opus-encoded audio frames to Moonlight client on UDP port 48000.
 *
 * Audio packet header (little-endian, 16 bytes):
 *   u8  headerType (0x00)
 *   u8  reserved[2]
 *   u8  multiFecFlags
 *   u16 sequenceNumber
 *   u16 reserved2
 *   u32 timestamp
 *   u32 ssrc
 */
class AudioStreamer {

    companion object {
        private const val TAG = "AudioStreamer"
        const val PORT = 48000
        private const val HEADER_SIZE = 16
        private const val SSRC = 0x41424344
    }

    private var socket: DatagramSocket? = null
    private var clientAddress: InetAddress? = null
    private var clientPort: Int = PORT

    private val sequenceNumber = AtomicInteger(0)
    private var timestamp = 0L
    private val SAMPLES_PER_FRAME = 480  // 10ms at 48kHz

    fun connect(address: InetAddress, port: Int = PORT) {
        socket = DatagramSocket()
        clientAddress = address
        clientPort = port
        Log.i(TAG, "AudioStreamer connected to $address:$port")
    }

    fun sendFrame(opusData: ByteArray) {
        val sock = socket ?: return
        val addr = clientAddress ?: return

        val seq = sequenceNumber.getAndIncrement()
        val ts = timestamp
        timestamp += SAMPLES_PER_FRAME

        val packet = ByteBuffer.allocate(HEADER_SIZE + opusData.size).order(ByteOrder.LITTLE_ENDIAN)
        packet.put(0x00)          // headerType
        packet.put(0); packet.put(0)  // reserved
        packet.put(0x00)          // multiFecFlags
        packet.putShort(seq.toShort())
        packet.putShort(0)        // reserved2
        packet.putInt(ts.toInt())
        packet.putInt(SSRC)
        packet.put(opusData)

        val bytes = packet.array()
        try {
            sock.send(DatagramPacket(bytes, bytes.size, addr, clientPort))
        } catch (e: Exception) {
            Log.e(TAG, "Send error", e)
        }
    }

    fun disconnect() {
        socket?.close()
        socket = null
        clientAddress = null
    }
}
