package com.onyxmind.app.domain.model

import kotlin.math.ceil

data class TransferMeasurement(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val bytesPerSecond: Long? = null,
    val estimatedRemainingSeconds: Long? = null,
)

class TransferProgressTracker(
    private val totalBytes: Long,
    private val windowNanos: Long = 10_000_000_000L,
    private val emissionIntervalNanos: Long = 500_000_000L,
) {
    private data class Sample(val atNanos: Long, val downloadedBytes: Long)

    private val samples = ArrayDeque<Sample>()
    private var lastEmissionAtNanos: Long? = null

    init {
        require(totalBytes > 0L)
        require(windowNanos > 0L && emissionIntervalNanos > 0L)
    }

    fun record(
        downloadedBytes: Long,
        nowNanos: Long,
        force: Boolean = false,
    ): TransferMeasurement? {
        require(downloadedBytes in 0L..totalBytes)
        require(samples.lastOrNull()?.let { nowNanos >= it.atNanos } != false) {
            "Time must be monotonic"
        }
        samples.addLast(Sample(nowNanos, downloadedBytes))
        while (
            samples.size > 1 &&
            nowNanos - samples[1].atNanos > windowNanos
        ) {
            samples.removeFirst()
        }

        val lastEmission = lastEmissionAtNanos
        if (!force && lastEmission != null && nowNanos - lastEmission < emissionIntervalNanos) {
            return null
        }
        lastEmissionAtNanos = nowNanos

        val first = samples.first()
        val elapsedNanos = nowNanos - first.atNanos
        val transferredBytes = downloadedBytes - first.downloadedBytes
        val speed = if (elapsedNanos >= emissionIntervalNanos && transferredBytes > 0L) {
            (transferredBytes.toDouble() * 1_000_000_000.0 / elapsedNanos).toLong()
                .takeIf { it > 0L }
        } else {
            null
        }
        val remainingBytes = totalBytes - downloadedBytes
        val eta = speed?.let {
            if (remainingBytes == 0L) 0L else ceil(remainingBytes.toDouble() / it).toLong()
        }
        return TransferMeasurement(downloadedBytes, totalBytes, speed, eta)
    }
}
