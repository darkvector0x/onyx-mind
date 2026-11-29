#include "onyxmind_generation.h"

#include "onyxmind_model.h"
#include "onyxmind_model_internal.h"

#include "llama.h"

#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstddef>
#include <cstdint>
#include <limits>
#include <memory>
#include <mutex>
#include <string>
#include <utility>
#include <vector>

namespace onyxmind {
namespace {

constexpr std::size_t initialTextBufferSize = 256;

void validateText(const std::string& text, const char* fieldName) {
    if (text.find('\0') != std::string::npos) {
        throw NativeModelError(
            NativeModelErrorCode::InvalidArgument,
            std::string(fieldName) + " contains a null byte");
    }
    if (text.size() > static_cast<std::size_t>(std::numeric_limits<std::int32_t>::max())) {
        throw NativeModelError(
            NativeModelErrorCode::InvalidArgument,
            std::string(fieldName) + " is too large");
    }
}

void validateRequest(const NativeGenerationRequest& request) {
    if (request.contextLength <= 0 || request.maxTokens <= 0 ||
        !std::isfinite(request.temperature) || request.temperature < 0.0F ||
        !std::isfinite(request.topP) || request.topP <= 0.0F || request.topP > 1.0F) {
        throw NativeModelError(
            NativeModelErrorCode::InvalidArgument,
            "The generation parameters are invalid");
    }
    if (request.systemPrompt.has_value()) {
        validateText(*request.systemPrompt, "The system prompt");
    }
    for (const auto& message : request.history) {
        if (message.role != 0 && message.role != 1) {
            throw NativeModelError(
                NativeModelErrorCode::InvalidArgument,
                "A history message has an unsupported role");
        }
        validateText(message.content, "A history message");
    }
    validateText(request.userMessage, "The user message");
}

std::vector<llama_chat_message> buildMessages(
    const NativeGenerationRequest& request,
    std::size_t historyStart) {
    std::vector<llama_chat_message> messages;
    messages.reserve(request.history.size() - historyStart + 2);
    if (request.systemPrompt.has_value()) {
        messages.push_back({"system", request.systemPrompt->c_str()});
    }
    for (std::size_t index = historyStart; index < request.history.size(); ++index) {
        const auto& message = request.history[index];
        messages.push_back({message.role == 0 ? "user" : "assistant", message.content.c_str()});
    }
    messages.push_back({"user", request.userMessage.c_str()});
    return messages;
}

std::string renderPrompt(
    const char* chatTemplate,
    const NativeGenerationRequest& request,
    std::size_t historyStart) {
    const auto messages = buildMessages(request, historyStart);
    const std::int32_t required = llama_chat_apply_template(
        chatTemplate,
        messages.data(),
        messages.size(),
        true,
        nullptr,
        0);
    if (required < 0) {
        throw NativeModelError(
            NativeModelErrorCode::ChatTemplateUnavailable,
            "The model chat template is not supported by the pinned llama.cpp version");
    }

    std::vector<char> buffer(static_cast<std::size_t>(required) + 1U, '\0');
    const std::int32_t written = llama_chat_apply_template(
        chatTemplate,
        messages.data(),
        messages.size(),
        true,
        buffer.data(),
        static_cast<std::int32_t>(buffer.size()));
    if (written < 0 || written > required) {
        throw NativeModelError(
            NativeModelErrorCode::ChatTemplateUnavailable,
            "The model chat template could not be rendered");
    }
    return std::string(buffer.data(), static_cast<std::size_t>(written));
}

std::vector<llama_token> tokenizePrompt(const llama_vocab* vocab, const std::string& prompt) {
    if (prompt.size() > static_cast<std::size_t>(std::numeric_limits<std::int32_t>::max() - 16)) {
        throw NativeModelError(
            NativeModelErrorCode::TokenizationFailed,
            "The rendered prompt is too large to tokenize");
    }

    std::vector<llama_token> tokens(std::max(
        initialTextBufferSize,
        static_cast<std::size_t>(prompt.size() + 16U)));
    for (int attempt = 0; attempt < 2; ++attempt) {
        const std::int32_t result = llama_tokenize(
            vocab,
            prompt.data(),
            static_cast<std::int32_t>(prompt.size()),
            tokens.data(),
            static_cast<std::int32_t>(tokens.size()),
            true,
            true);
        if (result >= 0) {
            tokens.resize(static_cast<std::size_t>(result));
            return tokens;
        }
        if (result == std::numeric_limits<std::int32_t>::min()) {
            break;
        }
        const std::size_t required = static_cast<std::size_t>(-result);
        if (required <= tokens.size()) {
            break;
        }
        tokens.resize(required);
    }
    throw NativeModelError(
        NativeModelErrorCode::TokenizationFailed,
        "The rendered prompt could not be tokenized");
}

struct PreparedPrompt {
    std::vector<llama_token> tokens;
    std::int32_t removedHistoryMessages = 0;
};

PreparedPrompt preparePrompt(
    const llama_model* model,
    const llama_vocab* vocab,
    const NativeGenerationRequest& request) {
    const char* chatTemplate = llama_model_chat_template(model, nullptr);
    if (chatTemplate == nullptr || *chatTemplate == '\0') {
        throw NativeModelError(
            NativeModelErrorCode::ChatTemplateUnavailable,
            "The selected GGUF model does not provide a default chat template");
    }

    for (std::size_t historyStart = 0;; ++historyStart) {
        const std::string prompt = renderPrompt(chatTemplate, request, historyStart);
        auto tokens = tokenizePrompt(vocab, prompt);
        const std::int64_t requiredContext = static_cast<std::int64_t>(tokens.size()) +
            static_cast<std::int64_t>(request.maxTokens);
        if (requiredContext <= request.contextLength) {
            if (tokens.empty()) {
                throw NativeModelError(
                    NativeModelErrorCode::TokenizationFailed,
                    "The rendered prompt contains no tokens");
            }
            return {
                std::move(tokens),
                static_cast<std::int32_t>(historyStart),
            };
        }
        if (historyStart >= request.history.size()) {
            throw NativeModelError(
                NativeModelErrorCode::ContextOverflow,
                "The system prompt, user message and requested output exceed the context");
        }
    }
}

llama_sampler* createSampler(const NativeGenerationRequest& request) {
    llama_sampler* chain = llama_sampler_chain_init(llama_sampler_chain_default_params());
    if (chain == nullptr) {
        throw NativeModelError(
            NativeModelErrorCode::GenerationFailed,
            "The native sampler chain could not be created");
    }

    try {
        if (request.temperature == 0.0F) {
            llama_sampler* greedy = llama_sampler_init_greedy();
            if (greedy == nullptr) {
                throw NativeModelError(
                    NativeModelErrorCode::GenerationFailed,
                    "The greedy sampler could not be created");
            }
            llama_sampler_chain_add(chain, greedy);
            return chain;
        }

        llama_sampler* topP = llama_sampler_init_top_p(request.topP, 1);
        if (topP == nullptr) {
            throw NativeModelError(
                NativeModelErrorCode::GenerationFailed,
                "The top-p sampler could not be created");
        }
        llama_sampler_chain_add(chain, topP);

        llama_sampler* temperature = llama_sampler_init_temp(request.temperature);
        if (temperature == nullptr) {
            throw NativeModelError(
                NativeModelErrorCode::GenerationFailed,
                "The temperature sampler could not be created");
        }
        llama_sampler_chain_add(chain, temperature);

        llama_sampler* distribution = llama_sampler_init_dist(request.seed);
        if (distribution == nullptr) {
            throw NativeModelError(
                NativeModelErrorCode::GenerationFailed,
                "The distribution sampler could not be created");
        }
        llama_sampler_chain_add(chain, distribution);
        return chain;
    } catch (...) {
        llama_sampler_free(chain);
        throw;
    }
}

} // namespace

struct NativeGenerationSession::Impl {
    Impl(
        llama_model* modelValue,
        std::uint64_t generationIdValue,
        const NativeGenerationRequest& requestValue)
        : model(modelValue), id(generationIdValue), request(requestValue) {
        validateRequest(request);
        vocab = llama_model_get_vocab(model);
        if (vocab == nullptr) {
            throw NativeModelError(
                NativeModelErrorCode::GenerationFailed,
                "The selected model does not expose a text vocabulary");
        }

        auto prepared = preparePrompt(model, vocab, request);
        promptTokens = std::move(prepared.tokens);
        removedMessages = prepared.removedHistoryMessages;

        llama_context_params params = llama_context_default_params();
        params.n_ctx = static_cast<std::uint32_t>(request.contextLength);
        params.n_batch = static_cast<std::uint32_t>(request.contextLength);
        params.n_ubatch = static_cast<std::uint32_t>(std::min(request.contextLength, 512));
        params.abort_callback = &abortCallback;
        params.abort_callback_data = this;
        context.reset(llama_init_from_model(model, params));
        if (context == nullptr) {
            throw NativeModelError(
                NativeModelErrorCode::GenerationFailed,
                "The native inference context could not be created");
        }

        batch.reset(llama_batch_ext_init(context.get()));
        if (batch == nullptr) {
            throw NativeModelError(
                NativeModelErrorCode::GenerationFailed,
                "The native inference batch could not be created");
        }
        sampler.reset(createSampler(request));
    }

    ~Impl() {
        // Required llama.cpp ownership order: batch, sampler, context, then model.
        batch.reset();
        sampler.reset();
        context.reset();
    }

    static bool abortCallback(void* data) {
        const auto* self = static_cast<const Impl*>(data);
        return self->stopRequested.load(std::memory_order_acquire);
    }

    void processBatch() {
        const std::int32_t result = llama_process(
            context.get(),
            LLAMA_PROCESS_TYPE_DECODE,
            batch.get());
        if (result == 0) {
            return;
        }
        if (result == 2) {
            stopped = true;
            return;
        }
        throw NativeModelError(
            NativeModelErrorCode::GenerationFailed,
            "llama.cpp failed to process the generation batch");
    }

    void prefill() {
        if (stopRequested.load(std::memory_order_acquire)) {
            stopped = true;
            return;
        }

        llama_batch_ext_clear(batch.get());
        for (std::size_t index = 0; index < promptTokens.size(); ++index) {
            const std::int32_t batchIndex = llama_batch_ext_add_token(
                batch.get(),
                0,
                promptTokens[index]);
            if (batchIndex < 0) {
                throw NativeModelError(
                    NativeModelErrorCode::GenerationFailed,
                    "The prompt token could not be added to the native batch");
            }
            const llama_pos position = static_cast<llama_pos>(index);
            if (!llama_batch_ext_set_pos(batch.get(), batchIndex, &position) ||
                !llama_batch_ext_set_output_logits(
                    batch.get(),
                    batchIndex,
                    index + 1U == promptTokens.size())) {
                throw NativeModelError(
                    NativeModelErrorCode::GenerationFailed,
                    "The native prompt batch could not be configured");
            }
        }
        processBatch();
    }

    NativeGenerationStep next() {
        if (stopped || stopRequested.load(std::memory_order_acquire)) {
            stopped = true;
            return {NativeGenerationStep::Status::Stopped, {}};
        }
        if (completed) {
            return {NativeGenerationStep::Status::Completed, {}};
        }

        if (hasPendingToken) {
            llama_batch_ext_clear(batch.get());
            const std::int32_t batchIndex = llama_batch_ext_add_token(batch.get(), 0, pendingToken);
            const llama_pos position = static_cast<llama_pos>(
                promptTokens.size() + static_cast<std::size_t>(generatedTokens) - 1U);
            if (batchIndex < 0 ||
                !llama_batch_ext_set_pos(batch.get(), batchIndex, &position) ||
                !llama_batch_ext_set_output_logits(batch.get(), batchIndex, true)) {
                throw NativeModelError(
                    NativeModelErrorCode::GenerationFailed,
                    "The generated token could not be added to the native batch");
            }
            hasPendingToken = false;
            processBatch();
            if (stopped) {
                return {NativeGenerationStep::Status::Stopped, {}};
            }
        }

        if (generatedTokens >= request.maxTokens) {
            completed = true;
            return {NativeGenerationStep::Status::Completed, {}};
        }

        const llama_token token = llama_sampler_sample(sampler.get(), context.get(), -1);
        if (token == LLAMA_TOKEN_NULL) {
            throw NativeModelError(
                NativeModelErrorCode::GenerationFailed,
                "The native sampler did not return a token");
        }
        if (llama_vocab_is_eog(vocab, token)) {
            completed = true;
            return {NativeGenerationStep::Status::Completed, {}};
        }

        std::vector<char> textBuffer(initialTextBufferSize, '\0');
        std::int32_t pieceLength = llama_token_to_piece(
            vocab,
            token,
            textBuffer.data(),
            static_cast<std::int32_t>(textBuffer.size()),
            0,
            true);
        if (pieceLength < 0) {
            if (pieceLength == std::numeric_limits<std::int32_t>::min()) {
                throw NativeModelError(
                    NativeModelErrorCode::GenerationFailed,
                    "The native token piece size overflowed");
            }
            textBuffer.resize(static_cast<std::size_t>(-pieceLength));
            pieceLength = llama_token_to_piece(
                vocab,
                token,
                textBuffer.data(),
                static_cast<std::int32_t>(textBuffer.size()),
                0,
                true);
        }
        if (pieceLength < 0) {
            throw NativeModelError(
                NativeModelErrorCode::GenerationFailed,
                "A generated token could not be converted to text bytes");
        }

        NativeGenerationStep step;
        step.status = NativeGenerationStep::Status::Text;
        step.bytes.reserve(static_cast<std::size_t>(pieceLength));
        for (std::int32_t index = 0; index < pieceLength; ++index) {
            step.bytes.push_back(static_cast<std::uint8_t>(textBuffer[index]));
        }
        ++generatedTokens;
        pendingToken = token;
        hasPendingToken = true;
        return step;
    }

    llama_model* model = nullptr;
    std::uint64_t id = 0;
    const llama_vocab* vocab = nullptr;
    NativeGenerationRequest request;
    std::unique_ptr<llama_context, decltype(&llama_free)> context{nullptr, &llama_free};
    std::unique_ptr<llama_sampler, decltype(&llama_sampler_free)> sampler{
        nullptr,
        &llama_sampler_free};
    std::unique_ptr<llama_batch_ext, decltype(&llama_batch_ext_free)> batch{
        nullptr,
        &llama_batch_ext_free};
    std::vector<llama_token> promptTokens;
    std::atomic<bool> stopRequested{false};
    std::int32_t removedMessages = 0;
    std::int32_t generatedTokens = 0;
    llama_token pendingToken = LLAMA_TOKEN_NULL;
    bool hasPendingToken = false;
    bool stopped = false;
    bool completed = false;
};

NativeGenerationSession::NativeGenerationSession(
    llama_model* model,
    std::uint64_t generationId,
    const NativeGenerationRequest& request)
    : impl_(std::make_unique<Impl>(model, generationId, request)) {}

NativeGenerationSession::~NativeGenerationSession() = default;

void NativeGenerationSession::prefill() {
    impl_->prefill();
}

NativeGenerationStep NativeGenerationSession::next() {
    return impl_->next();
}

void NativeGenerationSession::requestStop() noexcept {
    impl_->stopRequested.store(true, std::memory_order_release);
}

std::uint64_t NativeGenerationSession::generationId() const noexcept {
    return impl_->id;
}

std::int32_t NativeGenerationSession::removedHistoryMessages() const noexcept {
    return impl_->removedMessages;
}

NativeGenerationStart startGeneration(
    std::uint64_t modelHandle,
    std::uint64_t generationId,
    const NativeGenerationRequest& request) {
    if (modelHandle == 0 || generationId == 0 ||
        generationId > static_cast<std::uint64_t>(std::numeric_limits<std::int64_t>::max())) {
        throw NativeModelError(
            NativeModelErrorCode::InvalidArgument,
            "The model handle or generation ID is invalid");
    }
    const auto modelSession = findModelSession(modelHandle);
    if (modelSession == nullptr) {
        throw NativeModelError(
            NativeModelErrorCode::InvalidArgument,
            "The native model handle is unknown");
    }

    std::lock_guard<std::mutex> operationLock(modelSession->operationMutex);
    if (modelSession->unloadRequested.load(std::memory_order_acquire)) {
        throw NativeModelError(
            NativeModelErrorCode::GenerationNotFound,
            "The model is being unloaded");
    }
    {
        std::lock_guard<std::mutex> generationLock(modelSession->generationMutex);
        if (modelSession->generation != nullptr) {
            throw NativeModelError(
                NativeModelErrorCode::GenerationInProgress,
                "The model already has an active generation");
        }
    }

    // Preparation is completed before publishing the session. A stop received during
    // preparation is remembered by NativeModelSession and applied before prefill.
    auto generation = std::make_shared<NativeGenerationSession>(
        modelSession->model(),
        generationId,
        request);
    {
        std::lock_guard<std::mutex> generationLock(modelSession->generationMutex);
        modelSession->generation = generation;
    }
    const std::uint64_t pendingStop = modelSession->pendingStopGeneration.exchange(
        0,
        std::memory_order_acq_rel);
    if (pendingStop == generationId) {
        generation->requestStop();
    }

    try {
        generation->prefill();
    } catch (...) {
        std::lock_guard<std::mutex> generationLock(modelSession->generationMutex);
        if (modelSession->generation == generation) {
            modelSession->generation.reset();
        }
        throw;
    }
    return {generation->removedHistoryMessages()};
}

NativeGenerationStep nextGeneration(std::uint64_t modelHandle, std::uint64_t generationId) {
    if (modelHandle == 0 || generationId == 0) {
        throw NativeModelError(
            NativeModelErrorCode::GenerationNotFound,
            "The native generation is unknown");
    }
    const auto modelSession = findModelSession(modelHandle);
    if (modelSession == nullptr) {
        throw NativeModelError(
            NativeModelErrorCode::GenerationNotFound,
            "The native generation is unknown");
    }

    std::lock_guard<std::mutex> operationLock(modelSession->operationMutex);
    if (modelSession->unloadRequested.load(std::memory_order_acquire)) {
        throw NativeModelError(
            NativeModelErrorCode::GenerationNotFound,
            "The model is being unloaded");
    }
    std::shared_ptr<NativeGenerationSession> generation;
    {
        std::lock_guard<std::mutex> generationLock(modelSession->generationMutex);
        generation = modelSession->generation;
    }
    if (generation == nullptr || generation->generationId() != generationId) {
        throw NativeModelError(
            NativeModelErrorCode::GenerationNotFound,
            "The native generation is unknown or already finished");
    }
    return generation->next();
}

bool stopGeneration(std::uint64_t modelHandle, std::uint64_t generationId) noexcept {
    if (modelHandle == 0 || generationId == 0) {
        return false;
    }
    const auto modelSession = findModelSession(modelHandle);
    if (modelSession == nullptr) {
        return false;
    }

    {
        std::lock_guard<std::mutex> generationLock(modelSession->generationMutex);
        const auto& generation = modelSession->generation;
        if (generation != nullptr) {
            if (generation->generationId() != generationId) {
                return false;
            }
            // Do not retain a generation outside operationMutex: finish and unload could
            // otherwise free the model before this last generation reference is released.
            generation->requestStop();
            return true;
        }
    }

    // Start publishes the native session after preparation. Remember an early stop so
    // prefill sees it immediately instead of losing the request in that small interval.
    modelSession->pendingStopGeneration.store(generationId, std::memory_order_release);
    return true;
}

bool finishGeneration(std::uint64_t modelHandle, std::uint64_t generationId) noexcept {
    if (modelHandle == 0 || generationId == 0) {
        return false;
    }
    const auto modelSession = findModelSession(modelHandle);
    if (modelSession == nullptr) {
        return true;
    }

    std::lock_guard<std::mutex> operationLock(modelSession->operationMutex);
    std::lock_guard<std::mutex> generationLock(modelSession->generationMutex);
    // Finishing an old ID must never clear a newer native generation.
    if (modelSession->generation != nullptr &&
        modelSession->generation->generationId() == generationId) {
        modelSession->generation.reset();
    }
    return true;
}

} // namespace onyxmind
