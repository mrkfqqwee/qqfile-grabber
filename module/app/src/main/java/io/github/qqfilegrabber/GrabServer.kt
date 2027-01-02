package io.github.qqfilegrabber

import io.github.qqfilegrabber.core.DirLayout
import io.github.qqfilegrabber.core.FileCategory
import io.github.qqfilegrabber.core.Formats
import io.github.qqfilegrabber.core.DedupeKeep
import io.github.qqfilegrabber.core.GroupTarget
import io.github.qqfilegrabber.core.MatchEntry
import io.github.qqfilegrabber.core.NameMatchMode
import io.github.qqfilegrabber.core.PreviewFilter
import io.github.qqfilegrabber.core.PreviewLimit
import io.github.qqfilegrabber.core.PreviewSort
import io.github.qqfilegrabber.core.ScanConfig
import io.github.qqfilegrabber.core.ScanEngine
import io.github.qqfilegrabber.core.ScanStats
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 本机控制端口：127.0.0.1:38471，一行 JSON 请求 → 一行 JSON 响应。
 * 模块 App 界面通过它查询群列表、发起扫描/下载、轮询状态。
 */
object GrabServer {
    const val PORT = 38471
    const val VERSION = "1.7.39"

    private val started = AtomicBoolean(false)

    @Volatile
    private var cachedSink: AndroidFileSink? = null

    fun ensureStarted() {
        if (!started.compareAndSet(false, true)) return
        Thread({ runLoop() }, "qqgrab-server").apply { isDaemon = true }.start()
    }

    private fun sinkOrNull(): AndroidFileSink? {
        cachedSink?.let { return it }
        val ctx = HostEnv.appContext ?: return null
        val s = AndroidFileSink(ctx)
        cachedSink = s
        return s
    }

    private fun runLoop() {
        while (true) {
            var server: ServerSocket? = null
            try {
                // v1.0.9：SO_REUSEADDR 必须在 bind 之前设置（原来在 ServerSocket(PORT) 构造之后才设，是空操作），
                // 否则 QQ 重启后旧连接的 TIME_WAIT 会让 38471 端口短时间绑不上
                server = ServerSocket()
                server.reuseAddress = true
                server.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), PORT), 16)
                GrabLog.i("控制端口已启动：127.0.0.1:$PORT")
                while (true) {
                    val sock = server.accept()
                    Thread({ handle(sock) }, "qqgrab-conn").apply { isDaemon = true }.start()
                }
            } catch (t: Throwable) {
                GrabLog.w("控制端口异常：${t.javaClass.simpleName} ${t.message}，2 秒后重试")
                // v1.1.1：异常退出时先关掉旧 ServerSocket，否则它一直占着 38471 端口，
                // 下一轮重新 bind 同端口必抛 BindException → 控制端口永久起不来
                runCatching { server?.close() }
                try {
                    Thread.sleep(2000)
                } catch (_: InterruptedException) {
                }
            }
        }
    }

    private fun handle(sock: Socket) {
        try {
            sock.soTimeout = 10_000
            val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
            val line = reader.readLine() ?: return
            if (line.length > 1_000_000) return
            val resp = try {
                dispatch(JSONObject(line))
            } catch (t: Throwable) {
                JSONObject().put("ok", false).put("error", "${t.javaClass.simpleName}: ${t.message}")
            }
            val out = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))
            out.write(resp.toString())
            out.write("\n")
            out.flush()
        } catch (_: Throwable) {
        } finally {
            runCatching { sock.close() }
        }
    }

    private fun dispatch(req: JSONObject): JSONObject = when (req.optString("cmd")) {
        "ping" -> ping()
        "groups" -> groups()
        "resolveGroup" -> resolveGroup(req)
        "scan" -> startJob(req, grab = false)
        "grab" -> startJob(req, grab = true)
        "grabLast" -> try {
            val n = GrabController.startGrabFromLastScan()
            JSONObject().put("ok", true).put("count", n)
        } catch (t: Throwable) {
            err(t.message ?: t.javaClass.simpleName)
        }
        "stop" -> JSONObject().put("ok", true).put("stopping", GrabController.stop())
        "status" -> status()
        "matches" -> matches(req)
        "export" -> {
            val paths = GrabController.exportScanManifest()
            if (paths.isNotEmpty()) {
                JSONObject()
                    .put("ok", true)
                    .put("path", paths.first())
                    .put("count", paths.size)
                    .put("paths", JSONArray(paths))
            } else {
                JSONObject().put("ok", false).put("error", "没有可导出的扫描结果")
            }
        }
        "exportSummary" -> {
            val path = GrabController.exportSummary()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的扫描结果，或写不进保存目录")
        }
        "exportReport" -> {
            val path = GrabController.exportHtmlReport()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的扫描结果，或写不进保存目录")
        }
        "exportNames" -> {
            val path = GrabController.exportNameList()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的扫描结果，或写不进保存目录")
        }
        // v1.4.6：导出还没下载的文件名 TXT（跳过本地已下载）
        "exportUndoneNames" -> {
            val path = GrabController.exportUndoneNameList()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有未下载的命中文件，或写不进保存目录")
        }
        // v1.4.8：导出重复文件清单 CSV / 扩展名统计 CSV
        "exportDuplicates" -> {
            val path = GrabController.exportDuplicateCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有重复文件可导出，或写不进保存目录")
        }
        "exportExtStats" -> {
            val path = GrabController.exportExtStatsCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        // v1.4.9：导出上传者统计 CSV / 上传月份统计 CSV / 按群统计 CSV
        "exportUploaderStats" -> {
            val path = GrabController.exportUploaderStatsCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportMonthStats" -> {
            val path = GrabController.exportMonthStatsCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportGroupStats" -> {
            val path = GrabController.exportGroupStatsCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("还没有各群扫描统计（先扫描一次），或写不进保存目录")
        }
        // v1.5.0：导出未下载清单 CSV / 按文件夹统计 CSV / 上传者×分类交叉统计 CSV
        "exportUndoneCsv" -> {
            val path = GrabController.exportUndoneCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有未下载的命中文件，或写不进保存目录")
        }
        // v1.7.3：导出已下载清单 CSV（只列本地已有的命中）
        "exportDoneCsv" -> {
            val path = GrabController.exportDoneCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有已下载的命中文件，或写不进保存目录")
        }
        // v1.7.7：导出已下载文件名列表 TXT（每行一个文件名）
        "exportDoneNames" -> {
            val path = GrabController.exportDoneNameList()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有已下载的命中文件，或写不进保存目录")
        }
        // v1.7.5：导出当前筛选条件报告 TXT（0 条命中也能导出，方便核对为什么没搜到）
        "exportFilterReport" -> {
            val path = GrabController.exportFilterReport()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("还没有扫描/抓取记录（先扫描一次），或写不进保存目录")
        }
        "exportFolderStats" -> {
            val path = GrabController.exportFolderStatsCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportUploaderCategory" -> {
            val path = GrabController.exportUploaderCategoryCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        // v1.6.0：导出按文件类型统计 CSV
        "exportCategoryStats" -> {
            val path = GrabController.exportCategoryStatsCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        // v1.7.0：导出按大小档统计 CSV
        "exportSizeStats" -> {
            val path = GrabController.exportSizeStatsCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        // v1.7.1：按星期 / 时段 / 年份统计 CSV，最大文件 Top 50 CSV
        "exportWeekdayStats" -> {
            val path = GrabController.exportWeekdayStatsCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportHourStats" -> {
            val path = GrabController.exportHourStatsCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportYearStats" -> {
            val path = GrabController.exportYearStatsCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        // v1.7.7：按上传季度统计 CSV
        "exportQuarterStats" -> {
            val path = GrabController.exportQuarterStatsCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        // v1.7.8：按上传周统计 CSV
        "exportWeekStats" -> {
            val path = GrabController.exportWeekStatsCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        // v1.7.10：按文件名长度统计 CSV
        "exportNameLenStats" -> {
            val path = GrabController.exportNameLenStatsCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        // v1.7.12：按上传日期统计 CSV
        "exportDayStats" -> {
            val path = GrabController.exportDayStatsCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        // v1.7.14：按群聊 × 类型交叉统计 CSV
        "exportGroupCategory" -> {
            val path = GrabController.exportGroupCategoryCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        // v1.7.14：按下载次数分档统计 CSV
        "exportDownloadBands" -> {
            val path = GrabController.exportDownloadBandStatsCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        // v1.7.16：按群聊 × 上传者交叉统计 CSV
        "exportGroupUploader" -> {
            val path = GrabController.exportGroupUploaderCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        // v1.7.18：按群聊 × 月份交叉统计 CSV
        "exportGroupMonth" -> {
            val path = GrabController.exportGroupMonthCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        // v1.7.19：按群聊 × 扩展名交叉统计 CSV / 按上传者 × 扩展名交叉统计 CSV
        "exportGroupExt" -> {
            val path = GrabController.exportGroupExtCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportUploaderExt" -> {
            val path = GrabController.exportUploaderExtCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        // v1.7.21：按群聊 × 大小档交叉统计 CSV / 按上传者 × 月份交叉统计 CSV
        "exportGroupSize" -> {
            val path = GrabController.exportGroupSizeCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportUploaderMonth" -> {
            val path = GrabController.exportUploaderMonthCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        // v1.7.23：按扩展名 × 大小档交叉统计 CSV / 按类型 × 月份交叉统计 CSV
        "exportExtSize" -> {
            val path = GrabController.exportExtSizeCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportCategoryMonth" -> {
            val path = GrabController.exportCategoryMonthCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        // v1.7.24：按文件类型 × 大小档交叉统计 CSV / 按扩展名 × 月份交叉统计 CSV
        "exportCategorySize" -> {
            val path = GrabController.exportCategorySizeCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportExtMonth" -> {
            val path = GrabController.exportExtMonthCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        // v1.7.25：按上传者 × 大小档交叉统计 CSV / 按群聊 × 星期交叉统计 CSV
        "exportUploaderSize" -> {
            val path = GrabController.exportUploaderSizeCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportGroupWeekday" -> {
            val path = GrabController.exportGroupWeekdayCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        // v1.7.27：按群聊 × 年份交叉统计 CSV / 按上传者 × 星期交叉统计 CSV
        "exportGroupYear" -> {
            val path = GrabController.exportGroupYearCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportUploaderWeekday" -> {
            val path = GrabController.exportUploaderWeekdayCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        // v1.7.29：按上传者 × 年份 / 按扩展名 × 星期 / 按类型 × 年份交叉统计 CSV
        "exportUploaderYear" -> {
            val path = GrabController.exportUploaderYearCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportExtWeekday" -> {
            val path = GrabController.exportExtWeekdayCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportCategoryYear" -> {
            val path = GrabController.exportCategoryYearCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        // v1.7.31：按类型 × 星期 / 按扩展名 × 年份 / 按大小档 × 星期交叉统计 CSV
        "exportCategoryWeekday" -> {
            val path = GrabController.exportCategoryWeekdayCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportExtYear" -> {
            val path = GrabController.exportExtYearCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportSizeWeekday" -> {
            val path = GrabController.exportSizeWeekdayCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportCategoryQuarter" -> {
            val path = GrabController.exportCategoryQuarterCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportExtQuarter" -> {
            val path = GrabController.exportExtQuarterCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportSizeQuarter" -> {
            val path = GrabController.exportSizeQuarterCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportGroupQuarter" -> {
            val path = GrabController.exportGroupQuarterCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportUploaderQuarter" -> {
            val path = GrabController.exportUploaderQuarterCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportSizeYear" -> {
            val path = GrabController.exportSizeYearCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportSizeMonth" -> {
            val path = GrabController.exportSizeMonthCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportWeekdayQuarter" -> {
            val path = GrabController.exportWeekdayQuarterCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportCategoryExt" -> {
            val path = GrabController.exportCategoryExtCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        // v1.7.39：按文件类型 × 下载次数档 / 按上传者 × 下载次数档 / 按上传时段 × 上传星期交叉统计 CSV
        "exportCategoryDownload" -> {
            val path = GrabController.exportCategoryDownloadCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportUploaderDownload" -> {
            val path = GrabController.exportUploaderDownloadCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportHourWeekday" -> {
            val path = GrabController.exportHourWeekdayCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "exportLargestFiles" -> {
            val path = GrabController.exportLargestFilesCsv()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("没有可导出的命中文件，或写不进保存目录")
        }
        "resetBaseline" -> try {
            GrabController.resetScanBaseline()
            JSONObject().put("ok", true)
        } catch (t: Throwable) {
            err(t.message ?: t.javaClass.simpleName)
        }
        "clearLedger" -> JSONObject().put("ok", true).put("cleared", GrabController.clearLedger())
        "cleanParts" -> try {
            val r = GrabController.cleanParts()
            JSONObject().put("ok", true).put("count", r.count).put("bytes", r.bytes)
        } catch (t: Throwable) {
            err(t.message ?: t.javaClass.simpleName)
        }
        "retryFailed" -> try {
            val n = GrabController.retryFailed()
            JSONObject().put("ok", true).put("count", n)
        } catch (t: Throwable) {
            err(t.message ?: t.javaClass.simpleName)
        }
        "exportLogs" -> {
            val path = GrabController.exportLogs()
            if (path != null) JSONObject().put("ok", true).put("path", path)
            else err("导出日志失败：写不进保存目录")
        }
        "exportHistory" -> {
            val content = req.optString("content", "")
            if (content.isBlank()) {
                err("导出内容为空")
            } else {
                val path = GrabController.exportHistory(content)
                if (path != null) JSONObject().put("ok", true).put("path", path)
                else err("导出抓取记录失败：写不进保存目录")
            }
        }
        "exportFailures" -> {
            val content = req.optString("content", "")
            if (content.isBlank()) {
                err("导出内容为空")
            } else {
                val path = GrabController.exportFailures(content)
                if (path != null) JSONObject().put("ok", true).put("path", path)
                else err("导出失败清单失败：写不进保存目录")
            }
        }
        "logs" -> JSONObject().put("ok", true).put("logs", JSONArray(GrabLog.snapshot()))
        else -> JSONObject().put("ok", false).put("error", "unknown cmd: ${req.optString("cmd")}")
    }

    private fun err(msg: String): JSONObject = JSONObject().put("ok", false).put("error", msg)

    private fun ping(): JSONObject {
        val j = JSONObject()
        j.put("ok", true)
        j.put("service", "qqfilegrabber")
        j.put("version", VERSION)
        j.put("host", HostEnv.packageName.ifBlank { HostEnv.PKG_QQ })
        j.put("qqVersion", HostEnv.qqVersionName())
        j.put("qqVersionCode", HostEnv.qqVersionCode())
        j.put("uin", HostEnv.currentUin())
        j.put("runtimeReady", HostEnv.runtime() != null)
        j.put("port", PORT)
        j.put("state", GrabController.state)
        j.put("saveRoot", runCatching { sinkOrNull()?.rootDisplay }.getOrNull().orEmpty())
        return j
    }

    private fun groups(): JSONObject {
        val res = runCatching { GroupListFetcher().fetch() }.getOrNull()
            ?: return err("群列表获取失败：QQ 可能还没登录完成，或版本接口有变化")
        val arr = JSONArray()
        for (g in res.groups.sortedBy { it.displayName }) {
            arr.put(
                JSONObject()
                    .put("code", g.code.toString())
                    .put("name", g.name)
                    .put("remark", g.remark)
                    .put("count", g.memberCount),
            )
        }
        return JSONObject().put("ok", true).put("source", res.source).put("groups", arr)
    }

    private fun resolveGroup(req: JSONObject): JSONObject {
        val code = req.optString("code").trim().toLongOrNull() ?: return err("群号格式不对")
        val name = runCatching { GroupListFetcher().resolveGroupName(code) }.getOrDefault("")
        return JSONObject().put("ok", true).put("code", code.toString()).put("name", name)
    }

    private fun startJob(req: JSONObject, grab: Boolean): JSONObject {
        val cfgJson = req.optJSONObject("config") ?: req
        return try {
            val cfg = parseConfig(cfgJson)
            val groups = parseGroups(cfgJson)
            if (grab) GrabController.startGrab(cfg, groups) else GrabController.startScan(cfg, groups)
            JSONObject().put("ok", true).put("job", if (grab) "grab" else "scan").put("groups", groups.size)
        } catch (t: Throwable) {
            err(t.message ?: t.javaClass.simpleName)
        }
    }

    /** 解析多选群：config.groups = [{code, name}, ...]；没传返回空列表（退回单群 groupCode）。 */
    private fun parseGroups(c: JSONObject): List<GroupTarget> {
        val arr = c.optJSONArray("groups") ?: return emptyList()
        val out = ArrayList<GroupTarget>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val code = o.optString("code").trim().toLongOrNull()
                ?: o.optLong("code", 0L).takeIf { it > 0L }
                ?: continue
            out.add(GroupTarget(code, o.optString("name", "")))
        }
        return out.distinctBy { it.code }
    }

    private fun parseConfig(c: JSONObject): ScanConfig {
        val groupCode = c.optString("groupCode").trim().toLongOrNull()
            ?: c.optLong("groupCode", 0L).takeIf { it > 0L }
            ?: 0L
        val groupName = c.optString("groupName", "")
        val typesArr = c.optJSONArray("types")
        val types: Set<FileCategory> = if (typesArr != null) {
            val set = LinkedHashSet<FileCategory>()
            for (i in 0 until typesArr.length()) FileCategory.byKey(typesArr.optString(i))?.let { set.add(it) }
            set
        } else {
            FileCategory.values().toSet()
        }
        return ScanConfig(
            groupCode = groupCode,
            groupName = groupName,
            types = types,
            customExts = ScanConfig.parseCustomExts(c.optString("customExts", "")),
            noExt = c.optBoolean("noExt", false) || ScanConfig.wantsNoExt(c.optString("customExts", "")),
            excludeExts = ScanConfig.parseCustomExts(c.optString("excludeExts", "")),
            keyword = c.optString("keyword", ""),
            excludeKeyword = c.optString("excludeKeyword", ""),
            pathKeyword = c.optString("pathKeyword", ""),
            uploaderKeyword = c.optString("uploaderKeyword", ""),
            excludeUploaderKeyword = c.optString("excludeUploaderKeyword", ""),
            excludePathKeyword = c.optString("excludePathKeyword", ""),
            maxResults = c.optInt("maxResults", 0).coerceAtLeast(0),
            sortMode = c.optString("sortMode", ""),
            dedupe = c.optBoolean("dedupe", false),
            maxTotalBytes = (c.optDouble("maxTotalMb", 0.0).takeIf { !it.isNaN() } ?: 0.0)
                .coerceAtLeast(0.0).times(1024.0 * 1024.0).toLong(),
            concurrency = c.optInt("concurrency", 2).coerceIn(1, 4),
            minSizeBytes = c.optLong("minSize", 0L).coerceAtLeast(0L),
            maxSizeBytes = c.optLong("maxSize", 0L).coerceAtLeast(0L),
            afterDays = c.optInt("afterDays", 0).coerceAtLeast(0),
            recursive = c.optBoolean("recursive", true),
            // ---- v1.1.0 新增 ----
            wildcard = c.optBoolean("wildcard", false),
            keywordAll = c.optBoolean("keywordAll", false),
            olderThanDays = c.optInt("olderDays", 0).coerceAtLeast(0),
            dirLayout = DirLayout.fromKey(c.optString("dirLayout", DirLayout.CATEGORY.key)).key,
            forceRedownload = c.optBoolean("forceRedownload", false),
            // ---- v1.2.0 新增 ----
            pruneKeywords = c.optString("pruneKeywords", ""),
            skipEmpty = c.optBoolean("skipEmpty", false),
            onlyNew = c.optBoolean("onlyNew", false),
            autoRetry = c.optInt("autoRetry", 0).coerceIn(0, 3),
            speedLimitKbps = c.optInt("speedLimitKbps", 0).coerceIn(0, 102400),
            // ---- v1.3.0 新增 ----
            maxDepth = c.optInt("maxDepth", 0).coerceIn(0, ScanEngine.MAX_DEPTH),
            maxScanSeconds = c.optInt("maxScanSeconds", 0).coerceIn(0, 86400),
            // ---- v1.3.2 新增 ----
            autoExportFailures = c.optBoolean("autoExportFailures", false),
            filePrefix = c.optString("filePrefix", ""),
            // ---- v1.3.4 新增 ----
            dirTemplate = c.optString("dirTemplate", "").trim().take(200),
            perGroupLimit = c.optInt("perGroupLimit", 0).coerceIn(0, 1_000_000),
            verifyMd5 = c.optBoolean("verifyMd5", false),
            keywordMode = NameMatchMode.fromKey(c.optString("keywordMode", NameMatchMode.CONTAINS.key)).key,
            dedupeKeep = DedupeKeep.fromKey(c.optString("dedupeKeep", DedupeKeep.FIRST.key)).key,
            // v1.3.5 修复：整串合法才保留；之前先 take(10)，"2026-09-01xyz" 会被截成合法日期误当过滤条件
            afterDate = Formats.strictDateOrEmpty(c.optString("afterDate", "")),
            beforeDate = Formats.strictDateOrEmpty(c.optString("beforeDate", "")),
            // ---- v1.4.0 新增 ----
            fileNameTemplate = c.optString("fileNameTemplate", "").trim().take(200),
            minDownloadTimes = c.optInt("minDownloadTimes", 0).coerceIn(0, 1_000_000_000),
            skipDead = c.optBoolean("skipDead", false),
            nfkc = c.optBoolean("nfkc", false),
            perGroupMaxBytes = (c.optDouble("perGroupMaxMb", 0.0).takeIf { !it.isNaN() } ?: 0.0)
                .coerceAtLeast(0.0).times(1024.0 * 1024.0).toLong(),
            wifiOnly = c.optBoolean("wifiOnly", false),
            chargeOnly = c.optBoolean("chargeOnly", false),
            // ---- v1.4.2 新增 ----
            maxDownloadTimes = c.optInt("maxDownloadTimes", 0).coerceIn(0, 1_000_000_000),
            recentHours = c.optInt("recentHours", 0).coerceIn(0, 1_000_000),
            minNameLen = c.optInt("minNameLen", 0).coerceIn(0, 10_000),
            maxNameLen = c.optInt("maxNameLen", 0).coerceIn(0, 10_000),
            excludeNoExt = c.optBoolean("excludeNoExt", false),
            dedupeByName = c.optBoolean("dedupeByName", false),
            autoCleanParts = c.optBoolean("autoCleanParts", false),
            onlyAdded = c.optBoolean("onlyAdded", false),
            // ---- v1.4.4 新增 ----
            duplicatesOnly = c.optBoolean("duplicatesOnly", false),
            duplicatesByMd5 = c.optBoolean("duplicatesByMd5", false),
            requireMd5 = c.optBoolean("requireMd5", false),
            nameHasDigit = c.optBoolean("nameHasDigit", false),
            nameHasCjk = c.optBoolean("nameHasCjk", false),
            skipRootFiles = c.optBoolean("skipRootFiles", false),
            skipUnknownTime = c.optBoolean("skipUnknownTime", false),
            // ---- v1.4.6 新增 ----
            nameHasLetter = c.optBoolean("nameHasLetter", false),
            excludeNameCjk = c.optBoolean("excludeNameCjk", false),
            excludeNameDigit = c.optBoolean("excludeNameDigit", false),
            // ---- v1.4.8 新增 ----
            // v1.4.9 修复：之前 .take(200) 会把界面里合法但较长的正则截断成非法正则，核心层按「不命中」处理 → 整个扫描静默 0 命中
            nameRegex = c.optString("nameRegex", "").trim(),
            keywordBaseNameOnly = c.optBoolean("keywordBaseNameOnly", false),
            uploadHourStart = c.optInt("uploadHourStart", -1).takeIf { it in 0..23 } ?: -1,
            uploadHourEnd = c.optInt("uploadHourEnd", -1).takeIf { it in 0..23 } ?: -1,
            minFolderDepth = c.optInt("minFolderDepth", 0).coerceIn(0, 100),
            maxFolderDepth = c.optInt("maxFolderDepth", 0).coerceIn(0, 100),
            // ---- v1.4.9 新增 ----
            excludeNameRegex = c.optString("excludeNameRegex", "").trim(),
            uploadWeekdays = c.optString("uploadWeekdays", "").trim(),
            // ---- v1.5.0 新增 ----
            pathRegex = c.optString("pathRegex", "").trim(),
            excludeUploaderRegex = c.optString("excludeUploaderRegex", "").trim(),
            uploadYears = c.optString("uploadYears", "").trim(),
            // ---- v1.6.0 新增 ----
            excludePathRegex = c.optString("excludePathRegex", "").trim(),
            uploaderRegex = c.optString("uploaderRegex", "").trim(),
            uploadMonths = c.optString("uploadMonths", "").trim(),
            onlyUnknownTime = c.optBoolean("onlyUnknownTime", false),
            autoExportSummary = c.optBoolean("autoExportSummary", false),
            // ---- v1.7.0 新增 ----
            excludeYears = c.optString("excludeYears", "").trim(),
            excludeMonths = c.optString("excludeMonths", "").trim(),
            excludeWeekdays = c.optString("excludeWeekdays", "").trim(),
            excludeNameLetter = c.optBoolean("excludeNameLetter", false),
            autoExportHtmlReport = c.optBoolean("autoExportHtmlReport", false),
            // ---- v1.7.1 新增 ----
            excludeHourStart = c.optInt("excludeHourStart", -1),
            excludeHourEnd = c.optInt("excludeHourEnd", -1),
            excludeAfterDate = c.optString("excludeAfterDate", "").trim(),
            excludeBeforeDate = c.optString("excludeBeforeDate", "").trim(),
            excludeMinNameLen = c.optInt("excludeMinNameLen", 0),
            excludeMaxNameLen = c.optInt("excludeMaxNameLen", 0),
            // ---- v1.7.3 新增 ----
            strictExtMatch = c.optBoolean("strictExtMatch", false),
            keywordCaseSensitive = c.optBoolean("keywordCaseSensitive", false),
            excludeKeywordAll = c.optBoolean("excludeKeywordAll", false),
            // ---- v1.7.5 新增 ----
            onlyEmpty = c.optBoolean("onlyEmpty", false),
            skipHidden = c.optBoolean("skipHidden", false),
            nameStartsWithDigit = c.optBoolean("nameStartsWithDigit", false),
            pathUploaderAll = c.optBoolean("pathUploaderAll", false),
            // ---- v1.7.7 新增 ----
            nameHasSpace = c.optBoolean("nameHasSpace", false),
            excludeNameSpace = c.optBoolean("excludeNameSpace", false),
            nameEndsWithDigit = c.optBoolean("nameEndsWithDigit", false),
            excludeMinSizeBytes = c.optLong("excludeMinSize", 0L).coerceAtLeast(0L),
            excludeMaxSizeBytes = c.optLong("excludeMaxSize", 0L).coerceAtLeast(0L),
            // ---- v1.7.8 新增 ----
            nameEndsWithLetter = c.optBoolean("nameEndsWithLetter", false),
            excludeNameEndsWithLetter = c.optBoolean("excludeNameEndsWithLetter", false),
            excludeNameStartsWithDigit = c.optBoolean("excludeNameStartsWithDigit", false),
            nameEndsWithCjk = c.optBoolean("nameEndsWithCjk", false),
            // ---- v1.7.10 新增 ----
            nameStartsWithLetter = c.optBoolean("nameStartsWithLetter", false),
            excludeNameStartsWithLetter = c.optBoolean("excludeNameStartsWithLetter", false),
            excludeNameEndsWithCjk = c.optBoolean("excludeNameEndsWithCjk", false),
            excludeNameEndsWithDigit = c.optBoolean("excludeNameEndsWithDigit", false),
            // ---- v1.7.12 新增 ----
            keywordMinHits = c.optInt("keywordMinHits", 0).coerceIn(0, 1000),
            excludeKeywordMinHits = c.optInt("excludeKeywordMinHits", 0).coerceIn(0, 1000),
            extAll = c.optBoolean("extAll", false),
            excludeMinFolderDepth = c.optInt("excludeMinFolderDepth", 0).coerceIn(0, 100),
            excludeMaxFolderDepth = c.optInt("excludeMaxFolderDepth", 0).coerceIn(0, 100),
            // ---- v1.7.14 新增 ----
            nameStartsWithCjk = c.optBoolean("nameStartsWithCjk", false),
            excludeNameStartsWithCjk = c.optBoolean("excludeNameStartsWithCjk", false),
            onlyRootFiles = c.optBoolean("onlyRootFiles", false),
            // ---- v1.7.18 新增 ----
            extMinHits = c.optInt("extMinHits", 0).coerceIn(0, 1000),
            excludeExtMinHits = c.optInt("excludeExtMinHits", 0).coerceIn(0, 1000),
            nameContainsUploader = c.optBoolean("nameContainsUploader", false),
            excludeNameContainsUploader = c.optBoolean("excludeNameContainsUploader", false),
            // ---- v1.7.19 新增 ----
            nameContainsGroup = c.optBoolean("nameContainsGroup", false),
            excludeNameContainsGroup = c.optBoolean("excludeNameContainsGroup", false),
            requireUploader = c.optBoolean("requireUploader", false),
            minBaseNameLen = c.optInt("minBaseNameLen", 0).coerceIn(0, 10_000),
            maxBaseNameLen = c.optInt("maxBaseNameLen", 0).coerceIn(0, 10_000),
            nameContainsGroupCode = c.optBoolean("nameContainsGroupCode", false),
            excludeNameContainsGroupCode = c.optBoolean("excludeNameContainsGroupCode", false),
            // ---- v1.7.23 新增 ----
            nameBaseAllDigits = c.optBoolean("nameBaseAllDigits", false),
            excludeNameBaseAllDigits = c.optBoolean("excludeNameBaseAllDigits", false),
            // ---- v1.7.24 新增 ----
            nameBaseAllCjk = c.optBoolean("nameBaseAllCjk", false),
            excludeNameBaseAllCjk = c.optBoolean("excludeNameBaseAllCjk", false),
            nameBaseAllLetter = c.optBoolean("nameBaseAllLetter", false),
            excludeNameBaseAllLetter = c.optBoolean("excludeNameBaseAllLetter", false),
            // ---- v1.7.25 新增 ----
            nameBaseAllAlnum = c.optBoolean("nameBaseAllAlnum", false),
            excludeNameBaseAllAlnum = c.optBoolean("excludeNameBaseAllAlnum", false),
            nameBaseAllCjkLetter = c.optBoolean("nameBaseAllCjkLetter", false),
            excludeNameBaseAllCjkLetter = c.optBoolean("excludeNameBaseAllCjkLetter", false),
            // ---- v1.7.27 新增 ----
            minExtLen = c.optInt("minExtLen", 0).coerceIn(0, 10_000),
            maxExtLen = c.optInt("maxExtLen", 0).coerceIn(0, 10_000),
            nameHasFullwidth = c.optBoolean("nameHasFullwidth", false),
            excludeNameHasFullwidth = c.optBoolean("excludeNameHasFullwidth", false),
        )
    }

    private fun status(): JSONObject {
        val j = JSONObject()
        j.put("ok", true)
        j.put("state", GrabController.state)
        j.put("lastError", GrabController.lastError)
        j.put("version", VERSION)
        j.put("qqVersion", HostEnv.qqVersionName())
        j.put("uin", HostEnv.currentUin())
        j.put("jobId", GrabController.jobId)

        val s = GrabController.scan
        val sj = JSONObject()
        sj.put("state", s.state)
        sj.put("groupCode", s.groupCode.toString())
        sj.put("groupName", s.groupName)
        sj.put("groupsTotal", s.groupsTotal)
        sj.put("groupsDone", s.groupsDone)
        val gsArr = JSONArray()
        for (gs in GrabController.groupStats) {
            gsArr.put(
                JSONObject()
                    .put("code", gs.code.toString())
                    .put("name", gs.name)
                    .put("folders", gs.folders)
                    .put("files", gs.files)
                    .put("matched", gs.matched)
                    .put("matchedBytes", gs.matchedBytes)
                    .put("errors", gs.errors)
                    .put("ok", gs.ok),
            )
        }
        sj.put("groupStats", gsArr)
        sj.put("folders", s.folders)
        sj.put("foldersQueued", s.foldersQueued)
        sj.put("filesSeen", s.filesSeen)
        sj.put("matched", s.matched)
        sj.put("matchedBytes", s.matchedBytes)
        sj.put("currentFolder", s.currentFolder)
        sj.put("elapsedMs", s.elapsedMs)
        sj.put("errors", JSONArray(s.errors.takeLast(10)))
        // v1.3.4：较上次成功扫描的新增 / 消失 / 大小变化
        val delta = GrabController.scanDelta
        if (delta != null) {
            sj.put(
                "delta",
                JSONObject()
                    .put("available", true)
                    .put("added", delta.added.size)
                    .put("removed", delta.removed.size)
                    .put("changed", delta.changed.size),
            )
        } else {
            sj.put("delta", JSONObject().put("available", false))
        }
        // v1.4.7：整段统计用同一个命中快照，避免扫描收尾/下载切换时 byType、Top、重复统计来自不同列表
        val matchSnapshot = GrabController.matches
        val byType = JSONObject()
        for ((cat, pair) in ScanEngine.statsByCategory(matchSnapshot)) {
            byType.put(
                cat.key,
                JSONObject().put("count", pair.first).put("bytes", pair.second).put("label", cat.label),
            )
        }
        sj.put("byType", byType)
        // v1.2.0：命中文件扩展名 Top（最多 8 个）；v1.7.9 跟随上次扫描的 NFKC 开关
        val teArr = JSONArray()
        for ((ext, count) in ScanStats.topExtensions(matchSnapshot, 8, GrabController.lastConfig?.nfkc == true)) {
            teArr.put(JSONObject().put("ext", ext).put("count", count))
        }
        sj.put("topExts", teArr)
        // v1.3.0：命中文件上传者 Top（最多 8 个）
        val tuArr = JSONArray()
        for ((name, count) in ScanStats.topUploaders(matchSnapshot, 8)) {
            tuArr.put(JSONObject().put("name", name).put("count", count))
        }
        sj.put("topUploaders", tuArr)
        // v1.4.9：最大文件 Top（最多 5 个，按大小从大到小）
        val tlArr = JSONArray()
        for (m in ScanStats.topLargest(matchSnapshot, 5)) {
            tlArr.put(
                JSONObject()
                    .put("name", m.name)
                    .put("size", m.size)
                    .put("groupName", m.groupName),
            )
        }
        sj.put("topLargest", tlArr)
        // v1.5.0：文件夹 Top（最多 5 个，按 群号 + 所在文件夹 归组计数）
        val tfArr = JSONArray()
        for (fc in ScanStats.topFolders(matchSnapshot, 5)) {
            tfArr.put(
                JSONObject()
                    .put("folder", fc.folder)
                    .put("count", fc.count)
                    .put("groupCode", fc.groupCode.toString())
                    .put("groupName", fc.groupName),
            )
        }
        sj.put("topFolders", tfArr)
        // v1.6.0：下载次数 Top（最多 5 个，只统计下载次数 > 0 的命中文件）
        val tdArr = JSONArray()
        for (dc in ScanStats.topDownloads(matchSnapshot, 5)) {
            tdArr.put(
                JSONObject()
                    .put("name", dc.name)
                    .put("downloadTimes", dc.downloadTimes)
                    .put("groupCode", dc.groupCode.toString())
                    .put("groupName", dc.groupName),
            )
        }
        sj.put("topDownloads", tdArr)
        // v1.4.6：扫描汇总显示重复文件统计（按文件名 / 按 MD5）+ 已下载/未下载数量
        val dupName = ScanStats.duplicateStats(matchSnapshot, byMd5 = false)
        val dupMd5 = ScanStats.duplicateStats(matchSnapshot, byMd5 = true)
        sj.put(
            "duplicates",
            JSONObject()
                .put("nameGroups", dupName.groups).put("nameFiles", dupName.files)
                .put("md5Groups", dupMd5.groups).put("md5Files", dupMd5.files),
        )
        // v1.4.7 修复：没有命中时不要去拿 sinkOrNull()——AndroidFileSink 构造时会 detectMode() 在 Download
        // 建目录写 .write_probe；只打开 App / 只扫描不该碰保存目录（恢复 v1.2.1 的只读扫描行为）
        // v1.4.9 修复：有命中时也改成只读查台账（AndroidFileSink.isDownloadedReadOnly），
        // 不再为了统计「已下载/未下载」构造 sink、探测 Download；和 isDownloaded 同一口径
        if (matchSnapshot.isNotEmpty()) {
            val ctxCount = HostEnv.appContext
            val dc = ScanStats.doneCounts(matchSnapshot) { m ->
                ctxCount != null && AndroidFileSink.isDownloadedReadOnly(ctxCount, m.fileId)
            }
            sj.put("doneCount", dc.done)
            sj.put("undoneCount", dc.undone)
        }
        j.put("scan", sj)

        val d = GrabController.download
        val dj = JSONObject()
        dj.put("state", d.state)
        dj.put("total", d.total)
        dj.put("done", d.done)
        dj.put("failed", d.failed)
        dj.put("skipped", d.skipped)
        dj.put("bytesTotal", d.bytesTotal)
        dj.put("bytesDone", d.bytesDone)
        dj.put("current", JSONArray(d.current))
        dj.put("errors", JSONArray(d.errors))
        // v1.7.2：全量失败明细（不受最近 30 条限制，导出失败清单用；errors 继续只给界面展示最近 30 条）
        dj.put("allErrors", JSONArray(d.allErrors))
        dj.put("saveRoot", d.saveRoot)
        dj.put("mode", d.mode)
        j.put("download", dj)

        j.put("logs", JSONArray(GrabLog.snapshot().takeLast(80)))
        return j
    }

    private fun matches(req: JSONObject): JSONObject {
        val offset = req.optInt("offset", 0).coerceAtLeast(0)
        // v1.6.0：预览条数可选 100/200/500/1000，服务端上限同步放宽到 1000
        // v1.6.1 修复：请求没带 limit 时默认值对齐界面默认 200（之前是旧版 100，文档写默认 200）
        val limit = req.optInt("limit", PreviewLimit.DEFAULT).coerceIn(1, PreviewLimit.MAX)
        val arr = JSONArray()
        // v1.2.0：预览里标注「已下载」（v1.2.1 起和 exists 同口径：直写模式还会校验台账里记的文件真的还在）
        // v1.4.9：改走只读台账判定，预览轮询不构造 sink、不在 Download 建目录/写 .write_probe
        val ctxDone = HostEnv.appContext
        fun doneOf(m: MatchEntry): Boolean = ctxDone != null && AndroidFileSink.isDownloadedReadOnly(ctxDone, m.fileId)
        // v1.3.2：预览只看未下载——过滤掉本地已经有的命中（total 也变成过滤后的数量）
        // v1.7.0：新增「只看已下载」onlyDownloaded；两个开关同时为 true 时 onlyUndone 优先
        val all = GrabController.matches
        val onlyUndone = req.optBoolean("onlyUndone", false)
        val onlyDownloaded = req.optBoolean("onlyDownloaded", false)
        val base = when {
            onlyUndone -> ScanStats.onlyUndone(all) { m -> doneOf(m) }
            onlyDownloaded -> ScanStats.onlyDownloaded(all) { m -> doneOf(m) }
            else -> all
        }
        // v1.4.9：预览关键词筛选（在「只看未下载/只看已下载」之后过滤；total 是筛选后的数量）
        val filtered = PreviewFilter.filter(base, req.optString("query", ""))
        // v1.5.0：命中预览排序（只改展示顺序，在筛选之后排；空 / 不认识的 sort 保持默认原顺序）
        // v1.7.4 修复：「按扩展名」排序传入上次扫描的 NFKC 开关，全角点/全角后缀文件名和筛选/目录口径一致
        val list = PreviewSort.sort(filtered, req.optString("sort", ""), GrabController.lastConfig?.nfkc == true)
        val end = minOf(list.size, offset + limit)
        for (i in offset until end) {
            val m = list[i]
            val done = doneOf(m)
            arr.put(
                JSONObject()
                    .put("done", done)
                    .put("name", m.name)
                    .put("size", m.size)
                    .put("uploader", m.uploader)
                    .put("time", m.uploadTimeSec)
                    .put("folder", m.folderPath)
                    .put("category", m.category.key)
                    .put("categoryLabel", m.category.label)
                    .put("fileId", m.fileId)
                    .put("busId", m.busId)
                    .put("md5", m.md5)
                    .put("groupCode", m.groupCode.toString())
                    .put("group", m.groupName),
            )
        }
        return JSONObject().put("ok", true).put("total", list.size).put("offset", offset).put("items", arr)
    }
}
