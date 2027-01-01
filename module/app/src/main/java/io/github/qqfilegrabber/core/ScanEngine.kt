package io.github.qqfilegrabber.core

/** 扫描进度快照（给状态接口/界面轮询用）。 */
data class ScanProgress(
    val foldersDone: Int = 0,
    val foldersQueued: Int = 0,
    val filesSeen: Int = 0,
    val matched: Int = 0,
    val matchedBytes: Long = 0,
    val currentFolder: String = "",
)

data class ScanResult(
    val folders: Int,
    val files: Int,
    val matched: List<MatchEntry>,
    val errors: List<String>,
    val cancelled: Boolean,
    val elapsedMs: Long,
    /** 是否因为达到 [ScanConfig.maxResults] 数量上限而提前结束扫描（v1.0.8）。 */
    val hitMaxResults: Boolean = false,
)

/**
 * 递归扫描群文件的纯逻辑（不碰 Android / QQ，方便 JVM 单测）。
 *
 * 流程：从根目录 "/" 开始 BFS；每个目录循环调用 [PageSource.listPage] 翻页直到 isEnd；
 * 遇到子文件夹入队（复制文件夹）；遇到文件就按 [ScanConfig.matches] 过滤。
 * 有防死循环保护：visited 文件夹、nextIndex 不前进即停、目录/文件/深度上限。
 */
object ScanEngine {
    const val DEFAULT_PAGE_SIZE = 100
    const val MAX_FOLDERS = 2000
    const val MAX_FILES = 200000
    const val MAX_DEPTH = 20
    const val MAX_PAGES_PER_FOLDER = 1000

    private data class FolderTask(val folderId: String, val path: String, val depth: Int)

    fun scan(
        config: ScanConfig,
        nowSec: Long,
        source: PageSource,
        pageSize: Int = DEFAULT_PAGE_SIZE,
        maxFolders: Int = MAX_FOLDERS,
        maxFiles: Int = MAX_FILES,
        isCancelled: () -> Boolean = { false },
        onProgress: (ScanProgress) -> Unit = {},
        // v1.3.0：可注入时钟，方便单测「单群扫描限时」；默认取系统时间
        clock: () -> Long = { System.currentTimeMillis() },
    ): ScanResult {
        val startedAt = clock()
        val errors = ArrayList<String>()
        val matched = ArrayList<MatchEntry>()
        val seenFileIds = HashSet<String>()
        val seenFolders = HashSet<String>()
        val queue = ArrayDeque<FolderTask>()
        queue.add(FolderTask("/", "", 0))
        seenFolders.add("/")
        var foldersDone = 0
        var filesSeen = 0
        var matchedBytes = 0L
        var cancelled = false
        var hitFileLimit = false
        var hitMaxResults = false

        fun emit(current: String) {
            onProgress(
                ScanProgress(
                    foldersDone = foldersDone,
                    foldersQueued = queue.size,
                    filesSeen = filesSeen,
                    matched = matched.size,
                    matchedBytes = matchedBytes,
                    currentFolder = current,
                ),
            )
        }

        fun timeUp(): Boolean = config.maxScanSeconds > 0 && clock() - startedAt >= config.maxScanSeconds * 1000L

        outer@ while (queue.isNotEmpty()) {
            if (isCancelled()) {
                cancelled = true
                break
            }
            // v1.3.0：单群扫描限时——到点后不再继续扫后面的目录（已命中的保留）
            if (timeUp()) {
                errors.add("达到单群扫描时长上限 ${config.maxScanSeconds} 秒，后续未扫描")
                break
            }
            if (foldersDone >= maxFolders) {
                errors.add("达到文件夹上限 $maxFolders，后续目录未扫描")
                break
            }
            val task = queue.removeFirst()
            // v1.2.0：跳过这些目录（剪枝）——命中关键词的文件夹整棵子树都不下探（根目录 "" 永不命中）
            if (config.isPrunedFolder(task.path)) continue
            val label = if (task.path.isEmpty()) "/" else task.path
            emit(label)
            var startIndex = 0
            var pages = 0
            while (true) {
                if (isCancelled()) {
                    cancelled = true
                    break@outer
                }
                if (timeUp()) {
                    errors.add("达到单群扫描时长上限 ${config.maxScanSeconds} 秒，后续未扫描")
                    break@outer
                }
                if (++pages > MAX_PAGES_PER_FOLDER) {
                    errors.add("目录翻页超过上限：$label")
                    break
                }
                var result = source.listPage(task.folderId, startIndex, pageSize)
                if (result is ListPageResult.Error) {
                    // 失败重试一次（OKI 发送超时/偶发错误码很常见）
                    result = source.listPage(task.folderId, startIndex, pageSize)
                }
                when (result) {
                    is ListPageResult.Error -> {
                        errors.add("目录读取失败 $label：${result.message}")
                        break
                    }
                    is ListPageResult.Ok -> {
                        val page = result.page
                        for (item in page.items) {
                            when (item) {
                                is RawItem.FolderItem -> {
                                    if (!config.recursive || task.depth >= MAX_DEPTH) continue
                                    // v1.3.0：最大目录深度（0 = 不限；根目录 0 层，直接子文件夹 1 层）
                                    if (config.maxDepth > 0 && task.depth + 1 > config.maxDepth) continue
                                    val fid = item.folderId
                                    if (fid.isBlank() || !seenFolders.add(fid)) continue
                                    val segment = Formats.pathSegment(item.name, "文件夹_" + fid.takeLast(6))
                                    val childPath = task.path + "/" + segment
                                    queue.add(FolderTask(fid, childPath, task.depth + 1))
                                }
                                is RawItem.FileItem -> {
                                    filesSeen++
                                    if (filesSeen > maxFiles) {
                                        errors.add("达到文件上限 $maxFiles，后续文件未扫描")
                                        hitFileLimit = true
                                        break
                                    }
                                    val e = item.entry
                                    if (e.fileId.isBlank()) continue
                                    if (!seenFileIds.add(e.fileId)) continue
                                    if (config.matches(e, nowSec, task.path)) {
                                        matched.add(
                                            MatchEntry(
                                                fileId = e.fileId,
                                                name = e.name,
                                                folderPath = task.path,
                                                category = FileClassifier.categoryOf(
                                                    if (config.nfkc) java.text.Normalizer.normalize(e.name, java.text.Normalizer.Form.NFKC) else e.name,
                                                ),
                                                size = e.size.coerceAtLeast(0),
                                                busId = e.busId,
                                                uploader = e.uploader,
                                                uploadTimeSec = e.uploadTimeSec,
                                                md5 = e.md5,
                                                groupCode = config.groupCode,
                                                groupName = config.groupName,
                                                downloadTimes = e.downloadTimes,
                                                deadTime = e.deadTime,
                                            ),
                                        )
                                        matchedBytes += e.size.coerceAtLeast(0)
                                        // 达到「最多抓前 N 个」上限：够了就提前收工
                                        if (config.maxResults > 0 && matched.size >= config.maxResults) {
                                            hitMaxResults = true
                                            break@outer
                                        }
                                    }
                                }
                            }
                        }
                        emit(label)
                        if (hitFileLimit) break@outer
                        val next = page.nextIndex
                        if (page.isEnd || page.items.isEmpty() || next <= startIndex) break
                        startIndex = next
                    }
                }
            }
            foldersDone++
        }

        emit("")
        return ScanResult(
            folders = foldersDone,
            files = filesSeen,
            matched = matched,
            errors = errors,
            cancelled = cancelled,
            elapsedMs = (clock() - startedAt).coerceAtLeast(0L),
            hitMaxResults = hitMaxResults,
        )
    }

    /** 按分类统计命中数量/体积：供状态接口返回。 */
    fun statsByCategory(matches: List<MatchEntry>): Map<FileCategory, Pair<Int, Long>> {
        val out = LinkedHashMap<FileCategory, Pair<Int, Long>>()
        for (c in FileCategory.values()) {
            var count = 0
            var bytes = 0L
            for (m in matches) {
                if (m.category == c) {
                    count++
                    bytes += m.size
                }
            }
            if (count > 0) out[c] = count to bytes
        }
        return out
    }
}
