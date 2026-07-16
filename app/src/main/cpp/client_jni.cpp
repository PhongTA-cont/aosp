#include <android/binder_ibinder.h>
#include <android/binder_ibinder_jni.h>
#include <dlfcn.h>
#include <jni.h>

namespace {

constexpr char kServiceInstance[] =
        "navis.calculator.ICalculator/default";

using CheckService = AIBinder* (*)(const char*);

CheckService getCheckServiceFunction() {
    static void* const binderLibrary =
            dlopen("libbinder_ndk.so", RTLD_NOW | RTLD_LOCAL);
    static CheckService const checkService =
            binderLibrary == nullptr
                    ? nullptr
                    : reinterpret_cast<CheckService>(
                              dlsym(binderLibrary,
                                    "AServiceManager_checkService"));
    return checkService;
}

}  // namespace

extern "C" JNIEXPORT jobject JNICALL
Java_com_example_myapplication_MainActivity_nativeGetService(
        JNIEnv* env, jobject /* thiz */) {
    const CheckService checkService = getCheckServiceFunction();
    if (checkService == nullptr) {
        return nullptr;
    }

    AIBinder* const binder = checkService(kServiceInstance);
    if (binder == nullptr) {
        return nullptr;
    }

    jobject const javaBinder = AIBinder_toJavaBinder(env, binder);
    AIBinder_decStrong(binder);
    return javaBinder;
}
