package com.onyxmind.app

import com.onyxmind.app.data.inference.Utf8StreamingDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Utf8StreamingDecoderTest {
    @Test
    fun multibyteCharactersCanCrossEveryInputBoundary() {
        val decoder = Utf8StreamingDecoder()
        val encoded = "A€😀B".toByteArray(Charsets.UTF_8)
        val output = StringBuilder()

        for (byte in encoded) {
            val result = decoder.append(byteArrayOf(byte))
            assertFalse(result.isError)
            output.append(result.text)
        }
        val finished = decoder.finish(stopped = false)

        assertFalse(finished.isError)
        output.append(finished.text)
        assertEquals("A€😀B", output.toString())
    }

    @Test
    fun malformedInputRetainsTheValidPrefixAndReportsAnError() {
        val decoder = Utf8StreamingDecoder()

        val result = decoder.append(
            "valid".toByteArray(Charsets.UTF_8) + byteArrayOf(0xC0.toByte(), 0xAF.toByte()),
        )

        assertEquals("valid", result.text)
        assertTrue(result.isError)
    }

    @Test
    fun incompleteSequenceFailsAtNormalEndButNotAtExplicitStop() {
        val completed = Utf8StreamingDecoder()
        completed.append(byteArrayOf(0xF0.toByte(), 0x9F.toByte()))
        val completedResult = completed.finish(stopped = false)
        assertTrue(completedResult.isError)
        assertEquals("", completedResult.text)

        val stopped = Utf8StreamingDecoder()
        stopped.append(byteArrayOf(0xF0.toByte(), 0x9F.toByte()))
        val stoppedResult = stopped.finish(stopped = true)
        assertFalse(stoppedResult.isError)
        assertEquals("", stoppedResult.text)
    }

    @Test
    fun emptyInputAndCompleteAsciiPassThroughWithoutArtifacts() {
        val decoder = Utf8StreamingDecoder()

        assertEquals("", decoder.append(ByteArray(0)).text)
        assertEquals("Onyx", decoder.append("Onyx".toByteArray(Charsets.UTF_8)).text)
        val result = decoder.finish(stopped = false)

        assertFalse(result.isError)
        assertEquals("", result.text)
    }
}
