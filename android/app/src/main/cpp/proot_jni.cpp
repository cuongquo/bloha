#include "proot_runner.h"
#include <jni.h>
#include <memory>
#include <map>
#include <mutex>
#include <android/log.h>

// Global ProotRunner instance
static std::unique_ptr<ProotRunner> gProotRunner;
static std::mutex gProotMutex;

// Helper function to convert Java string to C++
static std::string jstring_to_cpp(JNIEnv* env, jstring jstr) {
    if (!jstr) return "";
    const char* cstr = env->GetStringUTFChars(jstr, nullptr);
    std::string result(cstr);
    env->ReleaseStringUTFChars(jstr, cstr);
    return result;
}

// Helper function to convert C++ string to Java string
static jstring cpp_to_jstring(JNIEnv* env, const std::string& str) {
    return env->NewStringUTF(str.c_str());
}

extern "C" {

JNIEXPORT jint JNICALL Java_com_mts_syncservice_ProotRunnerNative_init(
        JNIEnv* env, jobject thiz, jstring appCacheDir, jstring appFilesDir) {
    std::lock_guard<std::mutex> lock(gProotMutex);

    try {
        std::string cachePath = jstring_to_cpp(env, appCacheDir);
        std::string filesPath = jstring_to_cpp(env, appFilesDir);

        gProotRunner = std::make_unique<ProotRunner>(cachePath, filesPath);

        // Set logging callback (just use stderr - safe from JNI perspective)
        gProotRunner->setLogCallback([](const std::string& msg) {
            __android_log_print(ANDROID_LOG_DEBUG, "ProotRunner", "%s", msg.c_str());
        });

        if (gProotRunner->initialize()) {
            return 0; // Success
        } else {
            return -1; // Initialization failed
        }
    } catch (const std::exception& e) {
        __android_log_print(ANDROID_LOG_ERROR, "ProotJNI", "Exception in init: %s", e.what());
        return -2; // Exception
    }
}

JNIEXPORT jint JNICALL Java_com_mts_syncservice_ProotRunnerNative_start(
        JNIEnv* env, jobject thiz, jstring wgConfig) {
    std::lock_guard<std::mutex> lock(gProotMutex);

    if (!gProotRunner) {
        return -1; // Not initialized
    }

    try {
        std::string config = jstring_to_cpp(env, wgConfig);
        if (gProotRunner->start(config)) {
            return 0; // Success
        } else {
            return -1; // Start failed
        }
    } catch (const std::exception& e) {
        __android_log_print(ANDROID_LOG_ERROR, "ProotJNI", "Exception in start: %s", e.what());
        return -2; // Exception
    }
}

JNIEXPORT jint JNICALL Java_com_mts_syncservice_ProotRunnerNative_stop(
        JNIEnv* env, jobject thiz) {
    std::lock_guard<std::mutex> lock(gProotMutex);

    if (!gProotRunner) {
        return -1; // Not initialized
    }

    try {
        if (gProotRunner->stop()) {
            return 0; // Success
        } else {
            return -1; // Stop failed
        }
    } catch (const std::exception& e) {
        __android_log_print(ANDROID_LOG_ERROR, "ProotJNI", "Exception in stop: %s", e.what());
        return -2; // Exception
    }
}

JNIEXPORT jboolean JNICALL Java_com_mts_syncservice_ProotRunnerNative_isRunning(
        JNIEnv* env, jobject thiz) {
    std::lock_guard<std::mutex> lock(gProotMutex);

    if (!gProotRunner) {
        return JNI_FALSE;
    }

    return gProotRunner->isRunning() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL Java_com_mts_syncservice_ProotRunnerNative_getContainerPid(
        JNIEnv* env, jobject thiz) {
    std::lock_guard<std::mutex> lock(gProotMutex);

    if (!gProotRunner) {
        return -1;
    }

    return static_cast<jint>(gProotRunner->getContainerPid());
}

JNIEXPORT jstring JNICALL Java_com_mts_syncservice_ProotRunnerNative_getNetworkNamespacePath(
        JNIEnv* env, jobject thiz) {
    std::lock_guard<std::mutex> lock(gProotMutex);

    if (!gProotRunner) {
        return cpp_to_jstring(env, "");
    }

    return cpp_to_jstring(env, gProotRunner->getNetworkNamespacePath());
}

JNIEXPORT jint JNICALL Java_com_mts_syncservice_ProotRunnerNative_executeInContainer(
        JNIEnv* env, jobject thiz, jstring cmd) {
    std::lock_guard<std::mutex> lock(gProotMutex);

    if (!gProotRunner) {
        return -1;
    }

    try {
        std::string command = jstring_to_cpp(env, cmd);
        return gProotRunner->executeInContainer(command);
    } catch (const std::exception& e) {
        __android_log_print(ANDROID_LOG_ERROR, "ProotJNI", "Exception in executeInContainer: %s", e.what());
        return -2;
    }
}

} // extern "C"
