#include "onyxmind_model.h"

#include "onyxmind_model_internal.h"

#include "llama.h"

#include <cstdint>
#include <limits>
#include <memory>
#include <mutex>
#include <string>
#include <unordered_map>
#include <utility>

namespace onyxmind {
namespace {

std::once_flag backendInitialization;
std::mutex registryMutex;
std::unordered_map<std::uint64_t, std::shared_ptr<NativeModelSession>> registry;
std::uint64_t nextHandle = 1;

} // namespace

NativeModelSession::NativeModelSession(const std::string& path) {
    llama_model_params params = llama_model_default_params();
    params.n_gpu_layers = 0;
    params.check_tensors = true;
    model_ = llama_model_load_from_file(path.c_str(), params);
    if (model_ == nullptr) {
        throw NativeModelError(
            NativeModelErrorCode::LoadFailed,
            "llama.cpp could not load the selected GGUF model");
    }
}

NativeModelSession::~NativeModelSession() {
    // A generation owns context, sampler and batch objects derived from this model.
    // The registry rejects unloading while one exists, so it is released first.
    generation.reset();
    if (model_ != nullptr) {
        llama_model_free(model_);
        model_ = nullptr;
    }
}

llama_model* NativeModelSession::model() const noexcept {
    return model_;
}

NativeModelError::NativeModelError(NativeModelErrorCode code, const std::string& message)
    : std::runtime_error(message), code_(static_cast<int>(code)) {}

int NativeModelError::code() const noexcept {
    return code_;
}

std::shared_ptr<NativeModelSession> findModelSession(std::uint64_t handle) noexcept {
    std::lock_guard<std::mutex> lock(registryMutex);
    const auto found = registry.find(handle);
    return found == registry.end() ? nullptr : found->second;
}

std::uint64_t loadModel(const std::string& path) {
    if (path.empty() || path.find('\0') != std::string::npos) {
        throw NativeModelError(
            NativeModelErrorCode::InvalidArgument,
            "The model path is empty or contains a null byte");
    }

    std::call_once(backendInitialization, []() {
        llama_backend_init();
    });
    auto session = std::make_shared<NativeModelSession>(path);

    std::lock_guard<std::mutex> lock(registryMutex);
    if (nextHandle == 0 ||
        nextHandle > static_cast<std::uint64_t>(std::numeric_limits<std::int64_t>::max())) {
        throw NativeModelError(
            NativeModelErrorCode::LoadFailed,
            "No native model handle is available");
    }
    const std::uint64_t handle = nextHandle++;
    registry.emplace(handle, std::move(session));
    return handle;
}

bool unloadModel(std::uint64_t handle) noexcept {
    if (handle == 0) {
        return false;
    }

    std::shared_ptr<NativeModelSession> session;
    {
        std::lock_guard<std::mutex> lock(registryMutex);
        const auto found = registry.find(handle);
        if (found == registry.end()) {
            return true;
        }
        session = found->second;
        session->unloadRequested.store(true, std::memory_order_release);
    }

    // Start/next/finish are serialized per model. Stop only sets an atomic flag and
    // deliberately does not wait for this lock while a CPU decode is running.
    std::lock_guard<std::mutex> operationLock(session->operationMutex);
    {
        std::lock_guard<std::mutex> generationLock(session->generationMutex);
        if (session->generation != nullptr) {
            session->unloadRequested.store(false, std::memory_order_release);
            return false;
        }
    }

    {
        std::lock_guard<std::mutex> lock(registryMutex);
        const auto found = registry.find(handle);
        if (found != registry.end() && found->second == session) {
            registry.erase(found);
        }
    }
    return true;
}

std::size_t activeModelCountForTest() noexcept {
    std::lock_guard<std::mutex> lock(registryMutex);
    return registry.size();
}

} // namespace onyxmind
