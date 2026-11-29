package com.onyxmind.app

import com.onyxmind.app.data.inference.LlamaJniBridge
import com.onyxmind.app.data.inference.NativeModelException
import com.onyxmind.app.domain.inference.GenerationRequest
import java.io.File
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LlamaJniBridgeTest {
    @Test
    fun selfTestLoadsThePinnedNativeLibraryWithoutLoadingAModel() {
        val result = LlamaJniBridge.selfTest()

        assertTrue(result.contains("llama.cpp="))
        assertTrue(result.contains("commit=115deee8ecfbbacb1ab8a6137b62aac1f2f0724d"))
        assertTrue(result.contains("target=arm64-v8a"))
        assertTrue(result.contains("scope=library-linkage-only"))
    }

    @Test
    fun missingModelReturnsTheRealNativeLoadFailure() {
        val missingModel = File(
            "/data/local/tmp/onyxmind-missing-${UUID.randomUUID()}.gguf",
        )

        val error = assertThrows(NativeModelException::class.java) {
            LlamaJniBridge.loadModel(missingModel.absolutePath)
        }

        assertEquals(NativeModelException.LOAD_FAILED, error.code)
    }

    @Test
    fun invalidAndUnknownUnloadHandlesAreSafe() {
        assertFalse(LlamaJniBridge.unloadModel(0L))
        assertTrue(LlamaJniBridge.unloadModel(Long.MAX_VALUE))
        assertTrue(LlamaJniBridge.unloadModel(Long.MAX_VALUE))
    }

    @Test
    fun unknownGenerationHandlesFailWithoutAPhysicalModel() {
        val request = GenerationRequest(
            systemPrompt = "System",
            history = emptyList(),
            userMessage = "Question",
            contextLength = 512,
            maxTokens = 32,
            temperature = 0.0F,
            topP = 1.0F,
            seed = 1L,
        )

        val startError = assertThrows(NativeModelException::class.java) {
            LlamaJniBridge.startGeneration(Long.MAX_VALUE, 1L, request)
        }
        assertEquals(NativeModelException.INVALID_ARGUMENT, startError.code)

        val nextError = assertThrows(NativeModelException::class.java) {
            LlamaJniBridge.nextGeneration(Long.MAX_VALUE, 1L)
        }
        assertEquals(NativeModelException.GENERATION_NOT_FOUND, nextError.code)

        assertFalse(LlamaJniBridge.stopGeneration(Long.MAX_VALUE, 1L))
        assertTrue(LlamaJniBridge.finishGeneration(Long.MAX_VALUE, 1L))
        assertTrue(LlamaJniBridge.finishGeneration(Long.MAX_VALUE, 1L))
        assertFalse(LlamaJniBridge.finishGeneration(0L, 1L))
    }
}
