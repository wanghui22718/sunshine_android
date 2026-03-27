package com.example.androidshine.input

import android.util.Log

/**
 * Creates a virtual gamepad via /dev/uinput (requires root).
 * Injects controller state, mouse, and keyboard events.
 */
class UinputDevice {

    companion object {
        private const val TAG = "UinputDevice"

        // Moonlight button flag bits (Xbox layout)
        const val BTN_DPAD_UP    = 0x0001
        const val BTN_DPAD_DOWN  = 0x0002
        const val BTN_DPAD_LEFT  = 0x0004
        const val BTN_DPAD_RIGHT = 0x0008
        const val BTN_START      = 0x0010
        const val BTN_BACK       = 0x0020
        const val BTN_LS         = 0x0040
        const val BTN_RS         = 0x0080
        const val BTN_LB         = 0x0100
        const val BTN_RB         = 0x0200
        const val BTN_A          = 0x1000
        const val BTN_B          = 0x2000
        const val BTN_X          = 0x4000
        const val BTN_Y          = 0x8000.toInt()
    }

    private var fd: Int = -1

    fun create(): Boolean {
        fd = nativeOpenUinput()
        if (fd < 0) {
            Log.e(TAG, "Failed to open /dev/uinput (fd=$fd)")
            return false
        }
        val result = nativeCreateGamepad(fd)
        if (result < 0) {
            Log.e(TAG, "Failed to create virtual gamepad")
            nativeCloseUinput(fd)
            fd = -1
            return false
        }
        Log.i(TAG, "Virtual gamepad created (fd=$fd)")
        return true
    }

    fun sendControllerState(
        buttonFlags: Int,
        leftTrigger: Int, rightTrigger: Int,
        leftStickX: Int, leftStickY: Int,
        rightStickX: Int, rightStickY: Int
    ) {
        if (fd < 0) return
        nativeSendControllerState(fd, buttonFlags,
            leftTrigger, rightTrigger,
            leftStickX, leftStickY,
            rightStickX, rightStickY)
    }

    fun sendMouseMove(deltaX: Int, deltaY: Int) {
        if (fd < 0) return
        nativeSendMouseMove(fd, deltaX, deltaY)
    }

    fun sendMouseButton(button: Int, down: Boolean) {
        if (fd < 0) return
        nativeSendMouseButton(fd, button, if (down) 1 else 0)
    }

    fun sendKey(keyCode: Int, down: Boolean) {
        if (fd < 0) return
        nativeSendKey(fd, keyCode, if (down) 1 else 0)
    }

    fun sendTouch(slot: Int, trackingId: Int, x: Int, y: Int) {
        if (fd < 0) return
        nativeSendTouch(fd, slot, trackingId, x, y)
    }

    fun destroy() {
        if (fd >= 0) {
            nativeDestroyGamepad(fd)
            nativeCloseUinput(fd)
            fd = -1
        }
    }

    // JNI methods in uinput_helper.cpp
    private external fun nativeOpenUinput(): Int
    private external fun nativeCloseUinput(fd: Int)
    private external fun nativeCreateGamepad(fd: Int): Int
    private external fun nativeDestroyGamepad(fd: Int)
    private external fun nativeSendControllerState(
        fd: Int, buttonFlags: Int,
        leftTrigger: Int, rightTrigger: Int,
        leftStickX: Int, leftStickY: Int,
        rightStickX: Int, rightStickY: Int
    )
    private external fun nativeSendMouseMove(fd: Int, deltaX: Int, deltaY: Int)
    private external fun nativeSendMouseButton(fd: Int, button: Int, down: Int)
    private external fun nativeSendKey(fd: Int, keyCode: Int, down: Int)
    private external fun nativeSendTouch(fd: Int, slot: Int, trackingId: Int, x: Int, y: Int)

    init {
        System.loadLibrary("androidshine")
    }
}
