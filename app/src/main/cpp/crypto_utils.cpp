#include <jni.h>
#include <android/log.h>
#include <string.h>

// Crypto utilities for GFE pairing — AES-128-ECB and SHA-256.
// These are implemented in Kotlin/BouncyCastle for the main pairing flow;
// this file provides native fallbacks if needed.

#define TAG "crypto_utils"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)

extern "C" {

// Currently unused — pairing crypto is handled in PairingManager.kt via BouncyCastle.
// Placeholder to satisfy CMakeLists.txt compilation.

} // extern "C"
