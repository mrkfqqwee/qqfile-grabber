package io.github.qqfilegrabber.core

/**
 * 下载限速的纯算术（v1.2.0）：按「已传字节数 × 1000 / 限速(字节/秒)」算出应花的时间，
 * 实际花的时间不够就补睡。限速 <= 0 或字节 <= 0 表示不限速。
 */
object RateLimit {
    /** 传了 [bytes] 字节，在 [rateBps] 字节/秒的限速下至少应花多少毫秒。 */
    fun minElapsedMs(bytes: Long, rateBps: Long): Long {
        if (rateBps <= 0L || bytes <= 0L) return 0L
        return bytes * 1000L / rateBps
    }

    /** 已经花了 [elapsedMs] 毫秒，按 [rateBps] 限速还要再等多少毫秒（不用等返回 0）。 */
    fun waitMs(elapsedMs: Long, bytes: Long, rateBps: Long): Long {
        val target = minElapsedMs(bytes, rateBps)
        if (target <= 0L) return 0L
        return (target - elapsedMs.coerceAtLeast(0L)).coerceAtLeast(0L)
    }
}
