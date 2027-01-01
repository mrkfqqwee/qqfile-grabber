package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpaceGuardTest {

    private val mb = 1024L * 1024L

    @Test
    fun enoughSpace_returnsNull() {
        assertNull(SpaceGuard.check(availableBytes = 100 * mb, needBytes = 50 * mb))
        // 刚好等于「需要 + 安全余量」也算够
        assertNull(SpaceGuard.check(availableBytes = 50 * mb + SpaceGuard.SAFETY_BYTES, needBytes = 50 * mb))
        // 差 1 字节就不够
        assertTrue(SpaceGuard.check(availableBytes = 50 * mb + SpaceGuard.SAFETY_BYTES - 1, needBytes = 50 * mb) != null)
    }

    @Test
    fun insufficientSpace_returnsMessageWithSizes() {
        val msg = SpaceGuard.check(availableBytes = 40 * mb, needBytes = 50 * mb)
        assertTrue(msg != null)
        assertTrue(msg!!.contains("存储空间不足"))
        assertTrue(msg.contains(Formats.size(50 * mb)))
        assertTrue(msg.contains(Formats.size(SpaceGuard.SAFETY_BYTES)))
        assertTrue(msg.contains(Formats.size(40 * mb)))
    }

    @Test
    fun needZero_alwaysPasses() {
        assertNull(SpaceGuard.check(availableBytes = 0L, needBytes = 0L))
        assertNull(SpaceGuard.check(availableBytes = 0L, needBytes = -5L))
        assertNull(SpaceGuard.check(availableBytes = -100L, needBytes = 0L))
    }

    @Test
    fun customSafety_usedInCalculation() {
        // 安全余量 10MB：可用 60MB、要下 50MB → 够（默认 32MB 余量时要 82MB 才够，会判不够）
        assertNull(SpaceGuard.check(60 * mb, 50 * mb, safetyBytes = 10 * mb))
        assertTrue(SpaceGuard.check(60 * mb, 50 * mb) != null)
        assertEquals(32 * mb, SpaceGuard.SAFETY_BYTES)
        // 负数余量按 0 处理，不会把余量变成「倒贴」
        assertNull(SpaceGuard.check(50 * mb, 50 * mb, safetyBytes = -10 * mb))
        // 负数可用空间按 0 算：提示里不会出现负的可用大小
        val msg = SpaceGuard.check(availableBytes = -1L, needBytes = 1 * mb)
        assertTrue(msg != null)
        assertTrue(msg!!.contains(Formats.size(0L)))
    }
}
