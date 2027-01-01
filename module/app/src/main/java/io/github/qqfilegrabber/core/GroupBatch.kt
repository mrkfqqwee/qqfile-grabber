package io.github.qqfilegrabber.core

/** 一个抓取目标群（多选群用）。 */
data class GroupTarget(val code: Long, val name: String = "") {
    val display: String get() = name.ifBlank { code.toString() }
}

/** 多群扫描进度（聚合计数 + 当前正在扫的群）。 */
data class BatchProgress(
    val groupsTotal: Int = 0,
    val groupsDone: Int = 0,
    val currentGroupCode: Long = 0,
    val currentGroupName: String = "",
    val foldersDone: Int = 0,
    val foldersQueued: Int = 0,
    val filesSeen: Int = 0,
    val matched: Int = 0,
    val matchedBytes: Long = 0,
    val currentFolder: String = "",
)

/** 单个群的扫描结果统计。 */
data class GroupStat(
    val code: Long,
    val name: String,
    val folders: Int = 0,
    val files: Int = 0,
    val matched: Int = 0,
    val matchedBytes: Long = 0,
    val errors: Int = 0,
    val ok: Boolean = true,
)

/** 多群扫描的汇总结果。 */
data class BatchResult(
    val matched: List<MatchEntry> = emptyList(),
    val folders: Int = 0,
    val files: Int = 0,
    val errors: List<String> = emptyList(),
    val cancelled: Boolean = false,
    val elapsedMs: Long = 0,
    val groupStats: List<GroupStat> = emptyList(),
    /** 是否因为达到 [ScanConfig.maxResults]（所有群合计）而提前结束（v1.0.8）。 */
    val hitMaxResults: Boolean = false,
)

/**
 * 多群顺序扫描（纯逻辑）：对每个目标群各跑一遍 [ScanEngine.scan]，把命中与统计聚合起来。
 * - 每个群用各自的 [PageSource]（QQ 侧是 OidbPageSource(api, 群号)）；
 * - 命中条目带 groupCode/groupName（ScanEngine 从 config 写入）；
 * - 错误信息前加「[群名] 」前缀；某个群抛异常只记一条错误，继续后面的群；
 * - 取消时立刻停，返回已经扫到的部分。
 */
object GroupBatch {
    /**
     * 只抓新文件过滤后重算每群的命中统计（v1.2.1）：多群扫描的「各群命中」用过滤后的命中列表
     * 按群号重新数 matched / matchedBytes；folders / files / errors / ok 保持扫描时的结果。
     * （之前只改了总的 matched / matchedBytes，各群命中还是过滤前的数字，前后对不上）
     */
    fun recountStats(stats: List<GroupStat>, matched: List<MatchEntry>): List<GroupStat> {
        if (stats.isEmpty()) return stats
        val byCode = HashMap<Long, MutableList<MatchEntry>>()
        for (m in matched) {
            byCode.getOrPut(m.groupCode) { ArrayList() }.add(m)
        }
        return stats.map { st ->
            val ms = byCode[st.code]
            st.copy(
                matched = ms?.size ?: 0,
                matchedBytes = ms?.sumOf { it.size.coerceAtLeast(0L) } ?: 0L,
            )
        }
    }

    fun scan(
        groups: List<GroupTarget>,
        baseConfig: ScanConfig,
        nowSec: Long,
        sourceFactory: (GroupTarget) -> PageSource,
        isCancelled: () -> Boolean = { false },
        onProgress: (BatchProgress) -> Unit = {},
    ): BatchResult {
        val startedAt = System.currentTimeMillis()
        val allMatched = ArrayList<MatchEntry>()
        val allErrors = ArrayList<String>()
        val stats = ArrayList<GroupStat>()
        var foldersTotal = 0
        var filesTotal = 0
        var bytesTotal = 0L
        var cancelled = false
        var hitMaxResults = false
        val total = groups.size

        for ((i, g) in groups.withIndex()) {
            if (isCancelled()) {
                cancelled = true
                break
            }
            // 「最多抓前 N 个」是所有群合计：先扣掉前面群已经命中的数量，够了就不再扫后面的群
            if (baseConfig.maxResults > 0 && allMatched.size >= baseConfig.maxResults) {
                hitMaxResults = true
                break
            }
            val tag = g.display
            val remaining = if (baseConfig.maxResults > 0) baseConfig.maxResults - allMatched.size else 0
            // v1.3.4：每群上限 perGroupLimit 和全局 maxResults 同时生效——传给单群 ScanEngine 的
            // maxResults 取两者中较小的一个（0 = 不限），到量就让这个群提前停止扫描。
            val perGroup = baseConfig.perGroupLimit.coerceAtLeast(0)
            val localCap: Int = when {
                remaining > 0 && perGroup > 0 -> minOf(remaining, perGroup)
                remaining > 0 -> remaining
                perGroup > 0 -> perGroup
                else -> 0
            }
            val cfg = baseConfig.copy(groupCode = g.code, groupName = g.name, maxResults = localCap)
            val beforeMatched = allMatched.size
            val beforeFolders = foldersTotal
            val beforeFiles = filesTotal
            val beforeBytes = bytesTotal
            try {
                val source = sourceFactory(g)
                val res = ScanEngine.scan(
                    config = cfg,
                    nowSec = nowSec,
                    source = source,
                    isCancelled = isCancelled,
                    onProgress = { p ->
                        onProgress(
                            BatchProgress(
                                groupsTotal = total,
                                groupsDone = i,
                                currentGroupCode = g.code,
                                currentGroupName = g.name,
                                foldersDone = beforeFolders + p.foldersDone,
                                foldersQueued = p.foldersQueued,
                                filesSeen = beforeFiles + p.filesSeen,
                                matched = beforeMatched + p.matched,
                                matchedBytes = beforeBytes + p.matchedBytes,
                                currentFolder = p.currentFolder,
                            ),
                        )
                    },
                )
                val groupBytes = res.matched.sumOf { it.size.coerceAtLeast(0) }
                allMatched.addAll(res.matched)
                foldersTotal += res.folders
                filesTotal += res.files
                bytesTotal += groupBytes
                for (e in res.errors) allErrors.add("[$tag] $e")
                stats.add(
                    GroupStat(
                        code = g.code,
                        name = g.name,
                        folders = res.folders,
                        files = res.files,
                        matched = res.matched.size,
                        matchedBytes = groupBytes,
                        errors = res.errors.size,
                        ok = res.errors.isEmpty(),
                    ),
                )
                // 只有全局 maxResults 用完了才算全局提前结束；只是某群撞到 perGroupLimit 时继续扫下一个群
                val globalHit = baseConfig.maxResults > 0 && allMatched.size >= baseConfig.maxResults
                if (globalHit) hitMaxResults = true
                if (res.cancelled) {
                    cancelled = true
                    break
                }
                // 注意：perGroupLimit > 0 且全局不限（或全局还没满）时，res.hitMaxResults 只代表单群到量，不能 break
                val exhaustedGlobal = globalHit || (baseConfig.maxResults > 0 && baseConfig.maxResults - allMatched.size <= 0)
                if (exhaustedGlobal) break
            } catch (t: Throwable) {
                allErrors.add("[$tag] 扫描异常：${t.javaClass.simpleName}: ${t.message}")
                stats.add(GroupStat(code = g.code, name = g.name, errors = 1, ok = false))
            }
            onProgress(
                BatchProgress(
                    groupsTotal = total,
                    groupsDone = i + 1,
                    currentGroupCode = g.code,
                    currentGroupName = g.name,
                    foldersDone = foldersTotal,
                    foldersQueued = 0,
                    filesSeen = filesTotal,
                    matched = allMatched.size,
                    matchedBytes = bytesTotal,
                    currentFolder = "",
                ),
            )
        }
        return BatchResult(
            matched = allMatched,
            folders = foldersTotal,
            files = filesTotal,
            errors = allErrors,
            cancelled = cancelled,
            elapsedMs = System.currentTimeMillis() - startedAt,
            groupStats = stats,
            hitMaxResults = hitMaxResults,
        )
    }
}
