package com.onyxmind.app.domain.model

object GgufHeaderValidator {
    const val MINIMUM_HEADER_BYTES = 24L

    private val magic = byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte())
    private val supportedVersions = setOf(1L, 2L, 3L)

    fun hasSupportedHeader(header: ByteArray, fileLength: Long): Boolean {
        if (fileLength < MINIMUM_HEADER_BYTES || header.size < 8) return false
        if (!header.copyOfRange(0, 4).contentEquals(magic)) return false

        val version = (0 until 4).fold(0L) { value, index ->
            value or ((header[4 + index].toLong() and 0xffL) shl (index * 8))
        }
        return version in supportedVersions
    }
}
