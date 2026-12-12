#include <jni.h>
#include <android/log.h>

extern "C" {
#include "chromaprint.h"
}

#define LOG_TAG "AlgoRhythm_NDK"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

extern "C" JNIEXPORT jstring JNICALL
Java_com_algorhythm_pro_fingerprint_AudioFpJni_computeFingerprint(
        JNIEnv *env, jobject /*thiz*/, jshortArray pcm, jint sample_rate) {
    if (pcm == nullptr || sample_rate <= 0) {
        return nullptr;
    }
    const jsize num_samples = env->GetArrayLength(pcm);
    if (num_samples < sample_rate) {
        return nullptr;
    }

    ChromaprintContext *ctx = chromaprint_new(CHROMAPRINT_ALGORITHM_DEFAULT);
    if (ctx == nullptr) {
        LOGE("Failed to allocate Chromaprint context");
        return nullptr;
    }

    jstring result = nullptr;
    jshort *data = env->GetShortArrayElements(pcm, nullptr);
    if (data != nullptr) {
        const int started = chromaprint_start(ctx, sample_rate, 1);
        const int fed = started == 1 ? chromaprint_feed(ctx, data, num_samples) : 0;
        const int finished = fed == 1 ? chromaprint_finish(ctx) : 0;
        if (started == 1 && fed == 1 && finished == 1) {
            char *fingerprint = nullptr;
            if (chromaprint_get_fingerprint(ctx, &fingerprint) == 1 && fingerprint != nullptr) {
                result = env->NewStringUTF(fingerprint);
                chromaprint_dealloc(fingerprint);
            }
        } else {
            LOGE("Chromaprint pipeline failed: start=%d feed=%d finish=%d", started, fed, finished);
        }
        env->ReleaseShortArrayElements(pcm, data, JNI_ABORT);
    }
    chromaprint_free(ctx);
    return result;
}
