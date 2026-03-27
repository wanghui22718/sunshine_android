package com.example.androidshine.streaming

import android.util.Log
import com.example.androidshine.input.InputInjector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Receives input events from Moonlight client on UDP port 47999.
 *
 * Moonlight sends controller/keyboard/mouse events as binary packets.
 * Packet format (little-endian):
 *   u16 type
 *   u16 reserved
 *   ... payload depends on type
 *
 * Key types:
 *   0x0203 = Controller state (analog sticks, buttons, triggers)
 *   0x0206 = Mouse move
 *   0x0207 = Mouse button
 *   0x0300 = Key down
 *   0x0301 = Key up
 */
class InputReceiver(private val injector: InputInjector) {

    companion object {
        private const val TAG = "InputReceiver"
        const val PORT = 47999

        // Input event types
        private const val TYPE_CONTROLLER_STATE = 0x0203
        private const val TYPE_MOUSE_MOVE       = 0x0206
        private const val TYPE_MOUSE_BUTTON     = 0x0207
        private const val TYPE_KEY_DOWN         = 0x0300
        private const val TYPE_KEY_UP           = 0x0301
        private const val TYPE_TOUCH            = 0x0121
        private const val TYPE_TOUCH_UP         = 0x0122
        private const val TYPE_SPECIAL_KEYS     = 0x0400  // Guide/special button
    }

    private var socket: DatagramSocket? = null
    private var receiveJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO)

    // Called when Moonlight sends the Guide/Special button (used to toggle screen)
    var onGuideButton: (() -> Unit)? = null

    fun start() {
        socket = DatagramSocket(PORT)
        receiveJob = scope.launch { receiveLoop() }
        Log.i(TAG, "InputReceiver listening on UDP $PORT")
    }

    fun stop() {
        receiveJob?.cancel()
        socket?.close()
        socket = null
    }

    private suspend fun receiveLoop() {
        val buf = ByteArray(128)
        val packet = DatagramPacket(buf, buf.size)
        while (receiveJob?.isActive == true) {
            try {
                socket?.receive(packet)
                handlePacket(ByteBuffer.wrap(buf, 0, packet.length).order(ByteOrder.LITTLE_ENDIAN))
            } catch (e: Exception) {
                if (receiveJob?.isActive == true) Log.e(TAG, "Receive error", e)
            }
        }
    }

    private fun handlePacket(buf: ByteBuffer) {
        if (buf.remaining() < 4) return
        val type = buf.short.toInt() and 0xFFFF
        buf.short  // reserved

        when (type) {
            TYPE_CONTROLLER_STATE -> handleControllerState(buf)
            TYPE_MOUSE_MOVE       -> handleMouseMove(buf)
            TYPE_MOUSE_BUTTON     -> handleMouseButton(buf)
            TYPE_KEY_DOWN         -> handleKey(buf, true)
            TYPE_KEY_UP           -> handleKey(buf, false)
            TYPE_TOUCH            -> handleTouch(buf, false)
            TYPE_TOUCH_UP         -> handleTouch(buf, true)
            TYPE_SPECIAL_KEYS     -> handleSpecialKeys(buf)
        }
    }

    private fun handleControllerState(buf: ByteBuffer) {
        if (buf.remaining() < 24) return
        // Controller state packet layout (Moonlight protocol):
        // u8  controllerNumber
        // u8  activeGamepadMask
        // u16 buttonFlags
        // u8  leftTrigger
        // u8  rightTrigger
        // i16 leftStickX
        // i16 leftStickY
        // i16 rightStickX
        // i16 rightStickY
        val controllerNum = buf.get().toInt() and 0xFF
        val activeGamepadMask = buf.get().toInt() and 0xFF
        val buttonFlags = buf.short.toInt() and 0xFFFF
        val leftTrigger = buf.get().toInt() and 0xFF
        val rightTrigger = buf.get().toInt() and 0xFF
        val leftStickX = buf.short.toInt()
        val leftStickY = buf.short.toInt()
        val rightStickX = buf.short.toInt()
        val rightStickY = buf.short.toInt()

        injector.injectControllerState(
            controllerNum, buttonFlags,
            leftTrigger, rightTrigger,
            leftStickX, leftStickY,
            rightStickX, rightStickY
        )
    }

    private fun handleMouseMove(buf: ByteBuffer) {
        if (buf.remaining() < 4) return
        val deltaX = buf.short.toInt()
        val deltaY = buf.short.toInt()
        injector.injectMouseMove(deltaX, deltaY)
    }

    private fun handleMouseButton(buf: ByteBuffer) {
        if (buf.remaining() < 2) return
        val action = buf.get().toInt()  // 0x07=down, 0x08=up
        val button = buf.get().toInt()
        injector.injectMouseButton(button, action == 0x07)
    }

    private fun handleKey(buf: ByteBuffer, down: Boolean) {
        if (buf.remaining() < 4) return
        buf.short  // flags
        val keyCode = buf.short.toInt() and 0xFFFF
        injector.injectKey(keyCode, down)
    }

    // Moonlight touch packet:
    //   u8  pointer_id (slot 0-9)
    //   u32 x  (normalized 0..65535)
    //   u32 y  (normalized 0..65535)
    private fun handleTouch(buf: ByteBuffer, up: Boolean) {
        if (buf.remaining() < 9) return
        val slot = buf.get().toInt() and 0xFF
        val x = buf.int
        val y = buf.int
        val trackingId = if (up) -1 else slot
        injector.injectTouch(slot, trackingId, x, y)
    }

    // Special keys packet: u8 key (0x01 = Guide/Home button)
    private fun handleSpecialKeys(buf: ByteBuffer) {
        if (buf.remaining() < 1) return
        val key = buf.get().toInt() and 0xFF
        if (key == 0x01) onGuideButton?.invoke()  // Guide button = toggle screen
    }
}
