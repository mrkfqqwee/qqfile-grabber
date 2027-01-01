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

    // ---------- 跨连接共享限速账本（v1.2.1） ----------

    @Test
    fun sharedLimiter_sumsBytesAcrossConnectionsOnOneTimeline() {
        var now = 5_000L
        val lim = SharedRateLimiter(1_000L) { now }
        // 还没记入字节：不用等
        assertEquals(0L, lim.waitMs())
        // 连接 A 记入 1000 字节 → 起表；1 KB/s 下要 1000ms
        lim.add(1_000L)
        assertEquals(1_000L, lim.waitMs())
        // 过了 300ms：还差 700ms
        now += 300L
        assertEquals(700L, lim.waitMs())
        // 连接 B 也记入 500 字节（同一账本累计 1500 字节）→ 目标 1500ms，已过 300ms，还差 1200ms
        lim.add(500L)
        assertEquals(1_200L, lim.waitMs())
        // 时间到了 → 不用等
        now += 1_200L
        assertEquals(0L, lim.waitMs())
        // 限速 <= 0 / 非正字节：不记账、不等待
        val off = SharedRateLimiter(0L) { now }
        off.add(1_000_000L)
        assertEquals(0L, off.waitMs())
        lim.add(0L)
        lim.add(-100L)
        assertEquals(0L, lim.waitMs())
    }
}
