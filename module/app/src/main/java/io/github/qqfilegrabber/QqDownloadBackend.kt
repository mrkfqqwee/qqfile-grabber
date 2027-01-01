package io.github.qqfilegrabber

import io.github.qqfilegrabber.core.DownloadBackend
import io.github.qqfilegrabber.core.DownloadSource
import io.github.qqfilegrabber.core.DownloadTask
import io.github.qqfilegrabber.core.FetchResult
import io.github.qqfilegrabber.core.ResolveResult
import io.github.qqfilegrabber.core.SharedRateLimiter
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * QQ 侧下载实现：
 * - resolve：OIDB 0x6d6_2 取下载地址/ip/dns/cookie；
 * - fetch：HTTP(S) GET（UA TroopFile，Cookie FTN5K=hex），写 .part，支持 Range 断点续传，
 *   校验最终大小；取消时立即返回（下次可续传）。
 */
class QqDownloadBackend(
    private val api: GroupFileApi,
    private val defaultGroupCode: Long,
    /** 下载限速：字节/秒（v1.2.0；0 = 不限速）。 */
    private val speedLimitBps: Long = 0L,
) : DownloadBackend {

    /** v1.2.1：限速账本由本 backend 的所有并发连接共享（一条时间线），总速度不超过限速。 */
    private val limiter: SharedRateLimiter? =
        if (speedLimitBps > 0L) SharedRateLimiter(speedLimitBps) else null

    override fun resolve(task: DownloadTask): ResolveResult {
        // 多群抓取：每个文件用自己所属的群号取下载地址；老数据没带群号就退回默认群
        val groupCode = if (task.match.groupCode > 0L) task.match.groupCode else defaultGroupCode
        val info = api.downloadInfo(groupCode, task.match.busId, task.match.fileId)
            ?: return ResolveResult.Fail("获取下载地址失败（OIDB 0x6d6_2 无响应）")
        if (info.retCode != 0) {
            return ResolveResult.Fail("获取下载地址失败 ret=${info.retCode} ${info.retMsg.take(80)}")
        }
        if (info.downloadUrlHex.isBlank()) return ResolveResult.Fail("下载地址为空")
        return ResolveResult.Ok(info)
    }

    override fun fetch(
        source: DownloadSource,
        part: File,
        expectedSize: Long,
        task: DownloadTask,
        isCancelled: () -> Boolean,
        onBytes: (Long) -> Unit,
    ): FetchResult {
        var conn: HttpURLConnection? = null
        try {
            if (isCancelled()) return FetchResult.Cancelled
            val existing = if (part.isFile) part.length() else 0L
            if (expectedSize > 0 && existing == expectedSize) {
                // 上次已经下满的 .part 直接复用：把在盘字节补记进进度
                if (existing > 0) onBytes(existing)
                return FetchResult.Ok
            }

            var offset = 0L
            var append = false
            if (existing in 1 until expectedSize) {
                offset = existing
                append = true
                // 续传：先把已有的 .part 字节记进进度（之前失败的尝试会被 DownloadQueue 回滚，这里重新补上）
                onBytes(existing)
            }
            conn = (URL(source.url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                useCaches = false
                for ((k, v) in source.headers) setRequestProperty(k, v)
                if (append) setRequestProperty("Range", "bytes=$offset-")
            }
            val code = conn.responseCode
            when {
                code == 206 && append -> {
                    // 服务器接受 Range，接着写
                }
                code == 200 -> {
                    // 服务器忽略了 Range、从头发整个文件：.part 会被覆盖，把刚才记的续传基数扣回
                    if (append && existing > 0) onBytes(-existing)
                    offset = 0L
                    append = false
                }
                code == 416 && append -> {
                    // 分片长度异常（服务器认为 Range 越界）：删掉重下，扣回续传基数
                    runCatching { part.delete() }
                    if (existing > 0) onBytes(-existing)
                    return FetchResult.Fail("HTTP 416，已重置分片")
                }
                else -> {
                    return FetchResult.Fail("HTTP $code")
                }
            }

            FileOutputStream(part, append).use { out ->
                conn.inputStream.use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        if (isCancelled()) return FetchResult.Cancelled
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        onBytes(n.toLong())
                        // v1.2.1 下载限速：所有并发连接共用一个账本（之前每条连接各自计时，并发 2~4 时总速度能到 N 倍限速）
                        val lim = limiter
                        if (lim != null) {
                            lim.add(n.toLong())
                            while (true) {
                                if (isCancelled()) return FetchResult.Cancelled
                                val wait = lim.waitMs()
                                if (wait <= 0L) break
                                try {
                                    // 分段睡（最多 200ms 一段），睡的过程里随时能响应取消
                                    Thread.sleep(minOf(wait, 200L))
                                } catch (_: InterruptedException) {
                                    Thread.currentThread().interrupt()
                                    return FetchResult.Cancelled
                                }
                            }
                        }
                    }
                    out.flush()
                }
            }
            val size = part.length()
            if (expectedSize > 0 && size != expectedSize) {
                return FetchResult.Fail("大小不符（得到 $size，期望 $expectedSize）")
            }
            return FetchResult.Ok
        } catch (t: Throwable) {
            return FetchResult.Fail("${t.javaClass.simpleName}: ${t.message}")
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}
