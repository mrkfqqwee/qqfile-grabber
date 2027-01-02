package io.github.qqfilegrabber

import io.github.qqfilegrabber.core.CategoryStatsCsv
import io.github.qqfilegrabber.core.CategoryWeekdayCsv
import io.github.qqfilegrabber.core.CategoryYearCsv
import io.github.qqfilegrabber.core.CategoryMonthCsv
import io.github.qqfilegrabber.core.CategoryQuarterCsv
import io.github.qqfilegrabber.core.CategorySizeCsv
import io.github.qqfilegrabber.core.CategoryExtCsv
import io.github.qqfilegrabber.core.CategoryDownloadCsv
import io.github.qqfilegrabber.core.DayStatsCsv
import io.github.qqfilegrabber.core.DirLayout
import io.github.qqfilegrabber.core.DoneCsv
import io.github.qqfilegrabber.core.DownloadBandStatsCsv
import io.github.qqfilegrabber.core.DownloadFailure
import io.github.qqfilegrabber.core.FailureCsv
import io.github.qqfilegrabber.core.DownloadQueue
import io.github.qqfilegrabber.core.DownloadSnapshot
import io.github.qqfilegrabber.core.DownloadGuard
import io.github.qqfilegrabber.core.DownloadTask
import io.github.qqfilegrabber.core.FileClassifier
import io.github.qqfilegrabber.core.DuplicateCsv
import io.github.qqfilegrabber.core.ExtStatsCsv
import io.github.qqfilegrabber.core.ExtSizeCsv
import io.github.qqfilegrabber.core.ExtMonthCsv
import io.github.qqfilegrabber.core.ExtQuarterCsv
import io.github.qqfilegrabber.core.ExtWeekdayCsv
import io.github.qqfilegrabber.core.ExtYearCsv
import io.github.qqfilegrabber.core.FolderStatsCsv
import io.github.qqfilegrabber.core.FileSink
import io.github.qqfilegrabber.core.FilterReport
import io.github.qqfilegrabber.core.ForceRedownloadSink
import io.github.qqfilegrabber.core.Formats
import io.github.qqfilegrabber.core.GroupBatch
import io.github.qqfilegrabber.core.GroupCategoryCsv
import io.github.qqfilegrabber.core.GroupExtCsv
import io.github.qqfilegrabber.core.GroupMonthCsv
import io.github.qqfilegrabber.core.GroupQuarterCsv
import io.github.qqfilegrabber.core.GroupStat
import io.github.qqfilegrabber.core.GroupSizeCsv
import io.github.qqfilegrabber.core.GroupStatsCsv
import io.github.qqfilegrabber.core.GroupUploaderCsv
import io.github.qqfilegrabber.core.GroupWeekdayCsv
import io.github.qqfilegrabber.core.GroupYearCsv
import io.github.qqfilegrabber.core.GroupTarget
import io.github.qqfilegrabber.core.HtmlReport
import io.github.qqfilegrabber.core.HourStatsCsv
import io.github.qqfilegrabber.core.HourWeekdayCsv
import io.github.qqfilegrabber.core.LargestFilesCsv
import io.github.qqfilegrabber.core.WeekStatsCsv
import io.github.qqfilegrabber.core.WeekdayStatsCsv
import io.github.qqfilegrabber.core.YearStatsCsv
import io.github.qqfilegrabber.core.JobPlanner
import io.github.qqfilegrabber.core.LogExport
import io.github.qqfilegrabber.core.ManifestCsv
import io.github.qqfilegrabber.core.ManifestRow
import io.github.qqfilegrabber.core.MatchEntry
import io.github.qqfilegrabber.core.MonthStatsCsv
import io.github.qqfilegrabber.core.NameList
import io.github.qqfilegrabber.core.NameLenStatsCsv
import io.github.qqfilegrabber.core.PartCleaner
import io.github.qqfilegrabber.core.QuarterStatsCsv
import io.github.qqfilegrabber.core.ScanConfig
import io.github.qqfilegrabber.core.ScanDelta
import io.github.qqfilegrabber.core.ScanStats
import io.github.qqfilegrabber.core.SizeQuarterCsv
import io.github.qqfilegrabber.core.SizeStatsCsv
import io.github.qqfilegrabber.core.SizeMonthCsv
import io.github.qqfilegrabber.core.SizeYearCsv
import io.github.qqfilegrabber.core.SizeWeekdayCsv
import io.github.qqfilegrabber.core.SortMode
import io.github.qqfilegrabber.core.SpaceGuard
import io.github.qqfilegrabber.core.SummaryCsv
import io.github.qqfilegrabber.core.UndoneCsv
import io.github.qqfilegrabber.core.UploaderCategoryCsv
import io.github.qqfilegrabber.core.UploaderExtCsv
import io.github.qqfilegrabber.core.UploaderMonthCsv
import io.github.qqfilegrabber.core.UploaderQuarterCsv
import io.github.qqfilegrabber.core.UploaderDownloadCsv
import io.github.qqfilegrabber.core.UploaderSizeCsv
import io.github.qqfilegrabber.core.UploaderStatsCsv
import io.github.qqfilegrabber.core.UploaderWeekdayCsv
import io.github.qqfilegrabber.core.WeekdayQuarterCsv
import io.github.qqfilegrabber.core.UploaderYearCsv
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 任务控制器：同一时间只跑一个任务（扫描 或 扫描+下载）。
 * 支持一次选多个群：按顺序逐群扫描，命中聚合；下载时每个文件按它所属的群取下载地址、落到各自的群目录。
 * 状态对象全部 @Volatile 快照式更新，GrabServer 随时读取组装 status JSON。
 */
object GrabController {

    data class ScanState(
        val state: String = "idle", // idle / running / done / cancelled / error
        val groupCode: Long = 0,
        val groupName: String = "",
        val groupsTotal: Int = 0,
        val groupsDone: Int = 0,
        val folders: Int = 0,
        val foldersQueued: Int = 0,
        val filesSeen: Int = 0,
        val matched: Int = 0,
        val matchedBytes: Long = 0,
        val currentFolder: String = "",
        val errors: List<String> = emptyList(),
        val elapsedMs: Long = 0,
    )

    data class DlState(
        val state: String = "idle", // idle / running / done / cancelled / error
        val total: Int = 0,
        val done: Int = 0,
        val failed: Int = 0,
        val skipped: Int = 0,
        val bytesTotal: Long = 0,
        val bytesDone: Long = 0,
        val current: List<String> = emptyList(),
        val errors: List<String> = emptyList(),
        // v1.7.2：全量失败错误行（不受最近 30 条限制，导出失败清单用）
        val allErrors: List<String> = emptyList(),
        val saveRoot: String = "",
        val mode: String = "",
    )

    @Volatile
    var state: String = "idle" // idle / scanning / downloading / done / cancelled / error
        private set

    @Volatile
    var scan: ScanState = ScanState()
        private set

    @Volatile
    var groupStats: List<GroupStat> = emptyList()
        private set

    @Volatile
    var download: DlState = DlState()
        private set

    @Volatile
    var matches: List<MatchEntry> = emptyList()
        private set

    @Volatile
    var lastError: String = ""
        private set

    @Volatile
    var lastConfig: ScanConfig? = null
        private set

    /** 当前/最近一次任务的唯一编号（开始时间毫秒），界面用它避免重复记「最近抓取记录」（v1.0.8）。 */
    @Volatile
    var jobId: Long = 0L
        private set

    /** 上一次抓取最终要下载的任务清单 + 配置（v1.1.0：「重试失败项」用它挑出上次没下成功的再下一次）。 */
    @Volatile
    private var lastTasks: List<DownloadTask> = emptyList()

    @Volatile
    private var lastGrabConfig: ScanConfig? = null

    /** v1.6.1：上一次抓取的全量命中（[lastGrabConfig] 同一批次），重试结束自动导出总清单时用它，避免被之后的新扫描覆盖。 */
    @Volatile
    private var lastGrabMatches: List<MatchEntry> = emptyList()

    /** v1.3.3：上一次下载/重试快照里的失败 fileId 集合——「强制重新下载」时失败项的旧文件还在盘上，不能只靠 exists 判断。 */
    @Volatile
    private var lastFailedIds: Set<String> = emptySet()

    /** v1.3.4：上一次成功扫描的命中（用于「较上次扫描」对比；只存在内存里，QQ 重启后重新累计）。 */
    @Volatile
    private var previousScanMatches: List<MatchEntry>? = null

    /** v1.3.4：本次扫描对比上一次成功扫描的新增 / 消失 / 大小变化；没有上一次扫描时为 null。 */
    @Volatile
    var scanDelta: ScanDelta? = null
        private set

    /** v1.3.4：上一次扫描的目标群列表，「直接抓取上次扫描结果」按群构造下载链接用。 */
    @Volatile
    private var lastScanTargets: List<GroupTarget> = emptyList()

    private val cancelFlag = AtomicBoolean(false)
    private val jobLock = Any()
    private var jobThread: Thread? = null

    fun isBusy(): Boolean = state == "scanning" || state == "downloading"

    fun startScan(cfg: ScanConfig, groups: List<GroupTarget> = emptyList()) = startJob(cfg, grab = false, extraGroups = groups)

    fun startGrab(cfg: ScanConfig, groups: List<GroupTarget> = emptyList()) = startJob(cfg, grab = true, extraGroups = groups)

    /** 目标群列表：优先用多选的 groups；没传就退回到 config 里的单群 groupCode。 */
    private fun normalizeTargets(cfg: ScanConfig, extra: List<GroupTarget>): List<GroupTarget> {
        val src = if (extra.isNotEmpty()) extra else listOf(GroupTarget(cfg.groupCode, cfg.groupName))
        return src.filter { it.code > 0L }.distinctBy { it.code }
    }

    @Synchronized
    fun stop(): Boolean {
        if (!isBusy()) return false
        cancelFlag.set(true)
        GrabLog.i("收到停止指令，正在取消当前任务")
        return true
    }

    private fun startJob(cfg: ScanConfig, grab: Boolean, extraGroups: List<GroupTarget>) {
        synchronized(jobLock) {
            if (isBusy()) throw IllegalStateException("已有任务在运行，请先停止或等待结束")
            val targets = normalizeTargets(cfg, extraGroups)
            if (targets.isEmpty()) throw IllegalArgumentException("群号无效")
            cancelFlag.set(false)
            jobId = System.currentTimeMillis()
            lastError = ""
            matches = emptyList()
            groupStats = emptyList()
            lastConfig = cfg
            lastScanTargets = targets
            scanDelta = null
            scan = ScanState(
                state = "running",
                groupCode = targets.first().code,
                groupName = targets.first().name,
                groupsTotal = targets.size,
                groupsDone = 0,
            )
            // v1.4.9 修复：idle 不再提前构造 AndroidFileSink 取 saveRoot（只扫描时会在 Download 建目录写 .write_probe）；
            // 真正开始下载时 downloadMatches 会重新写入 saveRoot/mode
            download = DlState(state = "idle")
            state = "scanning"
            val th = Thread({ runJob(cfg, targets, grab) }, "qqgrab-job")
            th.isDaemon = true
            jobThread = th
            th.start()
        }
    }

    private fun currentRootDisplay(): String = runCatching {
        HostEnv.appContext?.let { AndroidFileSink(it).rootDisplay }
    }.getOrNull().orEmpty()

    private fun runJob(cfg: ScanConfig, targets: List<GroupTarget>, grab: Boolean) {
        try {
            val cl = HostEnv.classLoader ?: throw IllegalStateException("宿主 ClassLoader 未就绪")
            val pb = Pb(cl)
            val oidb = OidbClient(pb)
            val api = GroupFileApi(pb, oidb)
            val nowSec = System.currentTimeMillis() / 1000L

            // v1.4.5：只抓重复文件是先扫描、后按重复组过滤的；如果扫描阶段就按 maxResults/perGroupLimit
            // 提前截断，前面全是唯一文件时可能直接截成 0 个，后面的重复组根本扫不到。
            // 所以勾了「只抓重复文件」又有数量上限时，先放开扫描上限，等重复过滤完再按上限裁剪。
            val deferCaps = cfg.duplicatesOnly && (cfg.maxResults > 0 || cfg.perGroupLimit > 0)
            val scanCfg = if (deferCaps) cfg.copy(maxResults = 0, perGroupLimit = 0) else cfg
            val result = GroupBatch.scan(
                groups = targets,
                baseConfig = scanCfg,
                nowSec = nowSec,
                sourceFactory = { g -> OidbPageSource(api, g.code) },
                isCancelled = { cancelFlag.get() },
                onProgress = { p ->
                    scan = scan.copy(
                        groupsTotal = p.groupsTotal,
                        groupsDone = p.groupsDone,
                        groupCode = p.currentGroupCode,
                        groupName = p.currentGroupName,
                        folders = p.foldersDone,
                        foldersQueued = p.foldersQueued,
                        filesSeen = p.filesSeen,
                        matched = p.matched,
                        matchedBytes = p.matchedBytes,
                        currentFolder = p.currentFolder,
                    )
                },
            )
            groupStats = result.groupStats
            matches = result.matched
            val matchedBytes = result.matched.sumOf { it.size.coerceAtLeast(0) }
            scan = scan.copy(
                state = if (result.cancelled) "cancelled" else "done",
                groupsTotal = targets.size,
                groupsDone = result.groupStats.size,
                folders = result.folders,
                filesSeen = result.files,
                matched = result.matched.size,
                matchedBytes = matchedBytes,
                errors = result.errors,
                elapsedMs = result.elapsedMs,
            )
            if (result.hitMaxResults && cfg.maxResults > 0) {
                GrabLog.i("已达到数量上限：命中 ${result.matched.size} 个（上限 ${cfg.maxResults}），扫描提前结束")
            }
            if (targets.size <= 1) {
                GrabLog.i("扫描结束：目录 ${result.folders}，文件 ${result.files}，命中 ${result.matched.size}（${Formats.size(matchedBytes)}），用时 ${result.elapsedMs}ms，取消=${result.cancelled}")
            } else {
                GrabLog.i("扫描结束（${targets.size} 个群）：目录 ${result.folders}，文件 ${result.files}，命中 ${result.matched.size}（${Formats.size(matchedBytes)}），用时 ${result.elapsedMs}ms，取消=${result.cancelled}")
                for (st in result.groupStats) {
                    GrabLog.i(" · 群 ${st.name.ifBlank { st.code.toString() }}：命中 ${st.matched} / 文件 ${st.files} / 目录 ${st.folders} / 错误 ${st.errors}")
                }
            }

            if (result.cancelled || cancelFlag.get()) {
                // 还处在扫描阶段就取消了：下载从没开始过，download 保持 idle（否则界面会误显示「下载已取消」）
                state = "cancelled"
                return
            }

            // v1.4.3：扫描对比 / 只抓新增 / 只抓新文件都基于同一个「本次扫描完整命中」。
            // 之前先用「只抓新文件」剔掉本地已有的再算 delta 和基准，导致：
            // 1) 较上次扫描的新增/消失随本地下载状态乱跳；2) 用户取消「只抓新文件」后，之前下过的文件会被当成新增。
            val scanned = result.matched
            var effective = scanned
            // v1.3.4：扫描对比（只和上一次成功完成的扫描比；取消 / 出错的不更新基准）
            if (scan.state == "done") {
                val prev = previousScanMatches
                val delta = if (prev != null) ScanDelta.compare(prev, scanned) else null
                scanDelta = delta
                // 基准用本次完整命中（过滤前），这样下一次「较上次扫描」不会把已被剔掉的当成新增
                previousScanMatches = scanned
                // v1.4.2：只抓较上次扫描新增的文件——第一次扫描没有对比基准时不过滤，从第二次扫描起只保留新增项
                if (cfg.onlyAdded) {
                    if (prev != null && delta != null) {
                        val added = delta.added
                        val removed = scanned.size - added.size
                        if (removed > 0) {
                            effective = added
                            matches = effective
                            groupStats = GroupBatch.recountStats(groupStats, effective)
                            scan = scan.copy(
                                matched = effective.size,
                                matchedBytes = effective.sumOf { it.size.coerceAtLeast(0) },
                            )
                            GrabLog.i("只抓新增：较上次扫描未新增的 $removed 个已剔除，剩 ${effective.size} 个")
                        }
                    } else {
                        GrabLog.i("只抓新增：第一次扫描还没有对比基准，本次不剔除（从下次扫描起生效）")
                    }
                }
            }
            // v1.4.4：只抓重复文件——按文件名（默认）或按 MD5 归组，只保留出现 ≥2 次的条目；放在只抓新增之后、只抓新文件之前。
            if (cfg.duplicatesOnly && effective.isNotEmpty()) {
                val dup = JobPlanner.keepDuplicates(effective, byMd5 = cfg.duplicatesByMd5)
                val removed = effective.size - dup.size
                if (removed > 0) {
                    effective = dup
                    matches = effective
                    groupStats = GroupBatch.recountStats(groupStats, effective)
                    scan = scan.copy(
                        matched = effective.size,
                        matchedBytes = effective.sumOf { it.size.coerceAtLeast(0) },
                    )
                    val byWhat = if (cfg.duplicatesByMd5) "MD5" else "文件名"
                    GrabLog.i("只抓重复文件：非重复的 $removed 个已剔除，剩 ${effective.size} 个（按${byWhat}判定）")
                }
            }
            // v1.4.5：重复过滤完再套数量上限（全局 maxResults + 每群 perGroupLimit 同时生效，保持原顺序）
            if (deferCaps && effective.isNotEmpty()) {
                val limited = JobPlanner.limitResults(effective, cfg.maxResults, cfg.perGroupLimit)
                if (limited.size != effective.size) {
                    val cut = effective.size - limited.size
                    effective = limited
                    matches = effective
                    groupStats = GroupBatch.recountStats(groupStats, effective)
                    scan = scan.copy(
                        matched = effective.size,
                        matchedBytes = effective.sumOf { it.size.coerceAtLeast(0) },
                    )
                    GrabLog.i("只抓重复文件：按数量上限保留 ${effective.size} 个（全局最多 ${cfg.maxResults} / 每群最多 ${cfg.perGroupLimit}，剔除 $cut 个）")
                }
            }
            // 只抓新文件（v1.2.0）：把本地已经有的（台账/文件在盘）从命中里剔除，预览 / 统计 / 下载计划都用剔除后的结果。
            // 和「强制重新下载」同时勾时以强制重新下载为准（只抓新文件不生效）。
            if (cfg.onlyNew && !cfg.forceRedownload && effective.isNotEmpty()) {
                val ctx0 = HostEnv.appContext ?: throw IllegalStateException("宿主 Context 未就绪")
                val probeSink = AndroidFileSink(ctx0)
                val preTasks = buildTasks(cfg, effective)
                val fresh = JobPlanner.retryPending(preTasks) { probeSink.exists(it) }
                val freshIds = fresh.mapTo(HashSet()) { it.match.fileId }
                val filtered = effective.filter { it.fileId in freshIds }
                val removed = effective.size - filtered.size
                if (removed > 0) {
                    effective = filtered
                    matches = effective
                    // v1.2.1：各群命中也要按过滤后的重算（之前只改了总数，多群「各群命中」还是过滤前的数）
                    groupStats = GroupBatch.recountStats(groupStats, effective)
                    scan = scan.copy(
                        matched = effective.size,
                        matchedBytes = effective.sumOf { it.size.coerceAtLeast(0) },
                    )
                    GrabLog.i("只抓新文件：已下载过的 $removed 个已剔除，剩 ${effective.size} 个")
                }
            }
            if (!grab) {
                state = "done"
                return
            }

            downloadMatches(cfg, effective)
        } catch (t: Throwable) {
            lastError = "${t.javaClass.simpleName}: ${t.message}"
            GrabLog.w("任务异常：$lastError")
            if (state == "scanning") scan = scan.copy(state = "error", errors = scan.errors + lastError)
            // v1.1.1：出错时把「正在下载」也清掉，界面不再挂着已经停掉的线程名
            if (state == "downloading") download = download.copy(state = "error", current = emptyList())
            state = "error"
        }
    }

    /**
     * 直接抓取上一次扫描成功的命中列表（v1.3.4）：不重新扫群目录，省掉第二次全量扫描；
     * 下载计划 / 去重 / 排序 / 预算 / 空间检查等完全复用上次扫描时的配置。
     * 只在上次扫描 state=done 且命中非空时可用；已有任务在跑 / 没有扫描结果时抛 [IllegalStateException]。
     * @return 这次准备下载的命中个数
     */
    fun startGrabFromLastScan(): Int {
        synchronized(jobLock) {
            if (isBusy()) throw IllegalStateException("已有任务在运行，请先停止或等待结束")
            val cfg = lastConfig
            val snapMatches = matches
            val snapScan = scan
            if (cfg == null || snapMatches.isEmpty() || snapScan.state != "done") {
                throw IllegalStateException("还没有可用的扫描结果，请先点「扫描匹配文件」")
            }
            val targets = lastScanTargets.ifEmpty { listOf(GroupTarget(cfg.groupCode, cfg.groupName)) }
            cancelFlag.set(false)
            jobId = System.currentTimeMillis()
            lastError = ""
            download = DlState(
                state = "running",
                total = snapMatches.size,
                bytesTotal = snapMatches.sumOf { it.size.coerceAtLeast(0) },
                saveRoot = currentRootDisplay(),
            )
            state = "downloading"
            GrabLog.i("直接抓取上次扫描结果：${snapMatches.size} 个命中，跳过重新扫描（上次扫描群数 ${targets.size}）")
            val th = Thread({ runGrabFromLastScan(cfg, snapMatches) }, "qqgrab-grab-last")
            th.isDaemon = true
            jobThread = th
            th.start()
            return snapMatches.size
        }
    }

    private fun runGrabFromLastScan(cfg: ScanConfig, effective: List<MatchEntry>) {
        try {
            downloadMatches(cfg, effective)
        } catch (t: Throwable) {
            lastError = "${t.javaClass.simpleName}: ${t.message}"
            GrabLog.w("直接抓取上次扫描结果异常：$lastError")
            download = download.copy(state = "error", current = emptyList())
            state = "error"
        }
    }

    /**
     * 下载阶段（v1.3.4 从 runJob 抽出）：按 [effective] 的命中列表做去重 → 排序 → 预算 → 空间检查 → 下载 → 写清单。
     * 调用前 state 应为 scanning（新任务）或 downloading（复用上次扫描结果）；出错由调用方的 catch 收尾。
     */
    private fun downloadMatches(cfg: ScanConfig, effective: List<MatchEntry>) {
        // ---- 开始下载 ----
        val cl = HostEnv.classLoader ?: throw IllegalStateException("宿主 ClassLoader 未就绪")
        val pb = Pb(cl)
        val api = GroupFileApi(pb, OidbClient(pb))
        // v1.2.1：Context / 保存目录挪到真正要下载时再拿——只扫描（没勾「只抓新文件」）不再要求宿主 Context，
        // 也不会在只扫描时顺手去 Download 里建目录、写探测文件（恢复 v1.1.1 的只读扫描行为）
        val ctx = HostEnv.appContext ?: throw IllegalStateException("宿主 Context 未就绪")
        val rawSink = AndroidFileSink(ctx)
        // v1.4.0 下载条件限制：仅 Wi-Fi / 仅充电；不满足直接中止，不偷偷跑流量/耗电
        val guardErr = netGuardError(cfg)
        if (guardErr != null) {
            lastError = guardErr
            // v1.4.1 修复：被下载条件拦下时清掉上一次的下载任务记录，避免「重试失败项」误补下旧任务
            lastTasks = emptyList()
            lastGrabConfig = null
            lastGrabMatches = emptyList()
            lastFailedIds = emptySet()
            GrabLog.w("下载中止：$guardErr")
            download = DlState(state = "error", saveRoot = rawSink.rootDisplay, mode = rawSink.mode.label)
            state = "error"
            return
        }
        // 强制重新下载（v1.1.0）：下载队列看到的是「本地没有」，已下载过的也会重新下一遍；
        // 写清单/查状态仍然用真正的 rawSink
        val sink: FileSink = if (cfg.forceRedownload) ForceRedownloadSink(rawSink) else rawSink
        // 下载计划（v1.0.8）：去重（可选）→ 排序 → 数量/体积上限
        var planned = effective
        if (cfg.dedupe) planned = JobPlanner.dedupe(planned, cfg.dedupeKeep, cfg.dedupeByName)
        // v1.7.22：扩展名排序跟随全半角归一化开关，和筛选 / 目录 / 预览排序同口径
        planned = JobPlanner.sort(planned, cfg.sortMode, cfg.nfkc)
        val builtTasks = buildTasks(cfg, planned)
        // v1.4.0：每群体积上限（先按群各自算，再算全局体积上限）
        val groupBudgeted = JobPlanner.applyGroupBudget(builtTasks, cfg.perGroupMaxBytes) { sink.exists(it) }
        // v1.0.9：已下载过（队列里会直接跳过）的文件不占体积预算，避免把真正要下的文件挤掉
        val tasks = JobPlanner.applyBudget(groupBudgeted, cfg.maxTotalBytes) { sink.exists(it) }
        if (planned.size != effective.size || groupBudgeted.size != builtTasks.size || tasks.size != groupBudgeted.size) {
            val groupCap = if (cfg.perGroupMaxBytes > 0) "，每群上限 ${Formats.size(cfg.perGroupMaxBytes)}" else ""
            GrabLog.i("下载计划：命中 ${effective.size} 个 → 去重后 ${planned.size} 个 → 预算/上限后 ${tasks.size} 个$groupCap（顺序：${SortMode.labelOf(cfg.sortMode)}，目录：${DirLayout.labelOf(cfg.dirLayout)}${if (cfg.dirLayout == DirLayout.TEMPLATE.key && cfg.dirTemplate.isNotBlank()) "（模板 ${cfg.dirTemplate}）" else ""}）")
        }
        if (cfg.fileNameTemplate.isNotBlank()) GrabLog.i("保存文件名模板：${cfg.fileNameTemplate}")
        if (cfg.forceRedownload) GrabLog.i("强制重新下载已开启：已下载过的文件也会重新下一遍")
        lastTasks = tasks
        lastGrabConfig = cfg
        lastGrabMatches = effective
        lastFailedIds = emptySet()
        // v1.2.1：空间检查只算真正要写盘的任务——本地已有、队列里会直接跳过的任务不占新空间。
        // 之前把跳过的也算进去，已经下过大半再重抓时会被误判「存储空间不足」直接中止。
        val needBytes = JobPlanner.downloadBytes(tasks) { sink.exists(it) }
        // 进度条用的总字节仍是全部任务：队列把跳过的任务字节也记进 bytesDone，进度才能走到 100%
        val progressBytes = tasks.sumOf { it.match.size.coerceAtLeast(0) }
        // 下载前剩余空间检查（v1.2.0）：可用空间 < 要下的总量 + 32MB 余量就中止，不把手机存储写满
        val availBytes = runCatching {
            val probe = when (rawSink.mode) {
                AndroidFileSink.Mode.MEDIASTORE -> ctx.cacheDir.absolutePath
                AndroidFileSink.Mode.APP_EXTERNAL -> (ctx.getExternalFilesDir(null) ?: ctx.filesDir).absolutePath
                AndroidFileSink.Mode.DIRECT -> runCatching { HostEnv.saveRoot().absolutePath }.getOrNull() ?: ctx.filesDir.absolutePath
            }
            android.os.StatFs(probe).availableBytes
        }.getOrNull()
        val spaceErr = if (availBytes != null) SpaceGuard.check(availBytes, needBytes) else null
        if (spaceErr != null) {
            lastError = spaceErr
            GrabLog.w("下载中止：$spaceErr")
            download = DlState(
                state = "error",
                total = tasks.size,
                bytesTotal = needBytes,
                saveRoot = rawSink.rootDisplay,
                mode = rawSink.mode.label,
            )
            state = "error"
            return
        }
        download = DlState(
            state = "running",
            total = tasks.size,
            bytesTotal = progressBytes,
            saveRoot = rawSink.rootDisplay,
            mode = rawSink.mode.label,
        )
        state = "downloading"
        GrabLog.i("开始下载 ${tasks.size} 个文件 → ${rawSink.rootDisplay}（${rawSink.mode.label}）")
        if (cfg.autoRetry > 0) GrabLog.i("失败自动重试：最多 ${cfg.autoRetry.coerceIn(0, 3)} 轮")
        if (cfg.speedLimitKbps > 0) GrabLog.i("下载限速：${cfg.speedLimitKbps} KB/s")
        if (cfg.verifyMd5) GrabLog.i("MD5 校验已开启：群文件条目带 MD5 的下载完成后自动核对")

        val backend = QqDownloadBackend(api, cfg.groupCode, cfg.speedLimitKbps.coerceAtLeast(0).toLong() * 1024L)
        val snapshot = runDownloads(tasks, sink, backend, cfg)
        // v1.7.1：用全量失败明细（snapshot.allFailures），不用只有最近 30 条的 snapshot.failures——
        // 失败超过 30 个且勾了「强制重新下载」时，旧文件还在盘上，更早的失败项否则会从「重试失败项」里漏掉
        lastFailedIds = snapshot.allFailures.mapTo(HashSet()) { it.fileId }
        val cancelled = cancelFlag.get()
        download = download.copy(
            state = if (cancelled) "cancelled" else "done",
            done = snapshot.done,
            failed = snapshot.failed,
            skipped = snapshot.skipped,
            bytesDone = snapshot.bytesDone,
            current = emptyList(),
            errors = snapshot.errors,
            // v1.7.2：失败项超过 30 个时，导出失败清单也要拿到全量明细
            allErrors = snapshot.allErrorLines(),
        )
        state = if (cancelled) "cancelled" else "done"

        // 写下载清单 CSV（UTF-8 BOM）：每个群写到自己群目录下的一份
        // v1.7.1：清单用全量失败明细，失败项超过 30 个时更早的失败也能写上「失败」和错误原因
        writeDownloadManifest(rawSink, tasks, snapshot.allFailures, cancelled, cfg, "清单", "下载清单已写入")
        autoExportFailuresIfNeeded(rawSink, snapshot.allErrorLines(), snapshot.failed, cancelled, cfg)
        autoExportSummaryIfNeeded(rawSink, cancelled, cfg, effective)
        autoExportHtmlIfNeeded(rawSink, cancelled, cfg, effective)
        autoCleanPartsIfNeeded(rawSink, cfg)
        GrabLog.i("下载结束：完成 ${snapshot.done}，跳过 ${snapshot.skipped}，失败 ${snapshot.failed}")
    }

    /**
     * 跑下载队列（v1.2.0 带「失败自动重试 N 轮」）：第一轮下全部任务；之后每轮只用
     * [JobPlanner.retryFailedInRound] 按上一轮全量失败明细挑出失败任务，最多补 cfg.autoRetry 轮（0~3）。
     * 进度跨轮累加：done / skipped / bytesDone 是累计值，failed 是最后一轮剩下的失败数，errors 是最后一轮的。
     */
    private fun runDownloads(
        tasks: List<DownloadTask>,
        sink: FileSink,
        backend: QqDownloadBackend,
        cfg: ScanConfig,
    ): DownloadSnapshot {
        val bytesTotalAll = tasks.sumOf { it.match.size.coerceAtLeast(0) }
        if (tasks.isEmpty()) return DownloadSnapshot(total = 0, bytesTotal = 0)
        val maxRounds = cfg.autoRetry.coerceIn(0, 3)
        var pending = tasks
        var round = 0
        var last = DownloadSnapshot(total = tasks.size, bytesTotal = bytesTotalAll)
        while (true) {
            if (round > 0) {
                // v1.4.1 修复：自动重试每轮开始前重新检查仅 Wi-Fi / 仅充电，中途断网/拔充电器不再继续补下
                val guardErr = netGuardError(cfg)
                if (guardErr != null) {
                    lastError = guardErr
                    GrabLog.w("自动重试中止：$guardErr")
                    last = last.copy(errors = last.errors + "自动重试中止：$guardErr")
                    break
                }
                GrabLog.i("自动重试第 $round / $maxRounds 轮：补下 ${pending.size} 个文件")
            }
            val base = last
            val snap = DownloadQueue.run(
                tasks = pending,
                backend = backend,
                sink = sink,
                concurrency = cfg.concurrency.coerceIn(1, 4),
                isCancelled = { cancelFlag.get() },
                onUpdate = { s ->
                    download = download.copy(
                        done = base.done + s.done,
                        failed = s.failed,
                        skipped = base.skipped + s.skipped,
                        bytesTotal = bytesTotalAll,
                        bytesDone = base.bytesDone + s.bytesDone,
                        current = s.current,
                        errors = s.errors,
                        allErrors = s.allErrorLines(),
                    )
                },
                verifyMd5 = cfg.verifyMd5,
            )
            // v1.3.3：用 mergeRound 合并，保留最后一轮的 failures（之前手动 new DownloadSnapshot 漏了它）
            last = DownloadQueue.mergeRound(base, snap)
            if (cancelFlag.get() || snap.failed <= 0 || round >= maxRounds) break
            // v1.7.2 修复：按本轮全量失败明细挑要补下的任务；不能用 sink.exists——强制重新下载时
            // ForceRedownloadSink.exists 恒 false，会把本轮已经下载成功的任务也全部重下一遍
            val retry = JobPlanner.retryFailedInRound(pending, snap.allFailures.ifEmpty { snap.failures })
            if (retry.isEmpty()) break
            round++
            pending = retry
        }
        return last
    }

    /**
     * 写下载清单 CSV（UTF-8 BOM）：每个群写到自己的群目录下 `<filePrefix>_<时间>.csv`（v1.1.1 从 runJob 抽出，
     * runJob 传「清单」，runRetry 传「清单_重试」——之前重试下载完不写清单，失败项补下成功后旧清单里还永远写着「失败」）。
     */
    private fun writeDownloadManifest(
        rawSink: AndroidFileSink,
        tasks: List<DownloadTask>,
        failures: List<DownloadFailure>,
        cancelled: Boolean,
        cfg: ScanConfig,
        manifestPrefix: String,
        logLabel: String,
    ) {
        runCatching {
            val rows = tasks.map { t ->
                // v1.4.1 修复：本次失败优先（强制重新下载时旧文件还在盘上，不能把失败项写成「已完成」）
                val failMsg = failures.firstOrNull { it.fileId == t.match.fileId }?.message
                val ok = failMsg == null && rawSink.exists(t)
                ManifestRow(
                    name = t.match.name,
                    size = t.match.size,
                    uploader = t.match.uploader,
                    uploadTimeSec = t.match.uploadTimeSec,
                    folderPath = t.match.folderPath,
                    category = t.match.category.label,
                    localPath = rawSink.donePath(t.match.fileId) ?: if (ok) rawSink.finalPath(t) else "",
                    md5 = t.match.md5,
                    fileId = t.match.fileId,
                    status = ManifestCsv.statusOf(failed = failMsg != null, exists = ok, cancelled = cancelled),
                    // v1.3.1：按 fileId 精确对失败原因，不再按文件名前缀匹配/按第一个 ": " 切
                    // （同名文件会互相串错误；文件名里带 ": " 会把原因切残缺）
                    error = failMsg.orEmpty(),
                )
            }
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val byGroup = tasks.indices.groupBy { i ->
                val m = tasks[i].match
                val gCode = if (m.groupCode > 0L) m.groupCode else cfg.groupCode
                val gName = m.groupName.ifBlank { "群" }
                gCode to gName
            }
            for ((gk, idxs) in byGroup) {
                val groupDir = Formats.groupDirName(gk.second, gk.first)
                rawSink.writeText("$groupDir/${manifestPrefix}_$ts.csv", ManifestCsv.toCsv(idxs.map { rows[it] }))?.let {
                    GrabLog.i("$logLabel：$it")
                }
            }
        }
    }

    /** v1.4.2：任务结束后自动清理残留的 .part 临时文件（下载 / 重试结束、取消后调用；失败只记日志不影响任务结果）。 */
    private fun autoCleanPartsIfNeeded(rawSink: AndroidFileSink, cfg: ScanConfig) {
        if (!cfg.autoCleanParts) return
        try {
            val r = rawSink.cleanParts()
            GrabLog.i("自动清理残留 .part 临时文件：${r.count} 个（释放 ${Formats.size(r.bytes)}）")
        } catch (t: Throwable) {
            GrabLog.w("自动清理 .part 临时文件失败：${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /**
     * 导出命中文件 HTML 报告（v1.4.2）：把当前扫描命中写成 保存根目录/扫描报告_时间.html（离线单文件，可搜索/排序）。
     * 没有命中或写盘失败返回 null。
     */
    fun exportHtmlReport(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val path = sink.writeText("扫描报告_$ts.html", HtmlReport.build(list, System.currentTimeMillis() / 1000L))
            if (path != null) GrabLog.i("HTML 报告已导出：$path")
            path
        }.getOrNull()
    }

    /**
     * 导出纯文件名列表 TXT（v1.4.4）：把当前扫描命中的文件名每行一个写到 保存根目录/文件名列表_时间.txt。
     * 没有命中或写盘失败返回 null。
     */
    fun exportNameList(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val path = sink.writeText("文件名列表_$ts.txt", NameList.build(list))
            if (path != null) GrabLog.i("文件名列表已导出：$path")
            path
        }.getOrNull()
    }

    /**
     * 导出还没下载的文件名 TXT（v1.4.6）：和「预览只看还没下载」同一套已下载判定，
     * 过滤掉本地已有的命中后写到 保存根目录/未下载文件名_时间.txt，每行一个文件名。
     * 没有命中、全部已下载或写盘失败返回 null。
     */
    fun exportUndoneNameList(): String? {
        val all = matches
        if (all.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            // v1.7.9 修复：先用只读台账判定过滤，只有真有文件要写时才构造 AndroidFileSink（不再提前探测/碰保存目录）
            val undone = ScanStats.onlyUndone(all) { m -> AndroidFileSink.isDownloadedReadOnly(ctx, m.fileId) }
            if (undone.isEmpty()) {
                null
            } else {
                val sink = AndroidFileSink(ctx)
                val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val path = sink.writeText("未下载文件名_$ts.txt", NameList.build(undone))
                if (path != null) GrabLog.i("未下载文件名列表已导出：$path（${undone.size} 个）")
                path
            }
        }.getOrNull()
    }

    /**
     * 导出重复文件清单 CSV（v1.4.8）：按上次扫描配置里的「重复文件按 MD5 判定」开关，
     * 把重复出现 ≥2 次的命中写到 保存根目录/重复文件_时间.csv；没有重复或写盘失败返回 null。
     */
    fun exportDuplicateCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        val byMd5 = lastConfig?.duplicatesByMd5 == true
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val r = DuplicateCsv.build(list, byMd5)
            if (!r.hasDuplicates) {
                null
            } else {
                val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val path = sink.writeText("重复文件_$ts.csv", r.csv)
                if (path != null) {
                    GrabLog.i("重复文件清单已导出：$path（${r.groups} 组 / ${r.files} 个，${if (byMd5) "按 MD5" else "按文件名"}）")
                }
                path
            }
        }.getOrNull()
    }

    /**
     * 导出扩展名统计 CSV（v1.4.8）：把当前命中按扩展名汇总写到 保存根目录/扩展名统计_时间.csv；
     * 没有命中或写盘失败返回 null。
     */
    fun exportExtStatsCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            // v1.4.9 修复：和上次扫描的 NFKC 开关保持一致（否则全角点/全角后缀在统计表里被算成「无后缀」）
            val nfkc = lastConfig?.nfkc == true
            val rows = ExtStatsCsv.rows(list, nfkc)
            val path = sink.writeText("扩展名统计_$ts.csv", ExtStatsCsv.build(list, nfkc))
            if (path != null) GrabLog.i("扩展名统计已导出：$path（${rows.size} 种扩展名 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出上传者统计 CSV（v1.4.9）：把当前命中按上传者汇总写到 保存根目录/上传者统计_时间.csv；
     * 没有命中或写盘失败返回 null。
     */
    fun exportUploaderStatsCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = UploaderStatsCsv.rows(list)
            val path = sink.writeText("上传者统计_$ts.csv", UploaderStatsCsv.build(list))
            if (path != null) GrabLog.i("上传者统计已导出：$path（${rows.size} 位上传者 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出上传月份统计 CSV（v1.4.9）：把当前命中按上传年月汇总写到 保存根目录/上传月份统计_时间.csv；
     * 没有命中或写盘失败返回 null。
     */
    fun exportMonthStatsCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = MonthStatsCsv.rows(list)
            val path = sink.writeText("上传月份统计_$ts.csv", MonthStatsCsv.build(list))
            if (path != null) GrabLog.i("上传月份统计已导出：$path（${rows.size} 个月份 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按群统计 CSV（v1.4.9）：把最近一次扫描/抓取时每个群的统计写到 保存根目录/按群统计_时间.csv；
     * 还没有各群统计（没扫过或旧任务）或写盘失败返回 null。
     */
    fun exportGroupStatsCsv(): String? {
        val stats = groupStats.toList()
        if (stats.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val path = sink.writeText("按群统计_$ts.csv", GroupStatsCsv.build(stats))
            if (path != null) GrabLog.i("按群统计已导出：$path（${stats.size} 个群）")
            path
        }.getOrNull()
    }

    /**
     * 导出未下载清单 CSV（v1.5.0）：把当前命中里本地还没下载过的文件写到 保存根目录/未下载清单_时间.csv；
     * 已下载判定和「预览只看还没下载」「未下载文件名」同一套只读台账口径。
     * 没有命中、全部已下载或写盘失败返回 null。
     */
    fun exportUndoneCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val undoneRows = UndoneCsv.rows(list) { m -> AndroidFileSink.isDownloadedReadOnly(ctx, m.fileId) }
            if (undoneRows.isEmpty()) return null
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            // v1.5.1 修复：用上面已经算好的 undoneRows 直接拼 CSV，不再查第二遍台账（避免两次判定不一致）
            val path = sink.writeText("未下载清单_$ts.csv", UndoneCsv.buildRows(undoneRows))
            if (path != null) GrabLog.i("未下载清单已导出：$path（${undoneRows.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出已下载清单 CSV（v1.7.3）：把当前命中里本地已经下载过的文件写到 保存根目录/已下载清单_时间.csv；
     * 已下载判定和「预览只看已下载」「未下载清单」同一套只读台账口径，和未下载清单互补。
     * 没有命中、全部未下载或写盘失败返回 null。
     */
    fun exportDoneCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val doneRows = DoneCsv.rows(list) { m -> AndroidFileSink.isDownloadedReadOnly(ctx, m.fileId) }
            if (doneRows.isEmpty()) return null
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val path = sink.writeText("已下载清单_$ts.csv", DoneCsv.buildRows(doneRows))
            if (path != null) GrabLog.i("已下载清单已导出：$path（${doneRows.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出已下载文件名列表 TXT（v1.7.7）：和「导出已下载清单 CSV」同一套已下载判定，
     * 过滤出本地已有的命中后写到 保存根目录/已下载文件名_时间.txt，每行一个文件名。
     * 没有命中、全部未下载或写盘失败返回 null。
     */
    fun exportDoneNameList(): String? {
        val all = matches
        if (all.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            // v1.7.9 修复：先用只读台账判定过滤，只有真有文件要写时才构造 AndroidFileSink（不再提前探测/碰保存目录）
            val done = ScanStats.onlyDownloaded(all) { m -> AndroidFileSink.isDownloadedReadOnly(ctx, m.fileId) }
            if (done.isEmpty()) {
                null
            } else {
                val sink = AndroidFileSink(ctx)
                val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val path = sink.writeText("已下载文件名_$ts.txt", NameList.build(done))
                if (path != null) GrabLog.i("已下载文件名列表已导出：$path（${done.size} 个）")
                path
            }
        }.getOrNull()
    }

    /**
     * 导出当前筛选条件报告 TXT（v1.7.5；v1.7.6 传入实际扫描的全部群聊目标和当前版本号）：
     * 按本次扫描/抓取实际使用的 [lastConfig] 生成可读文本，写到 保存根目录/筛选条件_时间.txt；
     * 没扫过（还没有 lastConfig）或写盘失败返回 null。不依赖当前命中数量，0 条命中也能导出。
     */
    fun exportFilterReport(): String? {
        val cfg = lastConfig ?: return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val path = sink.writeText("筛选条件_$ts.txt", FilterReport.build(cfg, lastScanTargets, GrabServer.VERSION))
            if (path != null) GrabLog.i("筛选条件报告已导出：$path")
            path
        }.getOrNull()
    }

    /**
     * 导出按文件夹统计 CSV（v1.5.0）：把当前命中按 群 + 所在文件夹 归组汇总写到 保存根目录/按文件夹统计_时间.csv；
     * 没有命中或写盘失败返回 null。
     */
    fun exportFolderStatsCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = FolderStatsCsv.rows(list)
            val path = sink.writeText("按文件夹统计_$ts.csv", FolderStatsCsv.build(list))
            if (path != null) GrabLog.i("按文件夹统计已导出：$path（${rows.size} 个文件夹 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按文件类型统计 CSV（v1.6.0）：把当前命中按文件大类（文档/图片/视频/音频/压缩包/安装包/其他）汇总，
     * 写到 保存根目录/按类型统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportCategoryStatsCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = CategoryStatsCsv.rows(list)
            val path = sink.writeText("按类型统计_$ts.csv", CategoryStatsCsv.build(list))
            if (path != null) GrabLog.i("按类型统计已导出：$path（${rows.size} 类 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按文件大小档统计 CSV（v1.7.0）：按 小于1MB / 1-10MB / 10-100MB / 100MB以上 四档汇总，
     * 写到 保存根目录/按大小档统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportSizeStatsCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = SizeStatsCsv.rows(list)
            val path = sink.writeText("按大小档统计_$ts.csv", SizeStatsCsv.build(list))
            if (path != null) GrabLog.i("按大小档统计已导出：$path（${rows.size} 档 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按上传星期统计 CSV（v1.7.1）：把当前命中按北京时间周一~周日汇总写到 保存根目录/上传星期统计_时间.csv；
     * 没有命中或写盘失败返回 null。
     */
    fun exportWeekdayStatsCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = WeekdayStatsCsv.rows(list)
            val path = sink.writeText("上传星期统计_$ts.csv", WeekdayStatsCsv.build(list))
            if (path != null) GrabLog.i("上传星期统计已导出：$path（${rows.size} 个星期 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按上传时段统计 CSV（v1.7.1）：把当前命中按北京时间 0~23 点汇总写到 保存根目录/上传时段统计_时间.csv；
     * 没有命中或写盘失败返回 null。
     */
    fun exportHourStatsCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = HourStatsCsv.rows(list)
            val path = sink.writeText("上传时段统计_$ts.csv", HourStatsCsv.build(list))
            if (path != null) GrabLog.i("上传时段统计已导出：$path（${rows.size} 个时段 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按上传年份统计 CSV（v1.7.1）：把当前命中按北京时间年份汇总写到 保存根目录/上传年份统计_时间.csv；
     * 没有命中或写盘失败返回 null。
     */
    fun exportYearStatsCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = YearStatsCsv.rows(list)
            val path = sink.writeText("上传年份统计_$ts.csv", YearStatsCsv.build(list))
            if (path != null) GrabLog.i("上传年份统计已导出：$path（${rows.size} 个年份 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按上传季度统计 CSV（v1.7.7）：把当前命中按北京时间季度（Q1~Q4）汇总写到 保存根目录/上传季度统计_时间.csv；
     * 没有命中或写盘失败返回 null。
     */
    fun exportQuarterStatsCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = QuarterStatsCsv.rows(list)
            val path = sink.writeText("上传季度统计_$ts.csv", QuarterStatsCsv.build(list))
            if (path != null) GrabLog.i("上传季度统计已导出：$path（${rows.size} 个季度 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按上传周统计 CSV（v1.7.8）：把当前命中按上传周（YYYY-Www）汇总写到 保存根目录/上传周统计_时间.csv；
     * 没有命中或写盘失败返回 null。
     */
    fun exportWeekStatsCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = WeekStatsCsv.rows(list)
            val path = sink.writeText("上传周统计_$ts.csv", WeekStatsCsv.build(list))
            if (path != null) GrabLog.i("上传周统计已导出：$path（${rows.size} 个周 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按上传日期统计 CSV（v1.7.12）：把当前命中按上传日期（yyyy-MM-dd）汇总写到 保存根目录/上传日期统计_时间.csv；
     * 没有命中或写盘失败返回 null。
     */
    fun exportDayStatsCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = DayStatsCsv.rows(list)
            val path = sink.writeText("上传日期统计_$ts.csv", DayStatsCsv.build(list))
            if (path != null) GrabLog.i("上传日期统计已导出：$path（${rows.size} 个日期 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按群聊 × 类型交叉统计 CSV（v1.7.14）：每个群的分类计数/合计/总大小/占比写到
     * 保存根目录/群聊类型交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportGroupCategoryCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = GroupCategoryCsv.rows(list)
            val path = sink.writeText("群聊类型交叉统计_$ts.csv", GroupCategoryCsv.build(list))
            if (path != null) GrabLog.i("群聊×分类交叉统计已导出：$path（${rows.size} 个群 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按群聊 × 上传者交叉统计 CSV（v1.7.16）：每个群里每位上传者的文件数、总大小、群内占比写到
     * 保存根目录/群聊上传者交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportGroupUploaderCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = GroupUploaderCsv.rows(list)
            val path = sink.writeText("群聊上传者交叉统计_$ts.csv", GroupUploaderCsv.build(list))
            if (path != null) GrabLog.i("群聊×上传者交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按群聊 × 月份交叉统计 CSV（v1.7.18）：每个群里各上传月份（yyyy-MM 或未知时间）的文件数、总大小、群内占比写到
     * 保存根目录/群聊月份交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportGroupMonthCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = GroupMonthCsv.rows(list)
            val path = sink.writeText("群聊月份交叉统计_$ts.csv", GroupMonthCsv.build(list))
            if (path != null) GrabLog.i("群聊×月份交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按群聊 × 扩展名交叉统计 CSV（v1.7.19）：每个群里每种扩展名的文件数、总大小、群内占比写到
     * 保存根目录/群聊扩展名交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportGroupExtCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val nfkc = lastConfig?.nfkc == true
            val rows = GroupExtCsv.rows(list, nfkc)
            val path = sink.writeText("群聊扩展名交叉统计_$ts.csv", GroupExtCsv.build(list, nfkc))
            if (path != null) GrabLog.i("群聊×扩展名交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按上传者 × 扩展名交叉统计 CSV（v1.7.19）：每位上传者各扩展名的文件数、总大小、上传者内占比写到
     * 保存根目录/上传者扩展名交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportUploaderExtCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val nfkc = lastConfig?.nfkc == true
            val rows = UploaderExtCsv.rows(list, nfkc)
            val path = sink.writeText("上传者扩展名交叉统计_$ts.csv", UploaderExtCsv.build(list, nfkc))
            if (path != null) GrabLog.i("上传者×扩展名交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按群聊 × 大小档交叉统计 CSV（v1.7.21）：每个群里四档大小（小于1MB / 1-10MB / 10-100MB / 100MB以上）
     * 各有几个文件、总大小、文件数占比写到 保存根目录/群聊大小档交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportGroupSizeCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = GroupSizeCsv.rows(list)
            val path = sink.writeText("群聊大小档交叉统计_$ts.csv", GroupSizeCsv.build(list))
            if (path != null) GrabLog.i("群聊×大小档交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按上传者 × 月份交叉统计 CSV（v1.7.21）：每位上传者各上传月份（yyyy-MM 或未知时间）的文件数、总大小、
     * 上传者内占比写到 保存根目录/上传者月份交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportUploaderMonthCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = UploaderMonthCsv.rows(list)
            val path = sink.writeText("上传者月份交叉统计_$ts.csv", UploaderMonthCsv.build(list))
            if (path != null) GrabLog.i("上传者×月份交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按扩展名 × 大小档交叉统计 CSV（v1.7.23）：每种扩展名在四档大小（小于1MB / 1-10MB / 10-100MB / 100MB以上）
     * 各有几个文件、总大小、文件数占比写到 保存根目录/扩展名大小档交叉统计_时间.csv；NFKC 跟随上次扫描配置。
     * 没有命中或写盘失败返回 null。
     */
    fun exportExtSizeCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val nfkc = lastConfig?.nfkc == true
            val rows = ExtSizeCsv.rows(list, nfkc)
            val path = sink.writeText("扩展名大小档交叉统计_$ts.csv", ExtSizeCsv.build(list, nfkc))
            if (path != null) GrabLog.i("扩展名×大小档交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按文件类型 × 月份交叉统计 CSV（v1.7.23）：每个大类各上传月份（yyyy-MM 或未知时间）的文件数、总大小、
     * 类型内占比写到 保存根目录/类型月份交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportCategoryMonthCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = CategoryMonthCsv.rows(list)
            val path = sink.writeText("类型月份交叉统计_$ts.csv", CategoryMonthCsv.build(list))
            if (path != null) GrabLog.i("类型×月份交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按文件类型 × 大小档交叉统计 CSV（v1.7.24）：每个大类在小于1MB / 1-10MB / 10-100MB / 100MB以上
     * 四档各有几个文件、总大小、文件数占比写到 保存根目录/类型大小档交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportCategorySizeCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = CategorySizeCsv.rows(list)
            val path = sink.writeText("类型大小档交叉统计_$ts.csv", CategorySizeCsv.build(list))
            if (path != null) GrabLog.i("类型×大小档交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按扩展名 × 月份交叉统计 CSV（v1.7.24）：每种扩展名各上传月份（yyyy-MM 或未知时间）的文件数、总大小、
     * 扩展名内占比写到 保存根目录/扩展名月份交叉统计_时间.csv；NFKC 跟随上次扫描配置；没有命中或写盘失败返回 null。
     */
    fun exportExtMonthCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val nfkc = lastConfig?.nfkc == true
            val rows = ExtMonthCsv.rows(list, nfkc)
            val path = sink.writeText("扩展名月份交叉统计_$ts.csv", ExtMonthCsv.build(list, nfkc))
            if (path != null) GrabLog.i("扩展名×月份交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按上传者 × 大小档交叉统计 CSV（v1.7.25）：每位上传者在四档大小的文件数/总大小/文件数占比
     * 写到 保存根目录/上传者大小档交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportUploaderSizeCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = UploaderSizeCsv.rows(list)
            val path = sink.writeText("上传者大小档交叉统计_$ts.csv", UploaderSizeCsv.build(list))
            if (path != null) GrabLog.i("上传者×大小档交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按群聊 × 星期交叉统计 CSV（v1.7.25）：每个群周一~周日各上传星期的文件数/总大小/群内占比
     * 写到 保存根目录/群聊星期交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportGroupWeekdayCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = GroupWeekdayCsv.rows(list)
            val path = sink.writeText("群聊星期交叉统计_$ts.csv", GroupWeekdayCsv.build(list))
            if (path != null) GrabLog.i("群聊×星期交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按群聊 × 年份交叉统计 CSV（v1.7.27）：每个群里各上传年份（yyyy 或未知时间）的文件数、总大小、群内占比写到
     * 保存根目录/群聊年份交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportGroupYearCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = GroupYearCsv.rows(list)
            val path = sink.writeText("群聊年份交叉统计_$ts.csv", GroupYearCsv.build(list))
            if (path != null) GrabLog.i("群聊×年份交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按上传者 × 星期交叉统计 CSV（v1.7.27）：每位上传者周一~周日各上传星期的文件数、总大小、上传者内占比写到
     * 保存根目录/上传者星期交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportUploaderWeekdayCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = UploaderWeekdayCsv.rows(list)
            val path = sink.writeText("上传者星期交叉统计_$ts.csv", UploaderWeekdayCsv.build(list))
            if (path != null) GrabLog.i("上传者×星期交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按上传者 × 年份交叉统计 CSV（v1.7.29）：每位上传者各上传年份（yyyy 或未知时间）的文件数、总大小、
     * 上传者内占比写到 保存根目录/上传者年份交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportUploaderYearCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = UploaderYearCsv.rows(list)
            val path = sink.writeText("上传者年份交叉统计_$ts.csv", UploaderYearCsv.build(list))
            if (path != null) GrabLog.i("上传者×年份交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按扩展名 × 星期交叉统计 CSV（v1.7.29）：每种扩展名周一~周日各上传星期的文件数、总大小、
     * 扩展名内占比写到 保存根目录/扩展名星期交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportExtWeekdayCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val nfkc = lastConfig?.nfkc == true
            val rows = ExtWeekdayCsv.rows(list, nfkc)
            val path = sink.writeText("扩展名星期交叉统计_$ts.csv", ExtWeekdayCsv.build(list, nfkc))
            if (path != null) GrabLog.i("扩展名×星期交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按文件类型 × 年份交叉统计 CSV（v1.7.29）：每个大类在各上传年份（yyyy 或未知时间）的文件数、总大小、
     * 类型内占比写到 保存根目录/类型年份交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportCategoryYearCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = CategoryYearCsv.rows(list)
            val path = sink.writeText("类型年份交叉统计_$ts.csv", CategoryYearCsv.build(list))
            if (path != null) GrabLog.i("类型×年份交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按文件类型 × 星期交叉统计 CSV（v1.7.31）：每个大类按北京时间周一~周日（或未知时间）的文件数、总大小、
     * 类型内占比写到 保存根目录/类型星期交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportCategoryWeekdayCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = CategoryWeekdayCsv.rows(list)
            val path = sink.writeText("类型星期交叉统计_$ts.csv", CategoryWeekdayCsv.build(list))
            if (path != null) GrabLog.i("类型×星期交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按扩展名 × 年份交叉统计 CSV（v1.7.31）：每种扩展名各上传年份（yyyy 或未知时间）的文件数、总大小、
     * 扩展名内占比写到 保存根目录/扩展名年份交叉统计_时间.csv；NFKC 跟随上次扫描，没有命中或写盘失败返回 null。
     */
    fun exportExtYearCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val nfkc = lastConfig?.nfkc == true
            val rows = ExtYearCsv.rows(list, nfkc)
            val path = sink.writeText("扩展名年份交叉统计_$ts.csv", ExtYearCsv.build(list, nfkc))
            if (path != null) GrabLog.i("扩展名×年份交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按大小档 × 星期交叉统计 CSV（v1.7.31）：四个大小档按北京时间周一~周日（或未知时间）的文件数、总大小、
     * 大小档内占比写到 保存根目录/大小档星期交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportSizeWeekdayCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = SizeWeekdayCsv.rows(list)
            val path = sink.writeText("大小档星期交叉统计_$ts.csv", SizeWeekdayCsv.build(list))
            if (path != null) GrabLog.i("大小档×星期交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按文件类型 × 季度交叉统计 CSV（v1.7.33）：每个大类按上传季度（Q1~Q4 或未知时间）的文件数、总大小、
     * 类型内占比写到 保存根目录/类型季度交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportCategoryQuarterCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = CategoryQuarterCsv.rows(list)
            val path = sink.writeText("类型季度交叉统计_$ts.csv", CategoryQuarterCsv.build(list))
            if (path != null) GrabLog.i("类型×季度交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按扩展名 × 季度交叉统计 CSV（v1.7.33）：每种扩展名各上传季度（Q1~Q4 或未知时间）的文件数、总大小、
     * 扩展名内占比写到 保存根目录/扩展名季度交叉统计_时间.csv；NFKC 跟随上次扫描，没有命中或写盘失败返回 null。
     */
    fun exportExtQuarterCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val nfkc = lastConfig?.nfkc == true
            val rows = ExtQuarterCsv.rows(list, nfkc)
            val path = sink.writeText("扩展名季度交叉统计_$ts.csv", ExtQuarterCsv.build(list, nfkc))
            if (path != null) GrabLog.i("扩展名×季度交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按大小档 × 季度交叉统计 CSV（v1.7.33）：四个大小档按上传季度（Q1~Q4 或未知时间）的文件数、总大小、
     * 大小档内占比写到 保存根目录/大小档季度交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportSizeQuarterCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = SizeQuarterCsv.rows(list)
            val path = sink.writeText("大小档季度交叉统计_$ts.csv", SizeQuarterCsv.build(list))
            if (path != null) GrabLog.i("大小档×季度交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按群聊 × 季度交叉统计 CSV（v1.7.35）：每个群聊按上传季度（Q1~Q4 或未知时间，北京时间）的文件数、总大小、
     * 群内占比写到 保存根目录/群聊季度交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportGroupQuarterCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = GroupQuarterCsv.rows(list)
            val path = sink.writeText("群聊季度交叉统计_$ts.csv", GroupQuarterCsv.build(list))
            if (path != null) GrabLog.i("群聊×季度交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按上传者 × 季度交叉统计 CSV（v1.7.35）：每位上传者按上传季度（Q1~Q4 或未知时间，北京时间）的文件数、总大小、
     * 上传者内占比写到 保存根目录/上传者季度交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportUploaderQuarterCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = UploaderQuarterCsv.rows(list)
            val path = sink.writeText("上传者季度交叉统计_$ts.csv", UploaderQuarterCsv.build(list))
            if (path != null) GrabLog.i("上传者×季度交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按大小档 × 年份交叉统计 CSV（v1.7.35）：四个大小档按上传年份（yyyy 或未知时间，北京时间）的文件数、总大小、
     * 大小档内占比写到 保存根目录/大小档年份交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportSizeYearCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = SizeYearCsv.rows(list)
            val path = sink.writeText("大小档年份交叉统计_$ts.csv", SizeYearCsv.build(list))
            if (path != null) GrabLog.i("大小档×年份交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按大小档 × 月份交叉统计 CSV（v1.7.37）：四个大小档按北京时间上传月份（yyyy-MM 或未知时间）的文件数、总大小、
     * 大小档内占比写到 保存根目录/大小档月份交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportSizeMonthCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = SizeMonthCsv.rows(list)
            val path = sink.writeText("大小档月份交叉统计_$ts.csv", SizeMonthCsv.build(list))
            if (path != null) GrabLog.i("大小档×月份交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按星期 × 季度交叉统计 CSV（v1.7.37）：北京时间周一~周日（或未知时间）按上传季度（Q1~Q4 或未知时间）
     * 的文件数、总大小、星期内占比写到 保存根目录/星期季度交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportWeekdayQuarterCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = WeekdayQuarterCsv.rows(list)
            val path = sink.writeText("星期季度交叉统计_$ts.csv", WeekdayQuarterCsv.build(list))
            if (path != null) GrabLog.i("星期×季度交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按文件类型 × 扩展名交叉统计 CSV（v1.7.37）：每个大类下各扩展名的文件数、总大小、类型内占比
     * 写到 保存根目录/类型扩展名交叉统计_时间.csv；NFKC 跟随上次扫描，没有命中或写盘失败返回 null。
     */
    fun exportCategoryExtCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val nfkc = lastConfig?.nfkc == true
            val rows = CategoryExtCsv.rows(list, nfkc)
            val path = sink.writeText("类型扩展名交叉统计_$ts.csv", CategoryExtCsv.build(list, nfkc))
            if (path != null) GrabLog.i("类型×扩展名交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按文件类型 × 下载次数档交叉统计 CSV（v1.7.39）：每个大类按 0次/1-5次/6-20次/21-50次/51-100次/101次以上
     * 分档汇总文件数、总大小、类型内占比，写到 保存根目录/类型下载次数交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportCategoryDownloadCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = CategoryDownloadCsv.rows(list)
            val path = sink.writeText("类型下载次数交叉统计_$ts.csv", CategoryDownloadCsv.build(list))
            if (path != null) GrabLog.i("类型×下载次数档交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按上传者 × 下载次数档交叉统计 CSV（v1.7.39）：每位上传者按下载次数档汇总文件数、总大小、上传者内占比，
     * 写到 保存根目录/上传者下载次数交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportUploaderDownloadCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = UploaderDownloadCsv.rows(list)
            val path = sink.writeText("上传者下载次数交叉统计_$ts.csv", UploaderDownloadCsv.build(list))
            if (path != null) GrabLog.i("上传者×下载次数档交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按上传时段 × 上传星期交叉统计 CSV（v1.7.39）：北京时间 0~23 点（或未知时间）按周一~周日（或未知时间）
     * 汇总文件数、总大小、时段内占比，写到 保存根目录/时段星期交叉统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportHourWeekdayCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = HourWeekdayCsv.rows(list)
            val path = sink.writeText("时段星期交叉统计_$ts.csv", HourWeekdayCsv.build(list))
            if (path != null) GrabLog.i("上传时段×星期交叉统计已导出：$path（${rows.size} 行 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按下载次数分档统计 CSV（v1.7.14）：按 downloadTimes 分 0次/1-5次/6-20次/21-50次/51-100次/101次以上
     * 6 档汇总写到 保存根目录/下载次数分档统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportDownloadBandStatsCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = DownloadBandStatsCsv.rows(list)
            val path = sink.writeText("下载次数分档统计_$ts.csv", DownloadBandStatsCsv.build(list))
            if (path != null) GrabLog.i("下载次数分档统计已导出：$path（${rows.size} 档 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出按文件名长度统计 CSV（v1.7.10）：按文件名 trim 后码点数分 5 档汇总写到
     * 保存根目录/文件名长度统计_时间.csv；没有命中或写盘失败返回 null。
     */
    fun exportNameLenStatsCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = NameLenStatsCsv.rows(list)
            val path = sink.writeText("文件名长度统计_$ts.csv", NameLenStatsCsv.build(list))
            if (path != null) GrabLog.i("文件名长度统计已导出：$path（${rows.size} 档 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出最大文件 Top 50 CSV（v1.7.1）：把当前命中按大小从大到小取前 50 个写到 保存根目录/最大文件Top50_时间.csv；
     * 没有命中或写盘失败返回 null。
     */
    fun exportLargestFilesCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = LargestFilesCsv.rows(list)
            val path = sink.writeText("最大文件Top50_$ts.csv", LargestFilesCsv.build(list))
            if (path != null) GrabLog.i("最大文件 Top50 已导出：$path（${rows.size} 个 / 共 ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 导出上传者×分类交叉统计 CSV（v1.5.0）：把当前命中按上传者和文件分类汇总写到 保存根目录/上传者分类统计_时间.csv；
     * 没有命中或写盘失败返回 null。
     */
    fun exportUploaderCategoryCsv(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val rows = UploaderCategoryCsv.rows(list)
            val path = sink.writeText("上传者分类统计_$ts.csv", UploaderCategoryCsv.build(list))
            if (path != null) GrabLog.i("上传者×分类统计已导出：$path（${rows.size} 位上传者 / ${list.size} 个文件）")
            path
        }.getOrNull()
    }

    /**
     * 重置「上次扫描对比」基准（v1.4.4）：清掉 previousScanMatches 和 scanDelta，
     * 下一次扫描会重新当作第一次扫描（只抓新增不剔除、扫描对比无可用基准）。任务运行中拒绝。
     */
    fun resetScanBaseline() {
        synchronized(jobLock) {
            if (isBusy()) throw IllegalStateException("已有任务在运行，请先停止或等待结束")
            previousScanMatches = null
            scanDelta = null
            GrabLog.i("已重置上次扫描对比基准（下次扫描重新作为首次扫描）")
        }
    }

    /** v1.3.2：自动导出失败清单——下载/重试有失败项且勾了「自动导出失败清单」时，写一份 失败清单_时间.csv 到保存根目录。 */
    private fun autoExportFailuresIfNeeded(
        sink: AndroidFileSink,
        errors: List<String>,
        failed: Int,
        cancelled: Boolean,
        cfg: ScanConfig,
    ) {
        if (!cfg.autoExportFailures || cancelled || failed <= 0 || errors.isEmpty()) return
        try {
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val path = sink.writeText("失败清单_$ts.csv", FailureCsv.build(errors, System.currentTimeMillis()))
            if (path != null) {
                GrabLog.i("失败清单已自动导出：$path")
            } else {
                GrabLog.w("失败清单自动导出失败：写文件返回空")
            }
        } catch (t: Throwable) {
            // v1.3.3：之前 runCatching 静默吞异常，自动导出失败时日志里什么都没写
            GrabLog.w("失败清单自动导出异常：${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /**
     * v1.6.0：任务结束自动导出合并总清单——下载/重试完成且未取消、有命中且勾了「自动导出合并总清单」时，
     * 写一份 总清单_时间.csv 到保存根目录（和「导出总清单」同一套 SummaryCsv 格式，多出群号/群名列）。
     */
    private fun autoExportSummaryIfNeeded(
        sink: AndroidFileSink,
        cancelled: Boolean,
        cfg: ScanConfig,
        list: List<MatchEntry>,
    ) {
        if (!cfg.autoExportSummary || cancelled) return
        if (list.isEmpty()) return
        try {
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val path = sink.writeText("总清单_$ts.csv", SummaryCsv.toCsv(list))
            if (path != null) {
                GrabLog.i("总清单已自动导出：$path")
            } else {
                GrabLog.w("总清单自动导出失败：写文件返回空")
            }
        } catch (t: Throwable) {
            GrabLog.w("总清单自动导出异常：${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /**
     * v1.7.0：任务结束自动导出 HTML 报告——下载/重试完成且未取消、有命中且勾了「自动导出 HTML 报告」时，
     * 写一份 扫描报告_时间.html 到保存根目录（和手动「导出 HTML 报告」同一套 HtmlReport，多群合并一份）。
     */
    private fun autoExportHtmlIfNeeded(
        sink: AndroidFileSink,
        cancelled: Boolean,
        cfg: ScanConfig,
        list: List<MatchEntry>,
    ) {
        if (!cfg.autoExportHtmlReport || cancelled) return
        if (list.isEmpty()) return
        try {
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val path = sink.writeText("扫描报告_$ts.html", HtmlReport.build(list, System.currentTimeMillis() / 1000L))
            if (path != null) {
                GrabLog.i("HTML 报告已自动导出：$path（${list.size} 个文件）")
            } else {
                GrabLog.w("HTML 报告自动导出失败：写文件返回空")
            }
        } catch (t: Throwable) {
            GrabLog.w("HTML 报告自动导出异常：${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /** 命中列表 → 下载任务（每个文件按它所属的群分目录；同目录同名文件自动加 (2)/(3)…）。 */
    private fun buildTasks(cfg: ScanConfig, list: List<MatchEntry>): List<DownloadTask> {
        val layout = DirLayout.fromKey(cfg.dirLayout)
        val used = HashSet<String>()
        val out = ArrayList<DownloadTask>(list.size)
        for (m in list) {
            val gCode = if (m.groupCode > 0L) m.groupCode else cfg.groupCode
            // 每条命中只信自己的群名：多群里某个群没查到名字时用「群」，不能借用第一个群的名字
            val gName = m.groupName.ifBlank { "群" }
            // v1.5.0：目录模板支持 {星期} {下载次数} {MD5前8}，顺带把下载次数/MD5 传进去
            val relDir = Formats.relativeDir(
                gName, gCode, m.category, layout, m.uploader, m.uploadTimeSec, m.name, m.size, cfg.dirTemplate,
                m.downloadTimes, m.md5, nfkc = cfg.nfkc,
            )
            // v1.4.0：保存文件名模板（支持 {原名} {基名} {扩展名} {群名} {群号} {上传者} {日期} {序号}；
            // v1.4.9 新增 {分类} {年月} {大小档}；v1.5.0 新增 {星期} {下载次数} {MD5前8}），序号按下载计划顺序从 1 开始
            val templated = if (cfg.fileNameTemplate.isBlank()) m.name else Formats.fileNameFromTemplate(
                cfg.fileNameTemplate, m.name, gName, gCode, m.uploader, m.uploadTimeSec, out.size + 1,
                m.category, m.size, m.downloadTimes, m.md5, nfkc = cfg.nfkc,
            )
            // v1.3.2：保存文件名前缀（支持 {群名} 占位）；非法字符/长度统一交给 fileName 清洗
            val rawName = Formats.prefixedFileName(cfg.filePrefix, gName, templated)
            // v1.3.3：重名加 (2)/(3) 前先按 120 字上限截断基名，避免长文件名/带前缀文件名撑破上限
            val name = Formats.uniqueFileName(rawName, "file_${m.fileId.take(8)}", relDir, used)
            out.add(DownloadTask(m, relDir, name))
        }
        return out
    }

    /** 只导出当前扫描命中的清单（不下载）：每个群写到各自群目录下。返回写入的文件路径列表。 */
    fun exportScanManifest(): List<String> {
        val list = matches
        if (list.isEmpty()) return emptyList()
        val ctx = HostEnv.appContext ?: return emptyList()
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val cfg = lastConfig
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val byGroup = list.groupBy { m ->
                val gCode = if (m.groupCode > 0L) m.groupCode else cfg?.groupCode ?: 0L
                val gName = m.groupName.ifBlank { "群" }
                gCode to gName
            }
            val out = ArrayList<String>()
            for ((gk, ms) in byGroup) {
                val groupDir = Formats.groupDirName(gk.second, gk.first)
                sink.writeText("$groupDir/扫描清单_$ts.csv", ManifestCsv.toCsv(ManifestCsv.rowsFromMatches(ms)))?.let { out.add(it) }
            }
            out
        }.getOrDefault(emptyList())
    }

    /**
     * 导出合并总清单（v1.3.4）：把当前所有群的命中合成一份 CSV 写到保存根目录 总清单_时间.csv，
     * 多出「群号 / 群名」两列；没有命中或写盘失败返回 null。
     */
    fun exportSummary(): String? {
        val list = matches
        if (list.isEmpty()) return null
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            sink.writeText("总清单_$ts.csv", SummaryCsv.toCsv(list))
        }.getOrNull()
    }

    /**
     * 重试失败项（v1.1.0）：把上一次抓取里「现在本地还没有」的文件（上次失败 / 取消没下完的）再下一次。
     * 复用上次的任务清单与配置（并发数、群号、目录结构）；已完成/已跳过的不再动。
     * v1.3.3：上一次快照里的失败 fileId（[lastFailedIds]）无论如何都会纳入重试——
     * 「强制重新下载」覆盖失败时旧文件还在盘上，只看 exists 会把失败项误当成已完成。
     * @return 这次要重试的文件个数；已有任务在跑 / 没抓取记录 / 没有要补的 时抛 [IllegalStateException]
     */
    fun retryFailed(): Int {
        synchronized(jobLock) {
            if (isBusy()) throw IllegalStateException("已有任务在运行，请先停止或等待结束")
            val prev = lastTasks
            val cfg = lastGrabConfig
            if (prev.isEmpty() || cfg == null) throw IllegalStateException("还没有可重试的下载记录，请先抓取一次")
            val ctx = HostEnv.appContext ?: throw IllegalStateException("宿主 Context 未就绪")
            val sink = AndroidFileSink(ctx)
            val pending = JobPlanner.retryPending(prev, lastFailedIds) { sink.exists(it) }
            if (pending.isEmpty()) throw IllegalStateException("上次的文件都已经下载好了，没有需要重试的")
            cancelFlag.set(false)
            lastError = ""
            state = "downloading"
            download = DlState(
                state = "running",
                total = pending.size,
                bytesTotal = pending.sumOf { it.match.size.coerceAtLeast(0) },
                saveRoot = sink.rootDisplay,
                mode = sink.mode.label,
            )
            GrabLog.i("重试失败项：补下 ${pending.size} 个文件 → ${sink.rootDisplay}（${sink.mode.label}）")
            val th = Thread({ runRetry(pending, cfg) }, "qqgrab-retry")
            th.isDaemon = true
            jobThread = th
            th.start()
            return pending.size
        }
    }

    private fun runRetry(tasks: List<DownloadTask>, cfg: ScanConfig) {
        try {
            val cl = HostEnv.classLoader ?: throw IllegalStateException("宿主 ClassLoader 未就绪")
            val pb = Pb(cl)
            val api = GroupFileApi(pb, OidbClient(pb))
            val ctx = HostEnv.appContext ?: throw IllegalStateException("宿主 Context 未就绪")
            val rawSink = AndroidFileSink(ctx)
            // v1.4.0：重试同样遵守仅 Wi-Fi / 仅充电限制
            val guardErr = netGuardError(cfg)
            if (guardErr != null) {
                lastError = guardErr
                GrabLog.w("重试中止：$guardErr")
                download = download.copy(state = "error", current = emptyList())
                state = "error"
                return
            }
            // v1.3.3：强制重新下载时，重试队列也要用 ForceRedownloadSink，否则旧文件还在的失败项会被下载队列当成「已存在」跳过
            val sink: FileSink = if (cfg.forceRedownload) ForceRedownloadSink(rawSink) else rawSink
            val backend = QqDownloadBackend(api, cfg.groupCode, cfg.speedLimitKbps.coerceAtLeast(0).toLong() * 1024L)
            val snapshot = runDownloads(tasks, sink, backend, cfg)
            lastFailedIds = snapshot.allFailures.mapTo(HashSet()) { it.fileId }
            val cancelled = cancelFlag.get()
            download = download.copy(
                state = if (cancelled) "cancelled" else "done",
                done = snapshot.done,
                failed = snapshot.failed,
                skipped = snapshot.skipped,
                bytesDone = snapshot.bytesDone,
                current = emptyList(),
                errors = snapshot.errors,
                // v1.7.2：重试失败项导出同样拿全量错误行
                allErrors = snapshot.allErrorLines(),
            )
            state = if (cancelled) "cancelled" else "done"
            // v1.1.1：重试也写一份清单（清单_重试_时间.csv），把失败/已取消/已完成的最新状态记下来
            writeDownloadManifest(rawSink, tasks, snapshot.allFailures, cancelled, cfg, "清单_重试", "重试清单已写入")
            autoExportFailuresIfNeeded(rawSink, snapshot.allErrorLines(), snapshot.failed, cancelled, cfg)
            val summaryList = SummaryCsv.retryMatches(lastGrabMatches, tasks)
            autoExportSummaryIfNeeded(rawSink, cancelled, cfg, summaryList)
            autoExportHtmlIfNeeded(rawSink, cancelled, cfg, summaryList)
            autoCleanPartsIfNeeded(rawSink, cfg)
            GrabLog.i("重试结束：完成 ${snapshot.done}，跳过 ${snapshot.skipped}，失败 ${snapshot.failed}")
        } catch (t: Throwable) {
            lastError = "${t.javaClass.simpleName}: ${t.message}"
            GrabLog.w("重试异常：$lastError")
            download = download.copy(state = "error", current = emptyList())
            state = "error"
        }
    }

    /** 导出运行日志成纯文本文件（v1.1.0）：写到保存根目录下的 日志_时间.txt；失败返回 null。 */
    fun exportLogs(): String? {
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            sink.writeText("日志_$ts.txt", LogExport.build(GrabLog.snapshot(), System.currentTimeMillis()))
        }.getOrNull()
    }

    /** 导出「最近抓取记录」CSV 文本（v1.2.0，内容由 App 侧 JobHistoryCsv.build 拼好传过来）写到保存根目录 抓取记录_时间.csv；失败返回 null。 */
    fun exportHistory(content: String): String? {
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            sink.writeText("抓取记录_$ts.csv", content)
        }.getOrNull()
    }

    /** 导出「下载失败清单」CSV 文本（v1.3.0，内容由 App 侧 FailureCsv.build 拼好传过来）写到保存根目录 失败清单_时间.csv；失败返回 null。 */
    fun exportFailures(content: String): String? {
        val ctx = HostEnv.appContext ?: return null
        return runCatching {
            val sink = AndroidFileSink(ctx)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            sink.writeText("失败清单_$ts.csv", content)
        }.getOrNull()
    }

    /** v1.4.0：清理残留的 .part 临时文件（停止/被杀进程留下的半成品），返回删掉的数量与释放字节数。 */
    fun cleanParts(): PartCleaner.Result {
        synchronized(jobLock) {
            // v1.4.1 修复：正在扫描/下载时拒绝清理，避免删掉当前下载正在续传的 .part 半成品
            if (isBusy()) throw IllegalStateException("正在扫描或下载中，请先停止或等任务结束后再清理 .part 临时文件")
            val ctx = HostEnv.appContext ?: return PartCleaner.Result(0, 0)
            val sink = AndroidFileSink(ctx)
            val r = sink.cleanParts()
            GrabLog.i("已清理残留 .part 临时文件：${r.count} 个（释放 ${Formats.size(r.bytes)}）")
            return r
        }
    }

    /**
     * v1.4.0 下载条件守卫：读取当前是否 Wi-Fi（含以太网）/ 是否在充电，交给 [DownloadGuard] 判断。
     * 两个开关都没开时直接返回 null（不碰系统服务）。
     */
    private fun netGuardError(cfg: ScanConfig): String? {
        if (!cfg.wifiOnly && !cfg.chargeOnly) return null
        val ctx = HostEnv.appContext ?: return null
        val isWifi = runCatching {
            val cm = ctx.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
                ?: return@runCatching false
            val network = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)
        }.getOrDefault(false)
        val charging = runCatching {
            val bm = ctx.getSystemService(android.content.Context.BATTERY_SERVICE) as? android.os.BatteryManager
            bm?.isCharging ?: false
        }.getOrDefault(false)
        return DownloadGuard.blockReason(cfg.wifiOnly, cfg.chargeOnly, isWifi, charging)
    }

    fun clearLedger(): Int {
        val ctx = HostEnv.appContext ?: return 0
        val sink = AndroidFileSink(ctx)
        val n = sink.ledgerSize()
        sink.clearLedger()
        GrabLog.i("已清空已下载记录（共 $n 条）")
        return n
    }
}
