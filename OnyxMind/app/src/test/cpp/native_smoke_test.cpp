#include "onyxmind_generation.h"
#include "onyxmind_info.h"
#include "onyxmind_model.h"

#include <cstdint>
#include <filesystem>
#include <fstream>
#include <iostream>
#include <limits>
#include <string>
#include <utility>
#include <vector>

namespace {

bool contains(const std::string& value, const std::string& expectedPart) {
    return value.find(expectedPart) != std::string::npos;
}

bool selfTestMatchesPinnedTarget() {
    const std::string result = onyxmind::nativeSelfTest();
    std::cout << result << '\n';
    return contains(result, "llama.cpp=") &&
        contains(result, "commit=115deee8ecfbbacb1ab8a6137b62aac1f2f0724d") &&
        contains(result, "target=host-test") &&
        contains(result, "scope=library-linkage-only");
}

bool missingModelFailsWithoutCreatingAHandle() {
    const auto missingPath = std::filesystem::temp_directory_path() /
        "onyxmind-native-test-file-that-does-not-exist.gguf";
    std::error_code ignored;
    std::filesystem::remove(missingPath, ignored);

    try {
        const std::uint64_t unexpectedHandle = onyxmind::loadModel(missingPath.string());
        std::cerr << "A missing model unexpectedly produced handle " << unexpectedHandle << '\n';
        onyxmind::unloadModel(unexpectedHandle);
        return false;
    } catch (const onyxmind::NativeModelError& error) {
        return error.code() == static_cast<int>(onyxmind::NativeModelErrorCode::LoadFailed);
    }
}

bool invalidGgufFilesFailWithoutCreatingHandles() {
    const auto directory = std::filesystem::temp_directory_path();
    const auto cases = std::vector<std::pair<std::string, std::string>>{
        {"onyxmind-native-empty.gguf", ""},
        {"onyxmind-native-truncated.gguf", std::string("GGUF\x03\x00\x00\x00", 8)},
        {"onyxmind-native-corrupt.gguf", std::string(64, '\x5a')},
    };
    for (const auto& [name, contents] : cases) {
        const auto path = directory / name;
        {
            std::ofstream output(path, std::ios::binary | std::ios::trunc);
            output.write(contents.data(), static_cast<std::streamsize>(contents.size()));
            if (!output.good()) return false;
        }
        try {
            const auto unexpectedHandle = onyxmind::loadModel(path.string());
            std::cerr << "An invalid GGUF unexpectedly produced handle " << unexpectedHandle << '\n';
            onyxmind::unloadModel(unexpectedHandle);
            return false;
        } catch (const onyxmind::NativeModelError& error) {
            if (error.code() != static_cast<int>(onyxmind::NativeModelErrorCode::LoadFailed)) {
                return false;
            }
        }
        std::error_code ignored;
        std::filesystem::remove(path, ignored);
        if (onyxmind::activeModelCountForTest() != 0) return false;
    }
    return true;
}

bool invalidPathsAreRejectedBeforeLoading() {
    try {
        onyxmind::loadModel("");
        return false;
    } catch (const onyxmind::NativeModelError& error) {
        if (error.code() != static_cast<int>(onyxmind::NativeModelErrorCode::InvalidArgument)) {
            return false;
        }
    }

    try {
        onyxmind::loadModel(std::string("bad\0path", 8));
        return false;
    } catch (const onyxmind::NativeModelError& error) {
        return error.code() == static_cast<int>(onyxmind::NativeModelErrorCode::InvalidArgument);
    }
}

bool unknownGenerationHandlesFailSafely() {
    constexpr auto unknownHandle = static_cast<std::uint64_t>(
        std::numeric_limits<std::int64_t>::max());
    const onyxmind::NativeGenerationRequest request;

    try {
        onyxmind::startGeneration(unknownHandle, 1, request);
        return false;
    } catch (const onyxmind::NativeModelError& error) {
        if (error.code() != static_cast<int>(onyxmind::NativeModelErrorCode::InvalidArgument)) {
            return false;
        }
    }

    try {
        onyxmind::nextGeneration(unknownHandle, 1);
        return false;
    } catch (const onyxmind::NativeModelError& error) {
        if (error.code() != static_cast<int>(onyxmind::NativeModelErrorCode::GenerationNotFound)) {
            return false;
        }
    }

    return !onyxmind::stopGeneration(unknownHandle, 1) &&
        !onyxmind::stopGeneration(0, 1) &&
        !onyxmind::finishGeneration(0, 1) &&
        onyxmind::finishGeneration(unknownHandle, 1) &&
        onyxmind::finishGeneration(unknownHandle, 1);
}

} // namespace

int main() {
    try {
        const bool valid = selfTestMatchesPinnedTarget() &&
            onyxmind::activeModelCountForTest() == 0 &&
            missingModelFailsWithoutCreatingAHandle() &&
            invalidGgufFilesFailWithoutCreatingHandles() &&
            invalidPathsAreRejectedBeforeLoading() &&
            unknownGenerationHandlesFailSafely() &&
            onyxmind::activeModelCountForTest() == 0 &&
            !onyxmind::unloadModel(0) &&
            onyxmind::unloadModel(
                static_cast<std::uint64_t>(std::numeric_limits<std::int64_t>::max())) &&
            onyxmind::unloadModel(
                static_cast<std::uint64_t>(std::numeric_limits<std::int64_t>::max())) &&
            onyxmind::activeModelCountForTest() == 0;
        if (valid) {
            std::cout << "model-load-error-path=passed\n";
            std::cout << "generation-error-paths=passed\n";
            std::cout << "active-model-handles=0\n";
        }
        return valid ? 0 : 1;
    } catch (const std::exception& error) {
        std::cerr << error.what() << '\n';
        return 2;
    } catch (...) {
        std::cerr << "Unknown native smoke-test failure\n";
        return 3;
    }
}
