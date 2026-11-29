package com.onyxmind.app.data.inference

class NativeModelException(
    val code: Int,
    message: String,
) : RuntimeException(message) {
    companion object {
        const val NATIVE_LIBRARY_UNAVAILABLE = 1
        const val INVALID_ARGUMENT = 2
        const val LOAD_FAILED = 3
        const val ALLOCATION_FAILED = 4
        const val UNKNOWN_NATIVE_ERROR = 5
        const val GENERATION_IN_PROGRESS = 6
        const val GENERATION_NOT_FOUND = 7
        const val CHAT_TEMPLATE_UNAVAILABLE = 8
        const val CONTEXT_OVERFLOW = 9
        const val TOKENIZATION_FAILED = 10
        const val GENERATION_FAILED = 11
    }
}
