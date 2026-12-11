package com.floating.clock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class NtpTimestampTest {
    @Test
    fun writeAndReadTimeStampRoundTripIsMillisecondAccurate() {
        val sampleTimeMs = 1796544078123L
        val buffer = ByteArray(48)
        NtpTimeSyncManager.writeTimeStamp(buffer, 40, sampleTimeMs)
        val decodedMs = NtpTimeSyncManager.readTimeStamp(buffer, 40)

        // 32-bit fractional second truncation is <= 1ms
        assertTrue(
            "Expected decoded timestamp within 1ms of $sampleTimeMs, got $decodedMs",
            abs(decodedMs - sampleTimeMs) <= 1L
        )
    }

    @Test
    fun zeroTimestampReadsAsZero() {
        val buffer = ByteArray(48)
        assertEquals(0L, NtpTimeSyncManager.readTimeStamp(buffer, 32))
    }
}
