package com.example.androidshine.encoder

/**
 * Configuration for video and audio encoding.
 */
data class EncoderConfig(
    val width: Int = 1920,
    val height: Int = 1080,
    val fps: Int = 60,
    val bitrateBps: Int = 20_000_000,  // 20 Mbps
    val useHevc: Boolean = false,       // H.264 by default for max compatibility
    val audioSampleRate: Int = 48000,
    val audioChannels: Int = 2,
    val audioBitrateBps: Int = 128_000
)
