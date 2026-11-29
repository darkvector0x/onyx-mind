package com.onyxmind.app.data.inference

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

internal data class Utf8DecodeResult(
    val text: String,
    val isError: Boolean = false,
)

internal class Utf8StreamingDecoder {
    private val decoder = StandardCharsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
    private var pending = ByteArray(0)

    fun append(bytes: ByteArray): Utf8DecodeResult {
        val input = ByteArray(pending.size + bytes.size)
        pending.copyInto(input)
        bytes.copyInto(input, pending.size)
        pending = ByteArray(0)
        return decode(input, endOfInput = false, discardIncomplete = false)
    }

    fun finish(stopped: Boolean): Utf8DecodeResult {
        val input = pending
        pending = ByteArray(0)
        return decode(input, endOfInput = true, discardIncomplete = stopped)
    }

    private fun decode(
        bytes: ByteArray,
        endOfInput: Boolean,
        discardIncomplete: Boolean,
    ): Utf8DecodeResult {
        if (bytes.isEmpty() && !endOfInput) return Utf8DecodeResult("")

        val input = ByteBuffer.wrap(bytes)
        val output = CharBuffer.allocate(
            (bytes.size * decoder.maxCharsPerByte()).toInt().coerceAtLeast(16) + 16,
        )
        val text = StringBuilder()
        while (true) {
            val result = decoder.decode(input, output, endOfInput)
            output.flip()
            text.append(output)
            output.clear()
            when {
                result.isOverflow -> continue
                result.isError -> {
                    // finish(stopped=true) only receives bytes that were already accepted
                    // as an incomplete sequence by a previous non-final decode pass.
                    val discardStoppedFragment = endOfInput && discardIncomplete
                    return Utf8DecodeResult(
                        text.toString(),
                        isError = !discardStoppedFragment,
                    )
                }
                result.isUnderflow && input.hasRemaining() -> {
                    if (endOfInput) {
                        return Utf8DecodeResult(
                            text.toString(),
                            isError = !discardIncomplete,
                        )
                    }
                    pending = ByteArray(input.remaining()).also { input.get(it) }
                }
            }
            return Utf8DecodeResult(text.toString())
        }
    }
}
