#include <jni.h>
#include <android/log.h>
#include <cstdlib>
#include <cstring>
#include <string>
#include <vector>

#if defined(__arm__) || defined(__aarch64__)
#define CACTUSKIT_ENGINE 1
#include "cactus.h"
#endif

#define LOG_TAG "AlgoRhythm_CK"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

constexpr int kOutputBufferBytes = 1 << 20;

std::string jstringToStd(JNIEnv *env, jstring value) {
    if (value == nullptr) return std::string();
    const char *chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return std::string();
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

jstring toJString(JNIEnv *env, const char *data, int length) {
    if (data == nullptr || length <= 0) return env->NewStringUTF("");
    return env->NewStringUTF(std::string(data, strnlen(data, static_cast<size_t>(length))).c_str());
}

} // namespace

extern "C" JNIEXPORT jboolean JNICALL
Java_com_algorhythm_pro_cactus_CactusNative_nativeIsSupported(JNIEnv * /*env*/, jclass /*clazz*/) {
#ifdef CACTUSKIT_ENGINE
    return JNI_TRUE;
#else
    return JNI_FALSE;
#endif
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_algorhythm_pro_cactus_CactusNative_nativeLoadWeights(JNIEnv *env, jclass /*clazz*/, jbyteArray weights) {
#ifdef CACTUSKIT_ENGINE
    if (weights == nullptr) return JNI_FALSE;
    const jsize length = env->GetArrayLength(weights);
    if (length <= 0) return JNI_FALSE;
    jbyte *bytes = env->GetByteArrayElements(weights, nullptr);
    int rc = cactus_load(reinterpret_cast<const unsigned char *>(bytes), static_cast<unsigned long long>(length));
    env->ReleaseByteArrayElements(weights, bytes, JNI_ABORT);
    if (rc < 0) {
        LOGE("load weights failed: %s", cactus_last_error());
        return JNI_FALSE;
    }
    return JNI_TRUE;
#else
    return JNI_FALSE;
#endif
}

extern "C" JNIEXPORT jint JNICALL
Java_com_algorhythm_pro_cactus_CactusNative_nativeModels(JNIEnv * /*env*/, jclass /*clazz*/) {
#ifdef CACTUSKIT_ENGINE
    return cactus_models();
#else
    return 0;
#endif
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_algorhythm_pro_cactus_CactusNative_nativeInitAgent(JNIEnv *env, jclass /*clazz*/, jstring systemPrompt, jstring toolsJson) {
#ifdef CACTUSKIT_ENGINE
    std::string system = jstringToStd(env, systemPrompt);
    std::string tools = jstringToStd(env, toolsJson);
    if (cactus_init(system.c_str(), tools.c_str(), nullptr) < 0) {
        LOGE("agent init failed: %s", cactus_last_error());
        return JNI_FALSE;
    }
    return JNI_TRUE;
#else
    return JNI_FALSE;
#endif
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_algorhythm_pro_cactus_CactusNative_nativeComplete(
        JNIEnv *env, jclass /*clazz*/, jstring input, jfloatArray pcm, jint maxNewTokens) {
#ifdef CACTUSKIT_ENGINE
    std::string text = jstringToStd(env, input);
    const float *samples = nullptr;
    int count = 0;
    jfloat *pcmData = nullptr;
    if (pcm != nullptr) {
        count = env->GetArrayLength(pcm);
        pcmData = env->GetFloatArrayElements(pcm, nullptr);
        samples = pcmData;
    }
    std::vector<char> buffer(kOutputBufferBytes);
    int rc = cactus_complete(text.empty() ? nullptr : text.c_str(), samples, count, maxNewTokens,
                             buffer.data(), static_cast<int>(buffer.size()));
    if (pcmData != nullptr) env->ReleaseFloatArrayElements(pcm, pcmData, JNI_ABORT);
    if (rc < 0) {
        LOGE("complete failed: %s", cactus_last_error());
    }
    return toJString(env, buffer.data(), rc < 0 ? static_cast<int>(buffer.size()) : rc);
#else
    return nullptr;
#endif
}

extern "C" JNIEXPORT void JNICALL
Java_com_algorhythm_pro_cactus_CactusNative_nativeSetAudio(JNIEnv *env, jclass /*clazz*/, jstring language, jstring keywords, jboolean wordTimestamps) {
#ifdef CACTUSKIT_ENGINE
    std::string lang = jstringToStd(env, language);
    std::string keys = jstringToStd(env, keywords);
    cactus_set_audio(lang.empty() ? nullptr : lang.c_str(),
                     keys.empty() ? nullptr : keys.c_str(),
                     wordTimestamps == JNI_TRUE ? 1 : 0);
#endif
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_algorhythm_pro_cactus_CactusNative_nativeTranscribe(
        JNIEnv *env, jclass /*clazz*/, jfloatArray pcm, jstring language, jstring keywords, jboolean wordTimestamps) {
#ifdef CACTUSKIT_ENGINE
    if (pcm == nullptr) return env->NewStringUTF("");
    const jsize count = env->GetArrayLength(pcm);
    jfloat *samples = env->GetFloatArrayElements(pcm, nullptr);
    std::string lang = jstringToStd(env, language);
    std::string keys = jstringToStd(env, keywords);
    std::vector<char> buffer(kOutputBufferBytes);
    int rc = cactus_transcribe(samples, count,
                               lang.empty() ? nullptr : lang.c_str(),
                               keys.empty() ? nullptr : keys.c_str(),
                               wordTimestamps == JNI_TRUE ? 1 : 0,
                               buffer.data(), static_cast<int>(buffer.size()));
    env->ReleaseFloatArrayElements(pcm, samples, JNI_ABORT);
    if (rc < 0) {
        LOGE("transcribe failed: %s", cactus_last_error());
    }
    return toJString(env, buffer.data(), rc < 0 ? static_cast<int>(buffer.size()) : rc);
#else
    return nullptr;
#endif
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_algorhythm_pro_cactus_CactusNative_nativeDescribe(
        JNIEnv *env, jclass /*clazz*/, jbyteArray rgb, jint width, jint height, jstring optionsJson,
        jstring language, jstring keywords) {
#ifdef CACTUSKIT_ENGINE
    if (rgb == nullptr || width <= 0 || height <= 0) return env->NewStringUTF("");
    const jsize length = env->GetArrayLength(rgb);
    jbyte *pixels = env->GetByteArrayElements(rgb, nullptr);
    std::string options = jstringToStd(env, optionsJson);
    std::string lang = jstringToStd(env, language);
    std::string keys = jstringToStd(env, keywords);
    std::vector<char> buffer(kOutputBufferBytes);
    int rc = cactus_describe(reinterpret_cast<const unsigned char *>(pixels), width, height,
                             options.empty() ? "{}" : options.c_str(),
                             lang.empty() ? nullptr : lang.c_str(),
                             keys.empty() ? nullptr : keys.c_str(),
                             buffer.data(), static_cast<int>(buffer.size()));
    env->ReleaseByteArrayElements(rgb, pixels, JNI_ABORT);
    if (rc < 0) {
        LOGE("describe failed: %s", cactus_last_error());
    }
    return toJString(env, buffer.data(), rc < 0 ? static_cast<int>(buffer.size()) : rc);
#else
    return nullptr;
#endif
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_algorhythm_pro_cactus_CactusNative_nativeEmbed(
        JNIEnv *env, jclass /*clazz*/, jstring input, jfloatArray pcm) {
#ifdef CACTUSKIT_ENGINE
    std::string text = jstringToStd(env, input);
    const float *samples = nullptr;
    int count = 0;
    jfloat *pcmData = nullptr;
    if (pcm != nullptr) {
        count = env->GetArrayLength(pcm);
        pcmData = env->GetFloatArrayElements(pcm, nullptr);
        samples = pcmData;
    }
    int dim = cactus_embed(text.empty() ? nullptr : text.c_str(), samples, count, nullptr, 0);
    if (dim <= 0) {
        if (pcmData != nullptr) env->ReleaseFloatArrayElements(pcm, pcmData, JNI_ABORT);
        LOGE("embed probe failed: %s", cactus_last_error());
        return nullptr;
    }
    std::vector<float> output(static_cast<size_t>(dim));
    int rc = cactus_embed(text.empty() ? nullptr : text.c_str(), samples, count, output.data(), dim);
    if (pcmData != nullptr) env->ReleaseFloatArrayElements(pcm, pcmData, JNI_ABORT);
    if (rc != dim) {
        LOGE("embed failed: %s", cactus_last_error());
        return nullptr;
    }
    jfloatArray result = env->NewFloatArray(dim);
    env->SetFloatArrayRegion(result, 0, dim, output.data());
    return result;
#else
    return nullptr;
#endif
}

extern "C" JNIEXPORT void JNICALL
Java_com_algorhythm_pro_cactus_CactusNative_nativeSetThreads(JNIEnv * /*env*/, jclass /*clazz*/, jint threads) {
#ifdef CACTUSKIT_ENGINE
    cactus_set_threads(threads);
#endif
}

extern "C" JNIEXPORT void JNICALL
Java_com_algorhythm_pro_cactus_CactusNative_nativeReset(JNIEnv * /*env*/, jclass /*clazz*/) {
#ifdef CACTUSKIT_ENGINE
    cactus_reset();
#endif
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_algorhythm_pro_cactus_CactusNative_nativeLastError(JNIEnv *env, jclass /*clazz*/) {
#ifdef CACTUSKIT_ENGINE
    const char *error = cactus_last_error();
    return env->NewStringUTF(error == nullptr ? "" : error);
#else
    return env->NewStringUTF("");
#endif
}
