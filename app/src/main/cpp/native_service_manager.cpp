#include <android/binder_ibinder.h>
#include <android/binder_ibinder_jni.h>
#include <android/log.h>
#include <dlfcn.h>
#include <jni.h>

namespace {
constexpr const char* kTag = "NavisCanNative";

using WaitForServiceFn = AIBinder* (*)(const char*);
using CheckServiceFn = AIBinder* (*)(const char*);
using GetServiceFn = AIBinder* (*)(const char*);

void throwIllegalState(JNIEnv* env, const char* message) {
    jclass exceptionClass = env->FindClass("java/lang/IllegalStateException");
    if (exceptionClass != nullptr) {
        env->ThrowNew(exceptionClass, message);
    }
}

template <typename Fn>
Fn loadSymbol(void* handle, const char* name) {
    dlerror();
    void* symbol = dlsym(handle, name);
    const char* error = dlerror();
    if (error != nullptr) {
        __android_log_print(ANDROID_LOG_WARN, kTag, "dlsym(%s) failed: %s", name, error);
        return nullptr;
    }
    return reinterpret_cast<Fn>(symbol);
}
}  // namespace

extern "C" JNIEXPORT jobject JNICALL
Java_com_navis_candemo_NativeServiceManager_waitForService(
        JNIEnv* env, jclass /* clazz */, jstring serviceName) {
    if (serviceName == nullptr) {
        throwIllegalState(env, "serviceName is null");
        return nullptr;
    }

    const char* serviceNameChars = env->GetStringUTFChars(serviceName, nullptr);
    if (serviceNameChars == nullptr) {
        return nullptr;
    }

    void* handle = dlopen("libbinder_ndk.so", RTLD_NOW | RTLD_LOCAL);
    if (handle == nullptr) {
        const char* error = dlerror();
        __android_log_print(ANDROID_LOG_ERROR, kTag, "dlopen(libbinder_ndk.so) failed: %s",
                            error != nullptr ? error : "unknown");
        env->ReleaseStringUTFChars(serviceName, serviceNameChars);
        throwIllegalState(env, "Cannot load libbinder_ndk.so");
        return nullptr;
    }

    AIBinder* binder = nullptr;
    WaitForServiceFn waitForService =
            loadSymbol<WaitForServiceFn>(handle, "AServiceManager_waitForService");
    if (waitForService != nullptr) {
        __android_log_print(ANDROID_LOG_INFO, kTag, "waitForService(%s)", serviceNameChars);
        binder = waitForService(serviceNameChars);
    }

    if (binder == nullptr) {
        CheckServiceFn checkService =
                loadSymbol<CheckServiceFn>(handle, "AServiceManager_checkService");
        if (checkService != nullptr) {
            __android_log_print(ANDROID_LOG_INFO, kTag, "checkService(%s)", serviceNameChars);
            binder = checkService(serviceNameChars);
        }
    }

    if (binder == nullptr) {
        GetServiceFn getService = loadSymbol<GetServiceFn>(handle, "AServiceManager_getService");
        if (getService != nullptr) {
            __android_log_print(ANDROID_LOG_INFO, kTag, "getService(%s)", serviceNameChars);
            binder = getService(serviceNameChars);
        }
    }

    env->ReleaseStringUTFChars(serviceName, serviceNameChars);

    if (binder == nullptr) {
        throwIllegalState(env, "Binder service not found");
        return nullptr;
    }

    jobject javaBinder = AIBinder_toJavaBinder(env, binder);
    AIBinder_decStrong(binder);
    return javaBinder;
}
