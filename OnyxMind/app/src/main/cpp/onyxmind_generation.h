#pragma once

#include <cstdint>
#include <memory>
#include <optional>
#include <string>
#include <vector>

struct llama_model;

namespace onyxmind {

struct NativeHistoryMessage {
    int role = 0;
    std::string content;
};

struct NativeGenerationRequest {
    std::optional<std::string> systemPrompt;
    std::vector<NativeHistoryMessage> history;
    std::string userMessage;
    std::int32_t contextLength = 0;
    std::int32_t maxTokens = 0;
    float temperature = 0.0F;
    float topP = 1.0F;
    std::uint32_t seed = 0xFFFFFFFFU;
};

struct NativeGenerationStart {
    std::int32_t removedHistoryMessages = 0;
};

struct NativeGenerationStep {
    enum class Status : std::int32_t {
        Text = 0,
        Completed = 1,
        Stopped = 2,
    };

    Status status = Status::Stopped;
    std::vector<std::uint8_t> bytes;
};

class NativeGenerationSession {
public:
    NativeGenerationSession(
        llama_model* model,
        std::uint64_t generationId,
        const NativeGenerationRequest& request);
    ~NativeGenerationSession();

    NativeGenerationSession(const NativeGenerationSession&) = delete;
    NativeGenerationSession& operator=(const NativeGenerationSession&) = delete;
    NativeGenerationSession(NativeGenerationSession&&) = delete;
    NativeGenerationSession& operator=(NativeGenerationSession&&) = delete;

    void prefill();
    NativeGenerationStep next();
    void requestStop() noexcept;
    std::uint64_t generationId() const noexcept;
    std::int32_t removedHistoryMessages() const noexcept;

private:
    struct Impl;
    std::unique_ptr<Impl> impl_;
};

NativeGenerationStart startGeneration(
    std::uint64_t modelHandle,
    std::uint64_t generationId,
    const NativeGenerationRequest& request);
NativeGenerationStep nextGeneration(std::uint64_t modelHandle, std::uint64_t generationId);
bool stopGeneration(std::uint64_t modelHandle, std::uint64_t generationId) noexcept;
bool finishGeneration(std::uint64_t modelHandle, std::uint64_t generationId) noexcept;

} // namespace onyxmind
