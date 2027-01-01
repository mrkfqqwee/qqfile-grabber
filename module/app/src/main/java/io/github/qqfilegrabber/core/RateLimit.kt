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

/**
 * 跨连接共享的限速账本（v1.2.1）：同一轮下载的所有并发连接共用一条时间线。
 * 之前每条连接各自计时、各自补睡，并发 2~4 时总速度能跑到限速的 2~4 倍；
 * 现在字节统一累加进这个账本，再按「累计字节 / 已花时间」算还要等多久，保证总速度不超过限速。
 * 第一次记入字节时才起表；[clock] 可注入，方便 JVM 单测。
 */
class SharedRateLimiter(
    private val rateBps: Long,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private var started = false
    private var startMs = 0L
    private var sentBytes = 0L

    /** 记入 [bytes] 字节（限速 <= 0 或 bytes <= 0 时不记账）。 */
    @Synchronized
    fun add(bytes: Long) {
        if (rateBps <= 0L || bytes <= 0L) return
        if (!started) {
            started = true
            startMs = clock()
        }
        sentBytes += bytes
    }

    /** 按目前累计字节和起表以来花掉的时间，还要等多少毫秒（不用等返回 0）。 */
    @Synchronized
    fun waitMs(): Long {
        if (rateBps <= 0L || !started || sentBytes <= 0L) return 0L
        return RateLimit.waitMs(clock() - startMs, sentBytes, rateBps)
    }
}
