package com.example.androidshine.input

import android.util.Log

/**
 * Dispatches input events from Moonlight client to the appropriate injector.
 * Uses uinput virtual gamepad for controller events (root required).
 */
class InputInjector {

    companion object {
        private const val TAG = "InputInjector"
    }

    private val uinputDevice = UinputDevice()
    private var initialized = false

    fun initialize() {
        // Grant permission to /dev/uinput via root before opening
        try {
            Runtime.getRuntime().exec(arrayOf("su", "-c",
                "chmod 666 /dev/uinput; " +
                "setenforce 0 || true; " +  // Set SELinux permissive (may fail on some devices)
                "chcon u:object_r:device:s0 /dev/uinput || true"  // Change SELinux context
            )).waitFor()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to chmod /dev/uinput", e)
        }

        initialized = uinputDevice.create()
        if (!initialized) {
            Log.e(TAG, "Failed to create uinput device — root required")
        }
    }

    fun injectControllerState(
        controllerNum: Int,
        buttonFlags: Int,
        leftTrigger: Int, rightTrigger: Int,
        leftStickX: Int, leftStickY: Int,
        rightStickX: Int, rightStickY: Int
    ) {
        if (!initialized) return
        uinputDevice.sendControllerState(
            buttonFlags,
            leftTrigger, rightTrigger,
            leftStickX, leftStickY,
            rightStickX, rightStickY
        )
    }

    fun injectMouseMove(deltaX: Int, deltaY: Int) {
        if (!initialized) return
        uinputDevice.sendMouseMove(deltaX, deltaY)
    }

    fun injectMouseButton(button: Int, down: Boolean) {
        if (!initialized) return
        uinputDevice.sendMouseButton(button, down)
    }

    fun injectKey(keyCode: Int, down: Boolean) {
        if (!initialized) return
        uinputDevice.sendKey(keyCode, down)
    }

    fun injectTouch(slot: Int, trackingId: Int, x: Int, y: Int) {
        if (!initialized) return
        uinputDevice.sendTouch(slot, trackingId, x, y)
    }

    fun destroy() {
        uinputDevice.destroy()
        initialized = false
    }
}
