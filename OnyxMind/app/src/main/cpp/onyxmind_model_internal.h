#pragma once

#include "onyxmind_generation.h"

#include <atomic>
#include <cstdint>
#include <memory>
#include <mutex>
#include <string>

struct llama_model;

namespace onyxmind {

class NativeModelSession {
public:
    explicit NativeModelSession(const std::string& path);
    ~NativeModelSession();

    NativeModelSession(const NativeModelSession&) = delete;
    NativeModelSession& operator=(const NativeModelSession&) = delete;
    NativeModelSession(NativeModelSession&&) = delete;
    NativeModelSession& operator=(NativeModelSession&&) = delete;

    llama_model* model() const noexcept;

    std::mutex operationMutex;
    std::mutex generationMutex;
    std::shared_ptr<NativeGenerationSession> generation;
    std::atomic<std::uint64_t> pendingStopGeneration{0};
    std::atomic<bool> unloadRequested{false};

private:
    llama_model* model_ = nullptr;
};

std::shared_ptr<NativeModelSession> findModelSession(std::uint64_t handle) noexcept;

} // namespace onyxmind
