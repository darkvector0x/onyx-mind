#include <jni.h>

#include "onyxmind_generation.h"
#include "onyxmind_model.h"

#include <cstdint>
#include <exception>
#include <limits>
#include <new>
#include <string>
#include <vector>

namespace {

constexpr int allocationFailed = 4;
constexpr int unknownNativeError = 5;

jlong reportGenerationFailure(JNIEnv* env, int code, const char* message) noexcept {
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

jlong reportCaughtFailure(JNIEnv* env, const char* operation) noexcept {
    try {
        throw;
    } catch (const onyxmind::NativeModelError& error) {
        return reportGenerationFailure(env, error.code(), error.what());
    } catch (const std::bad_alloc&) {
        (void)operation;
        return reportGenerationFailure(
            env,
            allocationFailed,
            "Native memory allocation failed during generation");
    } catch (const std::exception&) {
        (void)operation;
        return reportGenerationFailure(
            env,
            unknownNativeError,
            "A native error occurred during generation");
    } catch (...) {
        (void)operation;
        return reportGenerationFailure(
            env,
            unknownNativeError,
            "An unknown native error occurred during generation");
    }
}

std::string readUtf8(JNIEnv* env, jbyteArray bytes, const char* fieldName, bool allowEmpty = true) {
    if (bytes == nullptr) {
        throw onyxmind::NativeModelError(
            onyxmind::NativeModelErrorCode::InvalidArgument,
            std::string(fieldName) + " is missing");
    }
    const jsize length = env->GetArrayLength(bytes);
    if ((!allowEmpty && length <= 0) || length < 0) {
        throw onyxmind::NativeModelError(
            onyxmind::NativeModelErrorCode::InvalidArgument,
            std::string(fieldName) + " has an invalid length");
    }

    std::string value(static_cast<std::size_t>(length), '\0');
    if (length > 0) {
        env->GetByteArrayRegion(
            bytes,
            0,
            length,
            reinterpret_cast<jbyte*>(value.data()));
    }
    return value;
}

std::vector<onyxmind::NativeHistoryMessage> readHistory(
    JNIEnv* env,
    jintArray roles,
    jobjectArray contents) {
    if (roles == nullptr || contents == nullptr) {
        throw onyxmind::NativeModelError(
            onyxmind::NativeModelErrorCode::InvalidArgument,
            "The generation history is missing");
    }
    const jsize roleCount = env->GetArrayLength(roles);
    const jsize contentCount = env->GetArrayLength(contents);
    if (roleCount != contentCount) {
        throw onyxmind::NativeModelError(
            onyxmind::NativeModelErrorCode::InvalidArgument,
            "The generation history roles and contents differ in length");
    }

    std::vector<jint> roleValues(static_cast<std::size_t>(roleCount));
    if (roleCount > 0) {
        env->GetIntArrayRegion(roles, 0, roleCount, roleValues.data());
    }

    std::vector<onyxmind::NativeHistoryMessage> history;
    history.reserve(static_cast<std::size_t>(roleCount));
    for (jsize index = 0; index < roleCount; ++index) {
        auto content = static_cast<jbyteArray>(env->GetObjectArrayElement(contents, index));
        if (content == nullptr) {
            throw onyxmind::NativeModelError(
                onyxmind::NativeModelErrorCode::InvalidArgument,
                "A generation history message is missing");
        }
        try {
            std::string text = readUtf8(env, content, "A generation history message");
            env->DeleteLocalRef(content);
            history.push_back({static_cast<int>(roleValues[index]), std::move(text)});
        } catch (...) {
            env->DeleteLocalRef(content);
            throw;
        }
    }
    return history;
}

onyxmind::NativeGenerationRequest readRequest(
    JNIEnv* env,
    jbyteArray systemPrompt,
    jintArray historyRoles,
    jobjectArray historyContents,
    jbyteArray userMessage,
    jint contextLength,
    jint maxTokens,
    jfloat temperature,
    jfloat topP,
    jlong seed) {
    if (seed < 0 || static_cast<std::uint64_t>(seed) > std::numeric_limits<std::uint32_t>::max()) {
        throw onyxmind::NativeModelError(
            onyxmind::NativeModelErrorCode::InvalidArgument,
            "The generation seed is outside the uint32 range");
    }

    onyxmind::NativeGenerationRequest request;
    if (systemPrompt != nullptr) {
        request.systemPrompt = readUtf8(env, systemPrompt, "The system prompt");
    }
    request.history = readHistory(env, historyRoles, historyContents);
    request.userMessage = readUtf8(env, userMessage, "The user message");
    request.contextLength = contextLength;
    request.maxTokens = maxTokens;
    request.temperature = temperature;
    request.topP = topP;
    request.seed = static_cast<std::uint32_t>(seed);
    return request;
}

jobject createGenerationStep(JNIEnv* env, const onyxmind::NativeGenerationStep& step) {
    if (step.bytes.size() > static_cast<std::size_t>(std::numeric_limits<jsize>::max())) {
        reportGenerationFailure(env, unknownNativeError, "The native token piece is too large");
        return nullptr;
    }

    jclass stepClass = env->FindClass("com/onyxmind/app/domain/inference/NativeGenerationStep");
    if (stepClass == nullptr) {
        return nullptr;
    }
    jmethodID constructor = env->GetMethodID(stepClass, "<init>", "(I[B)V");
    const jsize byteCount = static_cast<jsize>(step.bytes.size());
    jbyteArray bytes = env->NewByteArray(byteCount);
    if (constructor == nullptr || bytes == nullptr) {
        env->DeleteLocalRef(stepClass);
        return nullptr;
    }
    if (byteCount > 0) {
        env->SetByteArrayRegion(
            bytes,
            0,
            byteCount,
            reinterpret_cast<const jbyte*>(step.bytes.data()));
    }
    jobject result = env->NewObject(
        stepClass,
        constructor,
        static_cast<jint>(step.status),
        bytes);
    env->DeleteLocalRef(bytes);
    env->DeleteLocalRef(stepClass);
    return result;
}

} // namespace

extern "C" JNIEXPORT jint JNICALL
Java_com_onyxmind_app_data_inference_LlamaJniBridge_nativeStartGeneration(
    JNIEnv* env,
    jobject /* instance */,
    jlong handle,
    jlong generationId,
    jbyteArray systemPrompt,
    jintArray historyRoles,
    jobjectArray historyContents,
    jbyteArray userMessage,
    jint contextLength,
    jint maxTokens,
    jfloat temperature,
    jfloat topP,
    jlong seed) {
    if (env == nullptr || handle <= 0 || generationId <= 0) {
        reportGenerationFailure(
            env,
            static_cast<int>(onyxmind::NativeModelErrorCode::InvalidArgument),
            "The model handle or generation ID is invalid");
        return 0;
    }
    try {
        const auto request = readRequest(
            env,
            systemPrompt,
            historyRoles,
            historyContents,
            userMessage,
            contextLength,
            maxTokens,
            temperature,
            topP,
            seed);
        if (env->ExceptionCheck()) {
            return 0;
        }
        return onyxmind::startGeneration(
                   static_cast<std::uint64_t>(handle),
                   static_cast<std::uint64_t>(generationId),
                   request)
            .removedHistoryMessages;
    } catch (...) {
        return static_cast<jint>(reportCaughtFailure(env, "start"));
    }
}

extern "C" JNIEXPORT jobject JNICALL
Java_com_onyxmind_app_data_inference_LlamaJniBridge_nativeNextGeneration(
    JNIEnv* env,
    jobject /* instance */,
    jlong handle,
    jlong generationId) {
    if (env == nullptr || handle <= 0 || generationId <= 0) {
        reportGenerationFailure(
            env,
            static_cast<int>(onyxmind::NativeModelErrorCode::GenerationNotFound),
            "The native generation is unknown");
        return nullptr;
    }
    try {
        const auto step = onyxmind::nextGeneration(
            static_cast<std::uint64_t>(handle),
            static_cast<std::uint64_t>(generationId));
        return createGenerationStep(env, step);
    } catch (...) {
        reportCaughtFailure(env, "next");
        return nullptr;
    }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_onyxmind_app_data_inference_LlamaJniBridge_nativeStopGeneration(
    JNIEnv* env,
    jobject /* instance */,
    jlong handle,
    jlong generationId) {
    if (handle <= 0 || generationId <= 0) {
        return JNI_FALSE;
    }
    try {
        return onyxmind::stopGeneration(
                   static_cast<std::uint64_t>(handle),
                   static_cast<std::uint64_t>(generationId))
            ? JNI_TRUE
            : JNI_FALSE;
    } catch (...) {
        reportCaughtFailure(env, "stop");
        return JNI_FALSE;
    }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_onyxmind_app_data_inference_LlamaJniBridge_nativeFinishGeneration(
    JNIEnv* env,
    jobject /* instance */,
    jlong handle,
    jlong generationId) {
    if (handle <= 0 || generationId <= 0) {
        return JNI_FALSE;
    }
    try {
        return onyxmind::finishGeneration(
                   static_cast<std::uint64_t>(handle),
                   static_cast<std::uint64_t>(generationId))
            ? JNI_TRUE
            : JNI_FALSE;
    } catch (...) {
        reportCaughtFailure(env, "finish");
        return JNI_FALSE;
    }
}
