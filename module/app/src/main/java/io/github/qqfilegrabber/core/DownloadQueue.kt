package io.github.qqfilegrabber.core

import java.io.File
import java.util.Collections
import java.util.LinkedHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/** 一个待下载任务：命中条目 + 相对保存目录 + 最终文件名（已清洗）。 */
data class DownloadTask(
    val match: MatchEntry,
    val relDir: String,
    val fileName: String,
)

sealed class ResolveResult {
    data class Ok(val info: DownloadInfo) : ResolveResult()
    data class Fail(val message: String) : ResolveResult()
}

sealed class FetchResult {
    object Ok : FetchResult()
    data class Fail(val message: String) : FetchResult()
    object Cancelled : FetchResult()
}

/**
 * 落盘抽象：QQ 侧有「直接写 Download 目录 / MediaStore / 应用外部目录」三种实现，
 * 单元测试用临时目录实现。
 */
interface FileSink {
    /** 最终文件是否已存在且完整（用于「跳过已下载」）。 */
    fun exists(task: DownloadTask): Boolean

    /** 临时的 .part 文件；返回 null 表示无法创建目录/文件。 */
    fun partFile(task: DownloadTask): File?

    /** 把 part 文件发布为最终文件（改名或写入 MediaStore）；成功返回 true。 */
    fun finalize(task: DownloadTask): Boolean

    /** 最终保存位置（给人看的路径）。 */
    fun finalPath(task: DownloadTask): String
}

interface DownloadBackend {
    /** 向 QQ 请求下载地址（OIDB 0x6d6_2）。 */
    fun resolve(task: DownloadTask): ResolveResult

    /**
     * 从 [source] 下载到 [part]（支持 .part 断点续传，是否支持由实现决定）。
     * [onBytes] 报告本次新增的字节数（用于进度统计）。
     */
    fun fetch(
        source: DownloadSource,
        part: File,
        expectedSize: Long,
        task: DownloadTask,
        isCancelled: () -> Boolean,
        onBytes: (Long) -> Unit,
    ): FetchResult
}

/** 一条下载失败记录（v1.3.1）：带 fileId，下载清单可以按 fileId 精确对上文件，不怕同名文件或文件名里带冒号。 */
data class DownloadFailure(
    val fileId: String = "",
    val name: String = "",
    val message: String = "",
)

data class DownloadSnapshot(
    val total: Int = 0,
    val done: Int = 0,
    val failed: Int = 0,
    val skipped: Int = 0,
    val bytesTotal: Long = 0,
    val bytesDone: Long = 0,
    val current: List<String> = emptyList(),
    val errors: List<String> = emptyList(),
    val failures: List<DownloadFailure> = emptyList(),
    /**
     * v1.7.1：全部失败明细（不去重上限 30 条）。[failures] / [errors] 仍是「最近 30 条」用于界面展示；
     * 下载清单按 fileId 写失败原因、重试失败项挑出「强制重新下载时旧文件还在盘上的失败项」都必须用全量，
     * 否则失败超过 30 个时，更早的失败会在清单里被误写成「已完成」、也会被重试漏掉。
     */
    val allFailures: List<DownloadFailure> = emptyList(),
) {
    /**
     * v1.7.2：导出失败清单用的全量错误行——优先用全量失败明细 [allFailures]（不受最近 30 条上限影响），
     * 并保留 [errors] 里不是失败明细的附加提示（如「自动重试中止：...」）；没有失败明细时退回 [errors]。
     */
    fun allErrorLines(): List<String> {
        val fails = if (allFailures.isNotEmpty()) allFailures else failures
        val lines = fails.map { "${it.name}: ${it.message}" }
        if (lines.isEmpty()) return errors
        val extras = errors.filter { it !in lines }
        return lines + extras
    }
}

/**
 * 下载队列（纯逻辑）：
 * - 固定线程池并发（默认 2，最多 4）；
 * - 已存在 → 跳过；解析下载地址失败重试 1 次；多个候选地址依次尝试；
 * - 下载完调用 [FileSink.finalize] 发布文件；
 * - 支持取消（每处理一个任务/每个分块回调前检查 [isCancelled]）。
 */
object DownloadQueue {
    /**
     * 合并「自动重试多轮」的下载快照（v1.3.3 修复）：
     * - done / skipped / bytesDone 在上一轮基础上累加；
     * - failed / errors / failures 取本轮（也就是最后一轮）的结果；
     * - total / bytesTotal 保持原任务总量。
     * 之前 GrabController.runDownloads 手动拼 DownloadSnapshot 时漏传了 failures，
     * 导致下载清单按 fileId 对失败原因时拿到空列表、清单「错误原因」列全空。
     */
    fun mergeRound(previous: DownloadSnapshot, round: DownloadSnapshot): DownloadSnapshot = DownloadSnapshot(
        total = previous.total,
        done = previous.done + round.done,
        failed = round.failed,
        skipped = previous.skipped + round.skipped,
        bytesTotal = previous.bytesTotal,
        bytesDone = previous.bytesDone + round.bytesDone,
        current = emptyList(),
        errors = round.errors,
        failures = round.failures,
        allFailures = round.allFailures.ifEmpty { round.failures },
    )

    fun run(
        tasks: List<DownloadTask>,
        backend: DownloadBackend,
        sink: FileSink,
        concurrency: Int = 2,
        isCancelled: () -> Boolean = { false },
        onUpdate: (DownloadSnapshot) -> Unit = {},
        // v1.3.4：下载到 .part 后核对群文件自带的 MD5（只对 match.md5 非空的文件生效）
        verifyMd5: Boolean = false,
    ): DownloadSnapshot {
        val total = tasks.size
        val bytesTotal = tasks.sumOf { it.match.size.coerceAtLeast(0) }
        val done = AtomicInteger(0)
        val failed = AtomicInteger(0)
        val skipped = AtomicInteger(0)
        val bytesDone = AtomicLong(0)
        val current = Collections.synchronizedList(ArrayList<String>())
        // v1.4.3 修复：按失败先后顺序保存，takeLast(30) 才是真正的「最近 30 条」；
        // 之前用 ConcurrentHashMap 迭代顺序是哈希桶顺序，失败超过 30 个时留下的是任意 30 条。
        val failures = Collections.synchronizedMap(LinkedHashMap<String, DownloadFailure>())
        val lastReport = AtomicLong(0)

        fun snapshot(): DownloadSnapshot {
            val cur = synchronized(current) { current.toList() }
            val allFails = synchronized(failures) { failures.values.toList() }
            val lastFails = allFails.takeLast(30)
            return DownloadSnapshot(
                total = total,
                done = done.get(),
                failed = failed.get(),
                skipped = skipped.get(),
                bytesTotal = bytesTotal,
                bytesDone = bytesDone.get(),
                current = cur,
                errors = lastFails.map { "${it.name}: ${it.message}" },
                failures = lastFails,
                allFailures = allFails,
            )
        }

        fun report(force: Boolean = false) {
            val now = System.currentTimeMillis()
            if (!force && now - lastReport.get() < 200) return
            lastReport.set(now)
            onUpdate(snapshot())
        }

        fun markFailed(task: DownloadTask, message: String) {
            failed.incrementAndGet()
            synchronized(failures) {
                // 同一 fileId 再次失败时移到队尾，保持「最近 30 条」按最后失败时间排序
                failures.remove(task.match.fileId)
                failures[task.match.fileId] = DownloadFailure(task.match.fileId, task.match.name, message)
            }
        }

        fun process(task: DownloadTask) {
            if (isCancelled()) return
            val label = task.match.name
            val already = try {
                sink.exists(task)
            } catch (t: Throwable) {
                markFailed(task, "检查本地文件失败：${t.javaClass.simpleName}: ${t.message}")
                report(force = true)
                return
            }
            if (already) {
                skipped.incrementAndGet()
                bytesDone.addAndGet(task.match.size.coerceAtLeast(0))
                report(force = true)
                return
            }
            current.add(label)
            report(force = true)
            // v1.5.1 修复：这次尝试向 bytesDone 净计入的字节（后端丢弃残片/从头覆盖时会报负数扣回）。
            // 之前 backend.resolve / sink.finalize 等抛异常会直接冲出 process，任务既不进 done/failed/skipped
            // 也不进失败列表（total 对不上、失败清单漏项）；现在统一捕获并回滚本次字节后记一条失败。
            val attempt = AtomicLong(0)
            try {
                val part = sink.partFile(task)
                if (part == null) {
                    markFailed(task, "无法创建保存目录")
                    return
                }
                var resolved = backend.resolve(task)
                if (resolved is ResolveResult.Fail) {
                    try {
                        Thread.sleep(500)
                    } catch (_: InterruptedException) {
                    }
                    // v1.3.1：等重试的 500ms 里点了取消就直接收尾，别把「取消」记成一条下载失败
                    if (isCancelled()) return
                    resolved = backend.resolve(task)
                }
                when (resolved) {
                    is ResolveResult.Fail -> markFailed(task, resolved.message)
                    is ResolveResult.Ok -> {
                        val info = resolved.info
                        val sources = info.sources(task.match.fileId)
                        if (sources.isEmpty()) {
                            markFailed(task, "未返回下载地址（ret=${info.retCode} ${info.retMsg}）")
                        } else {
                            var lastMessage = "下载失败"
                            var success = false
                            for (src in sources) {
                                if (isCancelled()) {
                                    lastMessage = "已取消"
                                    break
                                }
                                attempt.set(0)
                                val r = backend.fetch(src, part, task.match.size, task, isCancelled) { delta ->
                                    attempt.addAndGet(delta)
                                    bytesDone.addAndGet(delta)
                                    report()
                                }
                                when (r) {
                                    is FetchResult.Ok -> {
                                        // v1.3.4：下载完成先校验 MD5（群文件条目带 MD5 且勾了校验时）
                                        val expectedMd5 = task.match.md5.trim()
                                        if (verifyMd5 && expectedMd5.isNotEmpty()) {
                                            val actual = Md5Util.hexOfFile(part)
                                            if (actual == null) {
                                                lastMessage = "MD5 校验失败：读不到临时文件"
                                                val back = attempt.getAndSet(0)
                                                if (back != 0L) bytesDone.addAndGet(-back)
                                                runCatching { part.delete() }
                                                continue
                                            }
                                            if (!Md5Util.matches(actual, expectedMd5)) {
                                                lastMessage = "MD5 不一致（期望 ${expectedMd5.take(8)}… 实际 ${actual.take(8)}…）"
                                                val back = attempt.getAndSet(0)
                                                if (back != 0L) bytesDone.addAndGet(-back)
                                                runCatching { part.delete() }
                                                continue
                                            }
                                        }
                                        if (sink.finalize(task)) {
                                            success = true
                                        } else {
                                            lastMessage = "保存失败"
                                            // v1.7.1 修复：finalize 返回 false（不是抛异常）时也要扣回本次尝试计入的字节，
                                            // 否则保存失败的字节会留在进度里，重试/下一轮会把 bytesDone 叠大
                                            val back = attempt.getAndSet(0)
                                            if (back != 0L) bytesDone.addAndGet(-back)
                                        }
                                        break
                                    }
                                    is FetchResult.Cancelled -> {
                                        lastMessage = "已取消"
                                        break
                                    }
                                    is FetchResult.Fail -> {
                                        lastMessage = r.message
                                        // 这次尝试的字节作废（没下完的 .part 不算已下载；下一次尝试/续传会重新计入在盘字节）
                                        val back = attempt.getAndSet(0)
                                        if (back != 0L) bytesDone.addAndGet(-back)
                                    }
                                }
                            }
                            if (success) {
                                done.incrementAndGet()
                            } else if (!isCancelled()) {
                                markFailed(task, lastMessage)
                            }
                        }
                    }
                }
            } catch (t: Throwable) {
                val back = attempt.getAndSet(0)
                if (back != 0L) bytesDone.addAndGet(-back)
                markFailed(task, "${t.javaClass.simpleName}: ${t.message}")
            } finally {
                current.remove(label)
                report(force = true)
            }
        }

        if (total == 0) {
            onUpdate(snapshot())
            return snapshot()
        }
        val threads = concurrency.coerceIn(1, 4)
        val pool = Executors.newFixedThreadPool(threads) { r ->
            Thread(r, "qqgrab-dl").apply { isDaemon = true }
        }
        for (t in tasks) {
            pool.submit { process(t) }
        }
        pool.shutdown()
        try {
            pool.awaitTermination(7, TimeUnit.DAYS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        val finalSnap = snapshot()
        onUpdate(finalSnap)
        return finalSnap
    }
}
