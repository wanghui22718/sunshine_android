package com.example.androidshine

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.example.androidshine.capture.ScreenCaptureManager

/**
 * Main UI — shows host IP, paired clients, and start/stop controls.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var btnStart: Button
    private lateinit var btnStop: Button
    private lateinit var btnSettings: Button

    private val projectionManager by lazy {
        getSystemService(MediaProjectionManager::class.java)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        btnStart = findViewById(R.id.btnStart)
        btnStop  = findViewById(R.id.btnStop)
        btnSettings = findViewById(R.id.btnSettings)

        btnStart.setOnClickListener {
            // Request MediaProjection permission (on rooted devices this can be
            // pre-granted via: adb shell pm grant com.example.androidshine android.permission.MEDIA_PROJECTION)
            startActivityForResult(
                projectionManager.createScreenCaptureIntent(),
                ScreenCaptureManager.REQUEST_CODE
            )
        }

        btnStop.setOnClickListener {
            stopService(Intent(this, SunshineService::class.java))
            tvStatus.text = "Stopped"
        }

        btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        tvStatus.text = "Ready — tap Start to begin hosting"
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == ScreenCaptureManager.REQUEST_CODE && resultCode == Activity.RESULT_OK && data != null) {
            val serviceIntent = Intent(this, SunshineService::class.java).apply {
                action = SunshineService.ACTION_START
                putExtra(SunshineService.EXTRA_RESULT_CODE, resultCode)
                putExtra(SunshineService.EXTRA_PROJECTION_DATA, data)
            }
            startForegroundService(serviceIntent)
            tvStatus.text = "Streaming host active"
        }
    }
}
