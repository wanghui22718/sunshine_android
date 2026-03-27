package com.example.androidshine

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
class SettingsActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        prefs = getSharedPreferences("sunshine_settings", Context.MODE_PRIVATE)

        setupVideoSettings()
        setupAudioSettings()
        setupNetworkSettings()

        val switchScreenOff = findViewById<Switch>(R.id.switchScreenOff)
        switchScreenOff.isChecked = prefs.getBoolean("screen_off_streaming", false)
        switchScreenOff.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean("screen_off_streaming", checked).apply()
        }

        findViewById<Button>(R.id.btnSaveSettings).setOnClickListener {
            Toast.makeText(this, "Settings saved", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun setupVideoSettings() {
        val spinnerResolution = findViewById<Spinner>(R.id.spinnerResolution)
        val spinnerFps = findViewById<Spinner>(R.id.spinnerFps)
        val spinnerBitrate = findViewById<Spinner>(R.id.spinnerBitrate)
        val spinnerCodec = findViewById<Spinner>(R.id.spinnerCodec)

        ArrayAdapter.createFromResource(this, R.array.resolutions, android.R.layout.simple_spinner_item)
            .also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); spinnerResolution.adapter = it }
        ArrayAdapter.createFromResource(this, R.array.fps_options, android.R.layout.simple_spinner_item)
            .also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); spinnerFps.adapter = it }
        ArrayAdapter.createFromResource(this, R.array.bitrate_options, android.R.layout.simple_spinner_item)
            .also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); spinnerBitrate.adapter = it }
        ArrayAdapter.createFromResource(this, R.array.codec_options, android.R.layout.simple_spinner_item)
            .also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); spinnerCodec.adapter = it }

        spinnerResolution.setSelection(prefs.getInt("resolution", 0))
        spinnerFps.setSelection(prefs.getInt("fps", 1))
        spinnerBitrate.setSelection(prefs.getInt("bitrate", 2))
        spinnerCodec.setSelection(prefs.getInt("codec", 0))

        spinnerResolution.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p0: AdapterView<*>?, p1: android.view.View?, pos: Int, p3: Long) {
                prefs.edit().putInt("resolution", pos).apply()
            }
            override fun onNothingSelected(p0: AdapterView<*>?) {}
        }
        spinnerFps.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p0: AdapterView<*>?, p1: android.view.View?, pos: Int, p3: Long) {
                prefs.edit().putInt("fps", pos).apply()
            }
            override fun onNothingSelected(p0: AdapterView<*>?) {}
        }
        spinnerBitrate.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p0: AdapterView<*>?, p1: android.view.View?, pos: Int, p3: Long) {
                prefs.edit().putInt("bitrate", pos).apply()
            }
            override fun onNothingSelected(p0: AdapterView<*>?) {}
        }
        spinnerCodec.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p0: AdapterView<*>?, p1: android.view.View?, pos: Int, p3: Long) {
                prefs.edit().putInt("codec", pos).apply()
            }
            override fun onNothingSelected(p0: AdapterView<*>?) {}
        }
    }

    private fun setupAudioSettings() {
        val spinnerAudioCodec = findViewById<Spinner>(R.id.spinnerAudioCodec)
        val spinnerAudioBitrate = findViewById<Spinner>(R.id.spinnerAudioBitrate)

        ArrayAdapter.createFromResource(this, R.array.audio_codec_options, android.R.layout.simple_spinner_item)
            .also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); spinnerAudioCodec.adapter = it }
        ArrayAdapter.createFromResource(this, R.array.audio_bitrate_options, android.R.layout.simple_spinner_item)
            .also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); spinnerAudioBitrate.adapter = it }

        spinnerAudioCodec.setSelection(prefs.getInt("audio_codec", 0))
        spinnerAudioBitrate.setSelection(prefs.getInt("audio_bitrate", 1))

        spinnerAudioCodec.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p0: AdapterView<*>?, p1: android.view.View?, pos: Int, p3: Long) {
                prefs.edit().putInt("audio_codec", pos).apply()
            }
            override fun onNothingSelected(p0: AdapterView<*>?) {}
        }
        spinnerAudioBitrate.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p0: AdapterView<*>?, p1: android.view.View?, pos: Int, p3: Long) {
                prefs.edit().putInt("audio_bitrate", pos).apply()
            }
            override fun onNothingSelected(p0: AdapterView<*>?) {}
        }
    }

    private fun setupNetworkSettings() {
        val etPort = findViewById<EditText>(R.id.etPort)
        etPort.setText(prefs.getInt("port", 47989).toString())
        etPort.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                val port = etPort.text.toString().toIntOrNull() ?: 47989
                prefs.edit().putInt("port", port).apply()
            }
        }
    }
}
