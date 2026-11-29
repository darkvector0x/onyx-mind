package com.onyxmind.app.data.inference

import com.onyxmind.app.domain.inference.ChatRole
import com.onyxmind.app.domain.inference.GenerationRequest
import com.onyxmind.app.domain.inference.NativeGenerationStep
import com.onyxmind.app.domain.inference.NativeModelRuntime

internal object LlamaJniBridge : NativeModelRuntime {
    private val libraryLock = Any()

    @Volatile
    private var isLibraryLoaded = false

    fun selfTest(): String {
        ensureLibraryLoaded()
        return try {
            nativeSelfTest()
        } catch (error: UnsatisfiedLinkError) {
            throw nativeLibraryUnavailable(error)
        }
    }

    override fun loadModel(path: String): Long {
        ensureLibraryLoaded()
        return try {
            nativeLoadModel(path.toByteArray(Charsets.UTF_8))
        } catch (error: UnsatisfiedLinkError) {
            throw nativeLibraryUnavailable(error)
        }
    }

    override fun unloadModel(handle: Long): Boolean {
        ensureLibraryLoaded()
        return try {
            nativeUnloadModel(handle)
        } catch (error: UnsatisfiedLinkError) {
            throw nativeLibraryUnavailable(error)
        }
    }

    override fun startGeneration(
        handle: Long,
        generationId: Long,
        request: GenerationRequest,
    ): Int {
        ensureLibraryLoaded()
        return try {
            nativeStartGeneration(
                handle = handle,
                generationId = generationId,
                systemPrompt = request.systemPrompt?.toByteArray(Charsets.UTF_8),
                historyRoles = IntArray(request.history.size) { index ->
                    when (request.history[index].role) {
                        ChatRole.User -> 0
                        ChatRole.Assistant -> 1
                    }
                },
                historyContents = Array(request.history.size) { index ->
                    request.history[index].content.toByteArray(Charsets.UTF_8)
                },
                userMessage = request.userMessage.toByteArray(Charsets.UTF_8),
                contextLength = request.contextLength,
                maxTokens = request.maxTokens,
                temperature = request.temperature,
                topP = request.topP,
                seed = request.seed,
            )
        } catch (error: UnsatisfiedLinkError) {
            throw nativeLibraryUnavailable(error)
        }
    }

    override fun nextGeneration(handle: Long, generationId: Long): NativeGenerationStep {
        ensureLibraryLoaded()
        return try {
            nativeNextGeneration(handle, generationId)
        } catch (error: UnsatisfiedLinkError) {
            throw nativeLibraryUnavailable(error)
        }
    }

    override fun stopGeneration(handle: Long, generationId: Long): Boolean {
        ensureLibraryLoaded()
        return try {
            nativeStopGeneration(handle, generationId)
        } catch (error: UnsatisfiedLinkError) {
            throw nativeLibraryUnavailable(error)
        }
    }

    override fun finishGeneration(handle: Long, generationId: Long): Boolean {
        ensureLibraryLoaded()
        return try {
            nativeFinishGeneration(handle, generationId)
        } catch (error: UnsatisfiedLinkError) {
            throw nativeLibraryUnavailable(error)
        }
    }

    private fun ensureLibraryLoaded() {
        if (isLibraryLoaded) return
        synchronized(libraryLock) {
            if (isLibraryLoaded) return
            try {
                System.loadLibrary("onyxmind_native")
            } catch (error: UnsatisfiedLinkError) {
                throw nativeLibraryUnavailable(error)
            }
            isLibraryLoaded = true
        }
    }

    private fun nativeLibraryUnavailable(error: UnsatisfiedLinkError) = NativeModelException(
        code = NativeModelException.NATIVE_LIBRARY_UNAVAILABLE,
        message = "The Onyx Mind native library is unavailable",
    ).apply {
        initCause(error)
    }

    private external fun nativeSelfTest(): String

    private external fun nativeLoadModel(pathBytes: ByteArray): Long

    private external fun nativeUnloadModel(handle: Long): Boolean

    private external fun nativeStartGeneration(
        handle: Long,
        generationId: Long,
        systemPrompt: ByteArray?,
        historyRoles: IntArray,
        historyContents: Array<ByteArray>,
        userMessage: ByteArray,
        contextLength: Int,
        maxTokens: Int,
        temperature: Float,
        topP: Float,
        seed: Long,
    ): Int

    private external fun nativeNextGeneration(handle: Long, generationId: Long): NativeGenerationStep

    private external fun nativeStopGeneration(handle: Long, generationId: Long): Boolean

    private external fun nativeFinishGeneration(handle: Long, generationId: Long): Boolean
}
