package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Test

class RateLimitTest {

    @Test
    fun minElapsedMs_basic() {
        assertEquals(0L, RateLimit.minElapsedMs(0L, 102_400L))
        assertEquals(0L, RateLimit.minElapsedMs(1000L, 0L))
        assertEquals(0L, RateLimit.minElapsedMs(1000L, -5L))
        // 100 KB/s = 102400 B/s：传 102400 字节至少 1000ms
        assertEquals(1000L, RateLimit.minElapsedMs(102_400L, 102_400L))
        assertEquals(500L, RateLimit.minElapsedMs(51_200L, 102_400L))
        assertEquals(250L, RateLimit.minElapsedMs(64_000L, 256_000L))
    }

    @Test
    fun waitMs_returnsRemainingOrZero() {
        assertEquals(0L, RateLimit.waitMs(600L, 51_200L, 102_400L))
        assertEquals(0L, RateLimit.waitMs(500L, 51_200L, 102_400L))
        assertEquals(200L, RateLimit.waitMs(300L, 51_200L, 102_400L))
        assertEquals(0L, RateLimit.waitMs(-50L, 0L, 102_400L))
        // 不限速：永不等待
        assertEquals(0L, RateLimit.waitMs(0L, 999_999L, 0L))
    }

    @Test
    fun hugeBytes_noOverflow() {
        // 64KB 缓冲在 1 KB/s 限速下：应等 64000ms（不会溢出成负数）
        assertEquals(64_000L, RateLimit.minElapsedMs(65_536L, 1024L))
        assertEquals(64_000L, RateLimit.waitMs(0L, 65_536L, 1024L))
    }
}
