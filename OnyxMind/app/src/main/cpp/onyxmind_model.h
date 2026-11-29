#pragma once

#include <cstddef>
#include <cstdint>
#include <stdexcept>
#include <string>

namespace onyxmind {

enum class NativeModelErrorCode : int {
    InvalidArgument = 2,
    LoadFailed = 3,
    GenerationInProgress = 6,
    GenerationNotFound = 7,
    ChatTemplateUnavailable = 8,
    ContextOverflow = 9,
    TokenizationFailed = 10,
    GenerationFailed = 11,
};

class NativeModelError : public std::runtime_error {
public:
    NativeModelError(NativeModelErrorCode code, const std::string& message);

    int code() const noexcept;

private:
    int code_;
};

// Loads a CPU-only model and returns an opaque positive registry handle.
std::uint64_t loadModel(const std::string& path);

// Unknown positive handles are treated as already unloaded. Zero is invalid.
// A model with an active generation cannot be unloaded.
bool unloadModel(std::uint64_t handle) noexcept;

std::size_t activeModelCountForTest() noexcept;

} // namespace onyxmind
