package io.github.qqfilegrabber.core

/**
 * 下载前剩余空间检查（v1.2.0）：纯算术，不碰 Android，方便 JVM 单测。
 * 规则：要下的总量 needBytes 为 0 时直接放行（没有东西要下）；
 * 否则要求「可用空间 >= 要下的总量 + 安全余量」才算够，避免把手机存储写满。
 */
object SpaceGuard {
    /** 预留的安全余量：32 MB。 */
    const val SAFETY_BYTES: Long = 32L * 1024L * 1024L

    /**
     * @return 空间够返回 null；不够返回给用户看的提示文字（含需要多少、余量多少、可用多少）。
     */
    fun check(availableBytes: Long, needBytes: Long, safetyBytes: Long = SAFETY_BYTES): String? {
        if (needBytes <= 0L) return null
        val safe = safetyBytes.coerceAtLeast(0L)
        val have = availableBytes.coerceAtLeast(0L)
        if (have >= needBytes + safe) return null
        return "存储空间不足：需要 ${Formats.size(needBytes)}（另留 ${Formats.size(safe)} 余量），可用 ${Formats.size(have)}"
    }
}
