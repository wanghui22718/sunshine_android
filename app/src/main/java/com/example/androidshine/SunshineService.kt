package com.example.androidshine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.androidshine.capture.ScreenCaptureManager
import com.example.androidshine.discovery.MdnsAdvertiser
import com.example.androidshine.encoder.EncoderConfig
import com.example.androidshine.input.InputInjector
import com.example.androidshine.pairing.GfeHttpServer
import com.example.androidshine.pairing.PairedClientStore
import com.example.androidshine.pairing.PairingManager
import com.example.androidshine.streaming.StreamSession

/**
 * Foreground service that orchestrates the entire streaming host.
 * Started by MainActivity when the user taps "Start Streaming".
 */
class SunshineService : Service() {

    companion object {
        private const val TAG = "SunshineService"
        private const val CHANNEL_ID = "sunshine_channel"
        private const val NOTIF_ID = 1

        const val ACTION_START       = "com.example.androidshine.START"
        const val ACTION_STOP        = "com.example.androidshine.STOP"
        const val ACTION_WAKE_SCREEN = "com.example.androidshine.WAKE_SCREEN"
        const val EXTRA_RESULT_CODE      = "result_code"
        const val EXTRA_PROJECTION_DATA  = "projection_data"
    }

    private lateinit var pairedClientStore: PairedClientStore
    private lateinit var pairingManager: PairingManager
    private lateinit var gfeHttpServer: GfeHttpServer
    private lateinit var mdnsAdvertiser: MdnsAdvertiser
    private lateinit var inputInjector: InputInjector
    private var streamSession: StreamSession? = null

    // Track whether we dimmed the screen so we know when to restore
    private var screenDimmed = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        pairedClientStore = PairedClientStore(this)
        pairingManager = PairingManager(this, pairedClientStore)
        gfeHttpServer = GfeHttpServer(this, pairingManager, pairedClientStore)
        mdnsAdvertiser = MdnsAdvertiser(this)
        inputInjector = InputInjector()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, -1)
                val projectionData = intent.getParcelableExtra<Intent>(EXTRA_PROJECTION_DATA)

                startForeground(NOTIF_ID, buildNotification("Waiting for client...", screenDimmed))

                // Stop any existing servers first to avoid EADDRINUSE
                gfeHttpServer.stop()
                mdnsAdvertiser.stop()

                // Start GFE HTTP server for pairing/discovery
                gfeHttpServer.onPairingStarted = { uniqueId, pin ->
                    updateNotification("Pairing: Enter PIN $pin on Moonlight")
                }
                gfeHttpServer.start()

                // Advertise via mDNS
                mdnsAdvertiser.start(pairingManager.hostUuid, pairingManager.macAddress)

                // Initialize input injector (root required)
                inputInjector.initialize()

                // Start stream session if we have projection permission
                if (resultCode != -1 && projectionData != null) {
                    val config = EncoderConfig()
                    val screenCapture = ScreenCaptureManager(this)
                    streamSession = StreamSession(
                        config, resultCode, projectionData,
                        screenCapture, inputInjector
                    )
                    streamSession?.controlServer?.onClientConnected = { addr ->
                        streamSession?.start(addr)
                        if (screenOffEnabled()) dimScreen(true)
                        updateNotification("Streaming to ${addr.hostAddress}", screenDimmed)
                    }
                    streamSession?.controlServer?.onClientDisconnected = {
                        if (screenDimmed) dimScreen(false)
                        updateNotification("Waiting for client...", false)
                    }
                    // Guide button from Moonlight toggles screen on/off
                    streamSession?.inputReceiver?.onGuideButton = {
                        dimScreen(!screenDimmed)
                        updateNotification(
                            if (screenDimmed) "Streaming (screen off)" else "Streaming",
                            screenDimmed
                        )
                    }
                    streamSession?.controlServer?.start()
                }

                Log.i(TAG, "SunshineService started — host: ${pairingManager.localIp}")
            }
            ACTION_STOP -> {
                stopStreaming()
                stopSelf()
            }
            ACTION_WAKE_SCREEN -> {
                if (screenDimmed) {
                    dimScreen(false)
                    updateNotification("Streaming", false)
                }
            }
        }
        return START_STICKY
    }

    private fun stopStreaming() {
        streamSession?.stop()
        streamSession = null
        mdnsAdvertiser.stop()
        gfeHttpServer.stop()
        inputInjector.destroy()
        if (screenDimmed) dimScreen(false)
    }

    private fun screenOffEnabled(): Boolean {
        val prefs = getSharedPreferences("sunshine_settings", Context.MODE_PRIVATE)
        return prefs.getBoolean("screen_off_streaming", false)
    }

    // Dims screen to 0 by writing directly to the backlight sysfs node.
    // Saves the original brightness first so we can restore it exactly.
    private fun dimScreen(off: Boolean) {
        try {
            if (off && !screenDimmed) {
                // Save current brightness then set to 0
                Runtime.getRuntime().exec(arrayOf("su", "-c",
                    "cat \$(ls /sys/class/leds/lcd-backlight/brightness " +
                    "/sys/class/backlight/*/brightness 2>/dev/null | head -1) " +
                    "> /data/local/tmp/sunshine_brightness_backup; " +
                    "echo 0 | tee /sys/class/leds/lcd-backlight/brightness " +
                    "/sys/class/backlight/*/brightness 2>/dev/null || true"
                )).waitFor()
                screenDimmed = true
            } else if (!off && screenDimmed) {
                // Restore saved brightness; fall back to 128 if backup missing
                Runtime.getRuntime().exec(arrayOf("su", "-c",
                    "VAL=\$(cat /data/local/tmp/sunshine_brightness_backup 2>/dev/null); " +
                    "VAL=\${VAL:-128}; " +
                    "echo \$VAL | tee /sys/class/leds/lcd-backlight/brightness " +
                    "/sys/class/backlight/*/brightness 2>/dev/null || true"
                )).waitFor()
                screenDimmed = false
            }
        } catch (e: Exception) {
            Log.e(TAG, "dimScreen($off) failed", e)
        }
    }

    override fun onDestroy() {
        stopStreaming()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID, "AndroidSunshine",
            NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(text: String, showWake: Boolean = false): Notification {
        val stopIntent = PendingIntent.getService(
            this, 0,
            Intent(this, SunshineService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )
        val wakeIntent = PendingIntent.getService(
            this, 1,
            Intent(this, SunshineService::class.java).apply { action = ACTION_WAKE_SCREEN },
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("AndroidSunshine")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopIntent)
            .apply { if (showWake) addAction(android.R.drawable.ic_lock_idle_lock, "Wake Screen", wakeIntent) }
            .build()
    }

    private fun updateNotification(text: String, showWake: Boolean = false) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIF_ID, buildNotification(text, showWake))
    }
}
