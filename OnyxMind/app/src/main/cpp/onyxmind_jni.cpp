#include <jni.h>

#include "onyxmind_info.h"
#include "onyxmind_model.h"

#include <exception>
#include <new>
#include <string>

namespace {

constexpr int allocationFailed = 4;
constexpr int unknownNativeError = 5;

jstring reportFailure(JNIEnv* env, const char* message) noexcept {
    if (env != nullptr) {
        jclass exceptionClass = env->FindClass("java/lang/IllegalStateException");
        if (exceptionClass != nullptr) {
            env->ThrowNew(exceptionClass, message);
            env->DeleteLocalRef(exceptionClass);
        }
    }
    return nullptr;
}

jlong reportModelFailure(JNIEnv* env, int code, const char* message) noexcept {
    if (env == nullptr) {
        return 0;
    }

    jclass exceptionClass = env->FindClass(
        "com/onyxmind/app/data/inference/NativeModelException");
    if (exceptionClass == nullptr) {
        return 0;
    }
    jmethodID constructor = env->GetMethodID(
        exceptionClass,
        "<init>",
        "(ILjava/lang/String;)V");
    jstring javaMessage = env->NewStringUTF(message);
    jobject throwable = nullptr;
    if (constructor != nullptr && javaMessage != nullptr) {
        throwable = env->NewObject(exceptionClass, constructor, code, javaMessage);
    }
    if (throwable != nullptr) {
        env->Throw(static_cast<jthrowable>(throwable));
        env->DeleteLocalRef(throwable);
    }
    if (javaMessage != nullptr) {
        env->DeleteLocalRef(javaMessage);
    }
    env->DeleteLocalRef(exceptionClass);
    return 0;
}

std::string readPath(JNIEnv* env, jbyteArray pathBytes) {
    if (pathBytes == nullptr) {
        throw onyxmind::NativeModelError(
            onyxmind::NativeModelErrorCode::InvalidArgument,
            "The model path is missing");
    }
    const jsize length = env->GetArrayLength(pathBytes);
    if (length <= 0 || length > 32 * 1024) {
        throw onyxmind::NativeModelError(
            onyxmind::NativeModelErrorCode::InvalidArgument,
            "The model path has an invalid length");
    }

    std::string path(static_cast<std::size_t>(length), '\0');
    env->GetByteArrayRegion(
        pathBytes,
        0,
        length,
        reinterpret_cast<jbyte*>(path.data()));
    return path;
}

} // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_com_onyxmind_app_data_inference_LlamaJniBridge_nativeSelfTest(
    JNIEnv* env,
    jobject /* instance */) {
    if (env == nullptr) {
        return nullptr;
    }

    try {
        const std::string result = onyxmind::nativeSelfTest();
        // The self-test contains only ASCII version, commit and target identifiers.
        return env->NewStringUTF(result.c_str());
    } catch (const std::exception& error) {
        return reportFailure(env, error.what());
    } catch (...) {
        return reportFailure(env, "Unknown native self-test failure");
    }
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_onyxmind_app_data_inference_LlamaJniBridge_nativeLoadModel(
    JNIEnv* env,
    jobject /* instance */,
    jbyteArray pathBytes) {
    if (env == nullptr) {
        return 0;
    }

    try {
        const std::string path = readPath(env, pathBytes);
        if (env->ExceptionCheck()) {
            return 0;
        }
        const std::uint64_t handle = onyxmind::loadModel(path);
        return static_cast<jlong>(handle);
    } catch (const onyxmind::NativeModelError& error) {
        return reportModelFailure(env, error.code(), error.what());
    } catch (const std::bad_alloc&) {
        return reportModelFailure(
            env,
            allocationFailed,
            "Native memory allocation failed while loading the model");
    } catch (const std::exception&) {
        return reportModelFailure(
            env,
            unknownNativeError,
            "A native error occurred while loading the model");
    } catch (...) {
        return reportModelFailure(
            env,
            unknownNativeError,
            "An unknown native error occurred while loading the model");
    }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_onyxmind_app_data_inference_LlamaJniBridge_nativeUnloadModel(
    JNIEnv* /* env */,
    jobject /* instance */,
    jlong handle) {
    if (handle <= 0) {
        return JNI_FALSE;
    }
    return onyxmind::unloadModel(static_cast<std::uint64_t>(handle)) ? JNI_TRUE : JNI_FALSE;
}
