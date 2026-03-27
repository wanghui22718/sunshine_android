package com.example.androidshine.capture

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.util.DisplayMetrics
import android.util.Log
import android.view.Surface

/**
 * Manages screen capture via MediaProjection API.
 * On rooted devices, the MEDIA_PROJECTION permission can be granted via:
 *   adb shell pm grant com.example.androidshine android.permission.MEDIA_PROJECTION
 * or via root shell to bypass the user consent dialog.
 */
class ScreenCaptureManager(private val context: Context) {

    companion object {
        private const val TAG = "ScreenCaptureManager"
        const val REQUEST_CODE = 1001
    }

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null

    fun startCapture(resultCode: Int, data: Intent, encoderSurface: Surface,
                     width: Int, height: Int, dpi: Int) {
        val mpManager = context.getSystemService(MediaProjectionManager::class.java)
        mediaProjection = mpManager.getMediaProjection(resultCode, data)
        mediaProjection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                Log.i(TAG, "MediaProjection stopped")
                virtualDisplay?.release()
            }
        }, null)

        virtualDisplay = mediaProjection?.createVirtualDisplay(
            "AndroidSunshine",
            width, height, dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            encoderSurface, null, null
        )
        Log.i(TAG, "Screen capture started: ${width}x${height} dpi=$dpi")
    }

    fun stop() {
        virtualDisplay?.release()
        virtualDisplay = null
        mediaProjection?.stop()
        mediaProjection = null
    }
}
