package io.github.qqfilegrabber.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DownloadQueueTest {

    private fun match(id: String, name: String, size: Long) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = "",
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploader = "u",
        uploadTimeSec = 1_700_000_000L,
    )

    private fun task(id: String, name: String, size: Long) =
        DownloadTask(match(id, name, size), "群_1/文档", name)

    private class FakeSink(private val dir: File) : FileSink {
        val existingIds = HashSet<String>()
        val finalized = ArrayList<String>()

        override fun exists(task: DownloadTask): Boolean = task.match.fileId in existingIds

        override fun partFile(task: DownloadTask): File = File(dir, task.fileName + ".part")

        override fun finalize(task: DownloadTask): Boolean {
            val part = File(dir, task.fileName + ".part")
            val fin = File(dir, task.fileName)
            val ok = part.renameTo(fin)
            if (ok) finalized.add(task.fileName)
            return ok
        }

        override fun finalPath(task: DownloadTask): String = File(dir, task.fileName).absolutePath
    }

    private class FakeBackend(
        private val content: ByteArray,
        private val failResolveTimes: Int = 0,
        private val failFetchTimes: Int = 0,
        private val sources: Int = 2,
    ) : DownloadBackend {
        var resolveCalls = 0
        var fetchCalls = 0

        override fun resolve(task: DownloadTask): ResolveResult {
            resolveCalls++
            if (resolveCalls <= failResolveTimes) return ResolveResult.Fail("临时失败")
            return ResolveResult.Ok(
                DownloadInfo(
                    retCode = 0,
                    downloadIp = if (sources >= 1) "1.1.1.1" else "",
                    downloadDns = if (sources >= 2) "dns.example" else "",
                    downloadUrlHex = "abcd",
                    cookieHex = "cc",
                ),
            )
        }

        override fun fetch(
            source: DownloadSource,
            part: File,
            expectedSize: Long,
            task: DownloadTask,
            isCancelled: () -> Boolean,
            onBytes: (Long) -> Unit,
        ): FetchResult {
            fetchCalls++
            if (fetchCalls <= failFetchTimes) return FetchResult.Fail("HTTP 500")
            val body = if (expectedSize > 0 && expectedSize <= content.size) content.copyOf(expectedSize.toInt()) else content
            part.appendBytes(body)
            onBytes(body.size.toLong())
            return FetchResult.Ok
        }
    }

    private fun tempDir(): File = Files.createTempDirectory("qqgrab-test").toFile()

    @Test
    fun downloadsAll_writesFinalFilesAndCountsBytes() {
        val dir = tempDir()
        val sink = FakeSink(dir)
        val tasks = listOf(task("1", "a.pdf", 5), task("2", "b.pdf", 5), task("3", "c.pdf", 5))
        val backend = FakeBackend("hello".toByteArray())

        val snap = DownloadQueue.run(tasks, backend, sink, concurrency = 2)

        assertEquals(3, snap.total)
        assertEquals(3, snap.done)
        assertEquals(0, snap.failed)
        assertEquals(0, snap.skipped)
        assertEquals(15L, snap.bytesDone)
        assertEquals(setOf("a.pdf", "b.pdf", "c.pdf"), sink.finalized.toSet())
        assertEquals("hello", File(dir, "a.pdf").readText())
        assertFalse(File(dir, "a.pdf.part").exists())
    }

    @Test
    fun existingFiles_areSkipped() {
        val dir = tempDir()
        val sink = FakeSink(dir).apply { existingIds.add("2") }
        val tasks = listOf(task("1", "a.pdf", 5), task("2", "b.pdf", 5))
        val backend = FakeBackend("hello".toByteArray())

        val snap = DownloadQueue.run(tasks, backend, sink, concurrency = 1)

        assertEquals(1, snap.skipped)
        assertEquals(1, snap.done)
        assertEquals(0, snap.failed)
        assertEquals(listOf("a.pdf"), sink.finalized)
        assertEquals(10L, snap.bytesDone)
        assertFalse(File(dir, "b.pdf").exists())
    }

    @Test
    fun resolveFailure_isRetriedOnce() {
        val dir = tempDir()
        val sink = FakeSink(dir)
        val backend = FakeBackend("hello".toByteArray(), failResolveTimes = 1)

        val snap = DownloadQueue.run(listOf(task("1", "a.pdf", 5)), backend, sink)

        assertEquals(1, snap.done)
        assertEquals(2, backend.resolveCalls)
    }

    @Test
    fun resolveFailurePersistent_marksFailedWithError() {
        val dir = tempDir()
        val sink = FakeSink(dir)
        val backend = FakeBackend("hello".toByteArray(), failResolveTimes = 99)

        val snap = DownloadQueue.run(listOf(task("1", "a.pdf", 5)), backend, sink)

        assertEquals(0, snap.done)
        assertEquals(1, snap.failed)
        assertTrue(snap.errors.any { it.contains("a.pdf") && it.contains("临时失败") })
        assertTrue(sink.finalized.isEmpty())
        // v1.3.1：结构化失败记录带 fileId / name / message
        assertEquals(listOf(DownloadFailure("1", "a.pdf", "临时失败")), snap.failures)
    }

    @Test
    fun fetchFailure_fallsBackToNextSource() {
        val dir = tempDir()
        val sink = FakeSink(dir)
        val backend = FakeBackend("hello".toByteArray(), failFetchTimes = 1, sources = 2)

        val snap = DownloadQueue.run(listOf(task("1", "a.pdf", 5)), backend, sink)

        assertEquals(1, snap.done)
        assertEquals(2, backend.fetchCalls)
        assertEquals(0, snap.failed)
    }

    @Test
    fun sizeMismatch_marksFailed() {
        val dir = tempDir()
        val sink = FakeSink(dir)
        // 后端只写 5 字节，但期望 10 字节 → DownloadQueue 自身只信 backend 的 Ok；这里用 FakeBackend 模拟“少写”
        // 用 content 小于 expectedSize，FakeBackend 会只写 content；再检查 fetch 返回 Ok 时队列是否校验?
        // DownloadQueue 不校验大小（由 backend 校验），所以这里改为验证 backend 报告 Fail 的情况。
        val backend = object : DownloadBackend {
            override fun resolve(task: DownloadTask) = ResolveResult.Ok(DownloadInfo(retCode = 0, downloadIp = "1.1.1.1", downloadUrlHex = "ab"))
            override fun fetch(source: DownloadSource, part: File, expectedSize: Long, task: DownloadTask, isCancelled: () -> Boolean, onBytes: (Long) -> Unit): FetchResult {
                part.appendBytes("hi".toByteArray())
                return FetchResult.Fail("大小不符（得到 2，期望 10）")
            }
        }

        val snap = DownloadQueue.run(listOf(task("1", "a.pdf", 10)), backend, sink)

        assertEquals(1, snap.failed)
        assertTrue(snap.errors.any { it.contains("大小不符") })
        assertTrue(sink.finalized.isEmpty())
    }

    @Test
    fun cancelledQueue_doesNotDownload() {
        val dir = tempDir()
        val sink = FakeSink(dir)
        val backend = FakeBackend("hello".toByteArray())
        val tasks = (1..5).map { task("$it", "f$it.pdf", 5) }

        val snap = DownloadQueue.run(tasks, backend, sink, concurrency = 2, isCancelled = { true })

        assertEquals(0, snap.done)
        assertEquals(0, snap.failed)
        assertTrue(sink.finalized.isEmpty())
        assertEquals(0, backend.fetchCalls)
    }

    @Test
    fun emptyTaskList_returnsZeroSnapshot() {
        val dir = tempDir()
        val snap = DownloadQueue.run(emptyList(), FakeBackend(ByteArray(0)), FakeSink(dir))
        assertEquals(0, snap.total)
        assertEquals(0, snap.done)
        assertEquals(0L, snap.bytesDone)
    }

    @Test
    fun mixedSuccessFailure_areReportedSeparately() {
        val dir = tempDir()
        val sink = FakeSink(dir).apply { existingIds.add("skip") }
        val backend = object : DownloadBackend {
            override fun resolve(task: DownloadTask): ResolveResult =
                if (task.match.fileId == "bad") ResolveResult.Fail("无地址")
                else ResolveResult.Ok(DownloadInfo(retCode = 0, downloadIp = "1.1.1.1", downloadUrlHex = "ab"))

            override fun fetch(source: DownloadSource, part: File, expectedSize: Long, task: DownloadTask, isCancelled: () -> Boolean, onBytes: (Long) -> Unit): FetchResult {
                part.appendBytes("ok".toByteArray())
                onBytes(2)
                return FetchResult.Ok
            }
        }
        val tasks = listOf(
            task("ok1", "ok1.pdf", 2),
            task("skip", "skip.pdf", 2),
            task("bad", "bad.pdf", 2),
        )
        val snap = DownloadQueue.run(tasks, backend, sink, concurrency = 1)
        assertEquals(1, snap.done)
        assertEquals(1, snap.skipped)
        assertEquals(1, snap.failed)
        assertArrayEquals("ok".toByteArray(), File(dir, "ok1.pdf").readBytes())
    }

    // ---------- v1.0.7：字节进度回滚 / 续传补记 ----------

    @Test
    fun failedAttemptBytes_areRolledBack_andResumeBaseIsReReported() {
        val dir = tempDir()
        val sink = FakeSink(dir)
        val backend = object : DownloadBackend {
            var calls = 0
            override fun resolve(task: DownloadTask): ResolveResult =
                ResolveResult.Ok(DownloadInfo(retCode = 0, downloadIp = "1.1.1.1", downloadDns = "dns.example", downloadUrlHex = "ab"))

            override fun fetch(source: DownloadSource, part: File, expectedSize: Long, task: DownloadTask, isCancelled: () -> Boolean, onBytes: (Long) -> Unit): FetchResult {
                calls++
                if (calls == 1) {
                    // 第 1 个源：写了 2 字节后断掉 → 本次尝试的 2 字节应被回滚
                    part.appendBytes("he".toByteArray())
                    onBytes(2)
                    return FetchResult.Fail("连接中断")
                }
                // 第 2 个源：从 .part 续传，先补记在盘的 2 字节，再写剩下的 3 字节
                val existing = part.length()
                onBytes(existing)
                val rest = "llo".toByteArray()
                part.appendBytes(rest)
                onBytes(rest.size.toLong())
                return FetchResult.Ok
            }
        }

        val snap = DownloadQueue.run(listOf(task("1", "a.pdf", 5)), backend, sink)

        assertEquals(1, snap.done)
        assertEquals(0, snap.failed)
        assertEquals(5L, snap.bytesDone)
        assertEquals("hello", File(dir, "a.pdf").readText())
    }

    @Test
    fun overwriteReset_subtractsDiscardedPartial_bytesStayExact() {
        val dir = tempDir()
        val sink = FakeSink(dir)
        // 模拟：上次残留 2 字节 .part；这次服务器忽略 Range 回 200，从头覆盖写 5 字节
        val leftover = File(dir, "a.pdf.part")
        leftover.writeBytes("he".toByteArray())
        val backend = object : DownloadBackend {
            override fun resolve(task: DownloadTask): ResolveResult =
                ResolveResult.Ok(DownloadInfo(retCode = 0, downloadIp = "1.1.1.1", downloadUrlHex = "ab"))

            override fun fetch(source: DownloadSource, part: File, expectedSize: Long, task: DownloadTask, isCancelled: () -> Boolean, onBytes: (Long) -> Unit): FetchResult {
                val existing = part.length()
                onBytes(existing)            // 续传基数 +2
                onBytes(-existing)           // 200 覆盖，扣回 -2
                part.writeBytes("hello".toByteArray())
                onBytes(5)                   // 整个文件重新写入 +5
                return FetchResult.Ok
            }
        }

        val snap = DownloadQueue.run(listOf(task("1", "a.pdf", 5)), backend, sink)

        assertEquals(1, snap.done)
        assertEquals(5L, snap.bytesDone)
        assertEquals("hello", File(dir, "a.pdf").readText())
    }

    @Test
    fun persistentFailure_bytesCountedZero() {
        val dir = tempDir()
        val sink = FakeSink(dir)
        val backend = object : DownloadBackend {
            override fun resolve(task: DownloadTask): ResolveResult =
                ResolveResult.Ok(DownloadInfo(retCode = 0, downloadIp = "1.1.1.1", downloadDns = "dns.example", downloadUrlHex = "ab"))

            override fun fetch(source: DownloadSource, part: File, expectedSize: Long, task: DownloadTask, isCancelled: () -> Boolean, onBytes: (Long) -> Unit): FetchResult {
                onBytes(3)                   // 每源都写了 3 字节然后报错
                return FetchResult.Fail("HTTP 500")
            }
        }

        val snap = DownloadQueue.run(listOf(task("1", "a.pdf", 5)), backend, sink)

        assertEquals(1, snap.failed)
        assertEquals(0L, snap.bytesDone)
    }

    // ---------- v1.3.1：结构化失败记录 / 取消不记失败 ----------

    @Test
    fun cancelDuringResolveRetry_doesNotMarkFailed() {
        val dir = tempDir()
        val sink = FakeSink(dir)
        var cancelled = false
        val backend = object : DownloadBackend {
            var resolveCalls = 0
            override fun resolve(task: DownloadTask): ResolveResult {
                resolveCalls++
                cancelled = true // 模拟：第一次解析失败后、500ms 等待重试期间用户点了取消
                return ResolveResult.Fail("临时失败")
            }

            override fun fetch(source: DownloadSource, part: File, expectedSize: Long, task: DownloadTask, isCancelled: () -> Boolean, onBytes: (Long) -> Unit): FetchResult {
                throw AssertionError("取消后不应再下载")
            }
        }

        val snap = DownloadQueue.run(listOf(task("1", "a.pdf", 5)), backend, sink, isCancelled = { cancelled })

        assertEquals(1, backend.resolveCalls)
        assertEquals(0, snap.failed)
        assertEquals(0, snap.done)
        assertTrue(snap.errors.isEmpty())
        assertTrue(snap.failures.isEmpty())
    }

    @Test
    fun failures_keepFileId_forDuplicateFileNames() {
        val dir = tempDir()
        val sink = FakeSink(dir)
        val backend = object : DownloadBackend {
            override fun resolve(task: DownloadTask): ResolveResult =
                if (task.match.fileId == "bad") ResolveResult.Fail("HTTP 404")
                else ResolveResult.Ok(DownloadInfo(retCode = 0, downloadIp = "1.1.1.1", downloadUrlHex = "ab"))

            override fun fetch(source: DownloadSource, part: File, expectedSize: Long, task: DownloadTask, isCancelled: () -> Boolean, onBytes: (Long) -> Unit): FetchResult {
                part.appendBytes("ok".toByteArray())
                onBytes(2)
                return FetchResult.Ok
            }
        }
        // 两个不同文件同名，一个成功一个失败；结构化列表只应记失败那个的 fileId
        val tasks = listOf(task("good", "同名.pdf", 2), task("bad", "同名.pdf", 2))

        val snap = DownloadQueue.run(tasks, backend, sink, concurrency = 1)

        assertEquals(1, snap.done)
        assertEquals(1, snap.failed)
        assertEquals(listOf(DownloadFailure("bad", "同名.pdf", "HTTP 404")), snap.failures)
    }

    // ---------- v1.1.0：强制重新下载（ForceRedownloadSink） ----------

    @Test
    fun forceRedownloadSink_bypassesSkip_andRedownloadsExistingFile() {
        val dir = tempDir()
        val sink = FakeSink(dir).apply { existingIds.add("1") }
        val tasks = listOf(task("1", "a.pdf", 5), task("2", "b.pdf", 5))

        // 普通模式：已存在的 1 被跳过，只下 2
        val normal = DownloadQueue.run(tasks, FakeBackend("hello".toByteArray()), sink, concurrency = 1)
        assertEquals(1, normal.skipped)
        assertEquals(1, normal.done)
        assertEquals(listOf("b.pdf"), sink.finalized)

        // 强制重新下载：包装后的 sink 说「本地都没有」→ 两个都重新下，一个也不跳过
        sink.finalized.clear()
        val forced = DownloadQueue.run(tasks, FakeBackend("hello".toByteArray()), ForceRedownloadSink(sink), concurrency = 1)
        assertEquals(0, forced.skipped)
        assertEquals(2, forced.done)
        assertEquals(0, forced.failed)
        assertEquals(setOf("a.pdf", "b.pdf"), sink.finalized.toSet())
        // 真正的 sink 记录不受影响：finalPath 正常委托
        assertEquals(File(dir, "a.pdf").absolutePath, ForceRedownloadSink(sink).finalPath(tasks[0]))
        // 包装后的 exists 恒为 false，partFile 正常委托
        assertFalse(ForceRedownloadSink(sink).exists(tasks[0]))
        assertEquals(sink.partFile(tasks[0]), ForceRedownloadSink(sink).partFile(tasks[0]))
    }

    // ---------- v1.3.3：自动重试多轮快照合并 ----------

    @Test
    fun mergeRound_accumulatesDoneAndKeepsLastRoundFailures() {
        val prev = DownloadSnapshot(
            total = 3, done = 1, failed = 2, skipped = 1, bytesTotal = 300, bytesDone = 150,
            errors = listOf("old.pdf: 旧错误"),
            failures = listOf(DownloadFailure("old", "old.pdf", "旧错误")),
        )
        val round = DownloadSnapshot(
            total = 1, done = 0, failed = 1, skipped = 0, bytesTotal = 50, bytesDone = 25,
            current = listOf("同名.pdf"),
            errors = listOf("同名.pdf: HTTP 404"),
            failures = listOf(DownloadFailure("bad", "同名.pdf", "HTTP 404")),
        )

        val merged = DownloadQueue.mergeRound(prev, round)

        assertEquals(3, merged.total)
        assertEquals(1, merged.done)
        assertEquals(1, merged.failed)
        assertEquals(1, merged.skipped)
        assertEquals(300L, merged.bytesTotal)
        assertEquals(175L, merged.bytesDone)
        assertTrue(merged.current.isEmpty())
        assertEquals(listOf("同名.pdf: HTTP 404"), merged.errors)
        // v1.3.1 按 fileId 对原因的关键字段：合并后不能丢
        assertEquals(listOf(DownloadFailure("bad", "同名.pdf", "HTTP 404")), merged.failures)
        // v1.7.1：手工构造的旧快照只填 failures 时，合并后的 allFailures 兜底取 failures；全量字段优先
        assertEquals(round.failures, merged.allFailures)
        val full = (0 until 40).map { DownloadFailure("f$it", "f$it.pdf", "err") }
        val roundFull = DownloadSnapshot(
            total = 40, failed = 40, failures = full.takeLast(30), allFailures = full,
        )
        val mergedFull = DownloadQueue.mergeRound(DownloadSnapshot(total = 40), roundFull)
        assertEquals(40, mergedFull.allFailures.size)
        assertEquals((0 until 40).map { "f$it" }, mergedFull.allFailures.map { it.fileId })
    }

    @Test
    fun mergeRound_zeroAutoRetry_preservesSingleRoundFailures() {
        val round = DownloadSnapshot(
            total = 2, done = 1, failed = 1, bytesTotal = 100, bytesDone = 60,
            errors = listOf("b.pdf: timeout"),
            failures = listOf(DownloadFailure("b", "b.pdf", "timeout")),
        )

        val merged = DownloadQueue.mergeRound(DownloadSnapshot(total = 2, bytesTotal = 100), round)

        assertEquals(2, merged.total)
        assertEquals(1, merged.done)
        assertEquals(1, merged.failed)
        assertEquals(100L, merged.bytesTotal)
        assertEquals(60L, merged.bytesDone)
        assertEquals(listOf(DownloadFailure("b", "b.pdf", "timeout")), merged.failures)
    }

    // ---------- v1.3.4：下载完成后 MD5 校验 ----------

    private fun matchWithMd5(id: String, name: String, size: Long, md5: String) = MatchEntry(
        fileId = id, name = name, folderPath = "", category = FileClassifier.categoryOf(name),
        size = size, busId = 102, uploader = "u", uploadTimeSec = 1_700_000_000L, md5 = md5,
    )

    @Test
    fun verifyMd5_matching_md5FinalizesNormally() {
        val dir = tempDir()
        val sink = FakeSink(dir)
        val okMd5 = "5d41402abc4b2a76b9719d911017c592" // md5("hello")
        val t = DownloadTask(matchWithMd5("1", "a.pdf", 5, okMd5), "群_1/文档", "a.pdf")
        val snap = DownloadQueue.run(listOf(t), FakeBackend("hello".toByteArray()), sink, concurrency = 1, verifyMd5 = true)
        assertEquals(1, snap.done)
        assertEquals(0, snap.failed)
        assertEquals(listOf("a.pdf"), sink.finalized)
        assertEquals(5L, snap.bytesDone)
    }

    @Test
    fun verifyMd5_mismatchFailsDeletesPartRollsBackBytes_andNeverFinalizes() {
        val dir = tempDir()
        val sink = FakeSink(dir)
        // 内容 "hello" 的 MD5 是 5d414...，这里故意写全 0 让它对不上
        val t = DownloadTask(matchWithMd5("1", "a.pdf", 5, "00000000000000000000000000000000"), "群_1/文档", "a.pdf")
        val backend = FakeBackend("hello".toByteArray(), sources = 1)
        val snap = DownloadQueue.run(listOf(t), backend, sink, concurrency = 1, verifyMd5 = true)
        assertEquals(0, snap.done)
        assertEquals(1, snap.failed)
        assertTrue(sink.finalized.isEmpty())
        assertTrue(snap.errors.any { it.contains("MD5 不一致") })
        assertEquals(listOf(DownloadFailure("1", "a.pdf", snap.failures[0].message)), snap.failures)
        // 校验失败后残片已删除、bytesDone 回滚到 0
        assertFalse(File(dir, "a.pdf.part").exists())
        assertEquals(0L, snap.bytesDone)
        assertEquals(1, backend.fetchCalls)
    }

    @Test
    fun verifyMd5_blankMd5OrVerifyOff_skipsCheck() {
        val dir = tempDir()
        val sink = FakeSink(dir)
        val noMd5 = DownloadTask(matchWithMd5("1", "a.pdf", 5, ""), "群_1/文档", "a.pdf")
        val r1 = DownloadQueue.run(listOf(noMd5), FakeBackend("hello".toByteArray()), sink, concurrency = 1, verifyMd5 = true)
        assertEquals(1, r1.done)
        assertEquals(0, r1.failed)

        val wrongMd5 = DownloadTask(matchWithMd5("2", "b.pdf", 5, "00000000000000000000000000000000"), "群_1/文档", "b.pdf")
        val r2 = DownloadQueue.run(listOf(wrongMd5), FakeBackend("hello".toByteArray()), sink, concurrency = 1, verifyMd5 = false)
        assertEquals(1, r2.done)
        assertEquals(0, r2.failed)
    }

    @Test
    fun verifyMd5_firstSourceCorrupt_retriesNextSourceAndSucceeds() {
        val dir = tempDir()
        val sink = FakeSink(dir)
        val okMd5 = "5d41402abc4b2a76b9719d911017c592"
        val t = DownloadTask(matchWithMd5("1", "a.pdf", 5, okMd5), "群_1/文档", "a.pdf")
        val backend = object : DownloadBackend {
            var fetchCalls = 0
            override fun resolve(task: DownloadTask): ResolveResult = ResolveResult.Ok(
                DownloadInfo(retCode = 0, downloadIp = "1.1.1.1", downloadDns = "dns.example", downloadUrlHex = "x", cookieHex = ""),
            )
            override fun fetch(
                source: DownloadSource, part: File, expectedSize: Long, task: DownloadTask,
                isCancelled: () -> Boolean, onBytes: (Long) -> Unit,
            ): FetchResult {
                fetchCalls++
                // 第一个源给坏内容，第二个源给正确内容；每次都必须从空文件开始写（残片被删）
                val body = if (fetchCalls == 1) "hello".toByteArray().also { it[0] = 'X'.code.toByte() } else "hello".toByteArray()
                part.appendBytes(body)
                onBytes(body.size.toLong())
                return FetchResult.Ok
            }
        }
        val snap = DownloadQueue.run(listOf(t), backend, sink, concurrency = 1, verifyMd5 = true)
        assertEquals(2, backend.fetchCalls)
        assertEquals(1, snap.done)
        assertEquals(0, snap.failed)
        assertEquals(listOf("a.pdf"), sink.finalized)
        // 第一次尝试的字节被回滚，最终只计第二次的 5 字节
        assertEquals(5L, snap.bytesDone)
        assertEquals("hello", File(dir, "a.pdf").readText())
    }

    // ---------- v1.4.3：失败超过 30 条保留最后 30 条 ----------

    @Test
    fun failures_over30_keepLast30InFailureOrder() {
        val dir = tempDir()
        val sink = FakeSink(dir)
        val backend = object : DownloadBackend {
            override fun resolve(task: DownloadTask): ResolveResult = ResolveResult.Ok(
                DownloadInfo(retCode = 0, downloadIp = "1.1.1.1", downloadUrlHex = "ab"),
            )

            override fun fetch(
                source: DownloadSource, part: File, expectedSize: Long, task: DownloadTask,
                isCancelled: () -> Boolean, onBytes: (Long) -> Unit,
            ): FetchResult = FetchResult.Fail("HTTP 500")
        }
        val tasks = (0 until 40).map { task("f$it", "f$it.pdf", 10) }

        val snap = DownloadQueue.run(tasks, backend, sink, concurrency = 1)

        assertEquals(40, snap.failed)
        // 之前 failures 用 ConcurrentHashMap，迭代是哈希顺序，takeLast(30) 留下的是随机 30 条；
        // 现在必须按失败先后保留最后 30 条（f10..f39）
        assertEquals(30, snap.failures.size)
        assertEquals((10 until 40).map { "f$it" }, snap.failures.map { it.fileId })
        assertEquals(snap.failures.map { "${it.name}: ${it.message}" }, snap.errors)
        // v1.7.1：allFailures 保留全量 40 条（不被最近 30 条截断），供重试失败项 / 下载清单写失败原因
        assertEquals(40, snap.allFailures.size)
        assertEquals((0 until 40).map { "f$it" }, snap.allFailures.map { it.fileId })
    }

    // ---------- v1.5.1：worker 抛异常不能丢任务 ----------

    @Test
    fun v151_backendResolveThrows_isCountedAsFailureWithMessage() {
        val dir = tempDir()
        val sink = FakeSink(dir)
        val backend = object : DownloadBackend {
            override fun resolve(task: DownloadTask): ResolveResult = throw IllegalStateException("resolve boom")
            override fun fetch(
                source: DownloadSource, part: File, expectedSize: Long, task: DownloadTask,
                isCancelled: () -> Boolean, onBytes: (Long) -> Unit,
            ): FetchResult = FetchResult.Ok
        }
        val snap = DownloadQueue.run(listOf(task("a", "a.pdf", 3)), backend, sink, concurrency = 1)
        assertEquals(1, snap.total)
        assertEquals(0, snap.done)
        assertEquals(1, snap.failed)
        assertEquals(1, snap.failures.size)
        assertEquals("a", snap.failures[0].fileId)
        assertTrue(snap.failures[0].message.contains("resolve boom"))
    }

    @Test
    fun v151_sinkFinalizeThrows_rollsBackBytesAndMarksFailed() {
        val dir = tempDir()
        val sink = object : FileSink {
            override fun exists(task: DownloadTask): Boolean = false
            override fun partFile(task: DownloadTask): File = File(dir, task.fileName + ".part")
            override fun finalize(task: DownloadTask): Boolean = throw RuntimeException("finalize boom")
            override fun finalPath(task: DownloadTask): String = File(dir, task.fileName).absolutePath
        }
        val backend = FakeBackend("abc".toByteArray())
        val snap = DownloadQueue.run(listOf(task("a", "a.pdf", 3)), backend, sink, concurrency = 1)
        assertEquals(1, snap.failed)
        assertEquals(0, snap.done)
        assertEquals(0L, snap.bytesDone)
        assertEquals(1, snap.failures.size)
        assertTrue(snap.failures[0].message.contains("finalize boom"))
    }

    // ---------- v1.7.1 修复：finalize 返回 false 时回滚本次字节 ----------

    @Test
    fun v171_finalizeReturnsFalse_rollsBackAttemptBytes_andMarksFailed() {
        val dir = tempDir()
        val sink = object : FileSink {
            override fun exists(task: DownloadTask): Boolean = false
            override fun partFile(task: DownloadTask): File = File(dir, task.fileName + ".part")
            override fun finalize(task: DownloadTask): Boolean = false
            override fun finalPath(task: DownloadTask): String = File(dir, task.fileName).absolutePath
        }
        val backend = FakeBackend("hello".toByteArray())

        val snap = DownloadQueue.run(listOf(task("1", "a.pdf", 5)), backend, sink)

        assertEquals(1, snap.failed)
        assertEquals(0, snap.done)
        // 关键：保存失败后 bytesDone 必须是 0，不能虚高成 5
        assertEquals(0L, snap.bytesDone)
        assertEquals(1, snap.failures.size)
        assertEquals("保存失败", snap.failures[0].message)
        assertEquals(listOf(DownloadFailure("1", "a.pdf", "保存失败")), snap.allFailures)
    }

    // ---------- v1.7.2 修复：失败清单导出用全量错误行，不再被最近 30 条截断 ----------

    @Test
    fun v172_allErrorLines_keepsAllFailures_andAppendsExtraNotices() {
        val failures = (0 until 35).map { DownloadFailure("f$it", "f$it.pdf", "HTTP 500") }
        val recentErrors = failures.takeLast(30).map { "${it.name}: ${it.message}" }
        val snap = DownloadSnapshot(
            total = 35,
            failed = 35,
            errors = recentErrors,
            failures = failures.takeLast(30),
            allFailures = failures,
        )

        val all = snap.allErrorLines()
        assertEquals(35, all.size)
        assertEquals("f0.pdf: HTTP 500", all.first())
        assertEquals("f34.pdf: HTTP 500", all.last())
        // 直接拼失败清单时条数和行数都对，不能只导出最近 30 条
        val csv = FailureCsv.build(all)
        assertTrue(csv.contains("失败条数,35"))
        assertTrue(csv.contains("f0.pdf,HTTP 500"))

        // 自动重试被条件守卫中止时 errors 末尾会追加提示，全量行里也要保留
        val withNotice = snap.copy(errors = recentErrors + "自动重试中止：需要 Wi-Fi")
        val all2 = withNotice.allErrorLines()
        assertEquals(36, all2.size)
        assertEquals("自动重试中止：需要 Wi-Fi", all2.last())

        // 没有全量失败明细（旧快照 / 只有 errors）时退回 errors
        assertEquals(listOf("x.pdf: 超时"), DownloadSnapshot(errors = listOf("x.pdf: 超时")).allErrorLines())
        assertTrue(DownloadSnapshot().allErrorLines().isEmpty())
    }
}
