#include "onyxmind_info.h"

#include "llama.h"

#include <stdexcept>
#include <string>

namespace onyxmind {

std::string nativeSelfTest() {
    const char* const rawVersion = llama_version();
    if (rawVersion == nullptr || rawVersion[0] == '\0') {
        throw std::runtime_error("llama.cpp returned an empty version");
    }

    const std::string version(rawVersion);
    const std::string commit(ONYXMIND_LLAMA_COMMIT);
    if (commit.size() != 40) {
        throw std::runtime_error("The pinned llama.cpp commit is invalid");
    }

    return "llama.cpp=" + version +
        "\ncommit=" + commit +
        "\ntarget=" + ONYXMIND_TARGET +
        "\nscope=library-linkage-only";
}

} // namespace onyxmind
