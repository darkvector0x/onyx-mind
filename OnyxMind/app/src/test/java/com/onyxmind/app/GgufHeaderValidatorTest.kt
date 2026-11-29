package com.onyxmind.app

import com.onyxmind.app.domain.model.GgufHeaderValidator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GgufHeaderValidatorTest {
    @Test
    fun acceptsLittleEndianGgufVersionsOneToThree() {
        for (version in 1..3) {
            val header = byteArrayOf(
                'G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte(),
                version.toByte(), 0, 0, 0,
            )
            assertTrue(GgufHeaderValidator.hasSupportedHeader(header, 24L))
        }
    }

    @Test
    fun rejectsTruncatedWrongMagicAndUnsupportedHeaders() {
        val valid = byteArrayOf(
            'G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte(),
            3, 0, 0, 0,
        )
        assertFalse(GgufHeaderValidator.hasSupportedHeader(valid, 23L))
        assertFalse(GgufHeaderValidator.hasSupportedHeader(valid.copyOf(7), 24L))
        assertFalse(GgufHeaderValidator.hasSupportedHeader(valid.copyOf().also { it[0] = 0 }, 24L))
        assertFalse(GgufHeaderValidator.hasSupportedHeader(valid.copyOf().also { it[4] = 4 }, 24L))
    }
}
