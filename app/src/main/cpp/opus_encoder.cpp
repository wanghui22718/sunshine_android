#include <jni.h>
#include <android/log.h>
#include <string.h>
#include <stdlib.h>

#define TAG "opus_encoder"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

// Stub implementation — replace with real libopus when vendored.
// To use real Opus:
//   1. Place opus source in app/src/main/cpp/third_party/opus/
//   2. Add add_subdirectory(third_party/opus) to CMakeLists.txt
//   3. Replace stubs below with real opus_encoder_create / opus_encode calls
//   4. Link against opus in CMakeLists.txt

struct OpusEncoderStub {
    int sampleRate;
    int channels;
    int bitrate;
};

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_example_androidshine_encoder_AudioEncoderPipeline_nativeCreateEncoder(
        JNIEnv *env, jobject thiz, jint sampleRate, jint channels, jint bitrate) {
    // TODO: replace with opus_encoder_create(sampleRate, channels, OPUS_APPLICATION_AUDIO, &err)
    auto *enc = new OpusEncoderStub{sampleRate, channels, bitrate};
    LOGI("Opus encoder stub created: %dHz %dch %dbps", sampleRate, channels, bitrate);
    return reinterpret_cast<jlong>(enc);
}

JNIEXPORT void JNICALL
Java_com_example_androidshine_encoder_AudioEncoderPipeline_nativeDestroyEncoder(
        JNIEnv *env, jobject thiz, jlong handle) {
    delete reinterpret_cast<OpusEncoderStub *>(handle);
}

JNIEXPORT jbyteArray JNICALL
Java_com_example_androidshine_encoder_AudioEncoderPipeline_nativeEncodeFrame(
        JNIEnv *env, jobject thiz, jlong handle, jshortArray pcm, jint frameSize) {
    // TODO: replace with opus_encode(encoder, pcmData, OPUS_FRAME_SAMPLES, outBuf, maxBytes)
    // Stub: return silence (empty Opus frame)
    // A real Opus silent frame is ~3 bytes; return a minimal valid-ish packet
    jbyte stub[4] = {(jbyte)0xf8, (jbyte)0xff, (jbyte)0xfe, 0x00};
    jbyteArray result = env->NewByteArray(4);
    env->SetByteArrayRegion(result, 0, 4, stub);
    return result;
}

} // extern "C"
