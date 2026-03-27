package com.example.androidshine.streaming

import android.util.Log
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Packetizes encoded H.264/H.265 NAL units and sends them to the Moonlight client
 * on UDP port 47998 using the Moonlight video packet framing format.
 *
 * Packet header (little-endian, 24 bytes):
 *   u32 sequenceNumber
 *   u32 frameIndex
 *   u8  frameType (1=IDR/keyframe, 2=P-frame)
 *   u8  reserved[3]
 *   u32 streamPacketIndex  (fragment index within frame)
 *   u32 flags
 *   u16 payloadLength
 *   u16 reserved2
 */
class VideoStreamer {

    companion object {
        private const val TAG = "VideoStreamer"
        const val PORT = 47998
        private const val HEADER_SIZE = 24
        private const val MAX_PAYLOAD = 1300  // MTU-safe
        private const val FRAME_TYPE_IDR: Byte = 1
        private const val FRAME_TYPE_P: Byte = 2
        private const val FLAG_CONTAINS_PPS = 0x1
        private const val FLAG_EOF = 0x2
    }

    private var socket: DatagramSocket? = null
    private var clientAddress: InetAddress? = null
    private var clientPort: Int = PORT

    private val sequenceNumber = AtomicInteger(0)
    private val frameIndex = AtomicInteger(0)

    fun connect(address: InetAddress, port: Int = PORT) {
        socket = DatagramSocket()
        clientAddress = address
        clientPort = port
        Log.i(TAG, "VideoStreamer connected to $address:$port")
    }

    fun sendFrame(nalData: ByteArray, isKeyFrame: Boolean) {
        val sock = socket ?: return
        val addr = clientAddress ?: return

        val frameIdx = frameIndex.getAndIncrement()
        val frameType = if (isKeyFrame) FRAME_TYPE_IDR else FRAME_TYPE_P
        var offset = 0
        var streamPacketIdx = 0

        while (offset < nalData.size) {
            val payloadSize = minOf(MAX_PAYLOAD, nalData.size - offset)
            val isLast = (offset + payloadSize) >= nalData.size

            var flags = 0
            if (isKeyFrame && streamPacketIdx == 0) flags = flags or FLAG_CONTAINS_PPS
            if (isLast) flags = flags or FLAG_EOF

            val packet = ByteBuffer.allocate(HEADER_SIZE + payloadSize).order(ByteOrder.LITTLE_ENDIAN)
            packet.putInt(sequenceNumber.getAndIncrement())
            packet.putInt(frameIdx)
            packet.put(frameType)
            packet.put(0); packet.put(0); packet.put(0)  // reserved
            packet.putInt(streamPacketIdx)
            packet.putInt(flags)
            packet.putShort(payloadSize.toShort())
            packet.putShort(0)  // reserved2
            packet.put(nalData, offset, payloadSize)

            val bytes = packet.array()
            try {
                sock.send(DatagramPacket(bytes, bytes.size, addr, clientPort))
            } catch (e: Exception) {
                Log.e(TAG, "Send error", e)
            }

            offset += payloadSize
            streamPacketIdx++
        }
    }

    fun disconnect() {
        socket?.close()
        socket = null
        clientAddress = null
    }
}
