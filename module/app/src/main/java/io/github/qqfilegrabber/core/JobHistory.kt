package io.github.qqfilegrabber.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 一条抓取/扫描任务的收尾记录（v1.0.8），只存摘要，供界面「最近抓取记录」展示。 */
data class JobRecord(
    val atSec: Long,
    val groups: Int,
    val matched: Int,
    val matchedBytes: Long,
    val done: Int,
    val skipped: Int,
    val failed: Int,
    val elapsedMs: Long,
    val state: String, // done / cancelled / error
    val kind: String = "grab", // grab = 扫描+下载；scan = 只扫描（v1.0.9）
)

/** 最近抓取记录：存 App 自己的 SharedPreferences，最多保留 [MAX_COUNT] 条，最新的在前。 */
object JobHistory {
    const val MAX_COUNT = 10
    const val PREFS_KEY = "job_history"
    const val LAST_JOB_KEY = "job_history_last_id"
    const val KIND_SCAN = "scan"
    const val KIND_GRAB = "grab"

    fun serialize(list: List<JobRecord>): String = buildString {
        for (r in list) {
            append(r.atSec).append('|').append(r.groups).append('|').append(r.matched).append('|')
                .append(r.matchedBytes).append('|').append(r.done).append('|').append(r.skipped).append('|')
                .append(r.failed).append('|').append(r.elapsedMs).append('|')
                .append(r.state.replace('|', ' ')).append('|')
                .append(r.kind.replace('|', ' ')).append('\n')
        }
    }

    /** 容错解析：每行 9 或 10 个字段（老记录没有第 10 列 kind，按 grab 处理）；坏行跳过；超过 [MAX_COUNT] 条只取前 [MAX_COUNT] 条。 */
    fun parse(raw: String?): List<JobRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        val out = ArrayList<JobRecord>()
        for (ln in raw.split('\n')) {
            val p = ln.trim().split('|')
            if (p.size < 9) continue
            val at = p[0].toLongOrNull() ?: continue
            val groups = p[1].toIntOrNull() ?: continue
            val matched = p[2].toIntOrNull() ?: continue
            val mb = p[3].toLongOrNull() ?: continue
            val done = p[4].toIntOrNull() ?: continue
            val skipped = p[5].toIntOrNull() ?: continue
            val failed = p[6].toIntOrNull() ?: continue
            val elapsed = p[7].toLongOrNull() ?: continue
            val state = p[8].trim().ifBlank { "done" }
            val kind = if (p.getOrNull(9)?.trim() == KIND_SCAN) KIND_SCAN else KIND_GRAB
            out.add(JobRecord(at, groups, matched, mb, done, skipped, failed, elapsed, state, kind))
        }
        return out.take(MAX_COUNT)
    }

    /** 新记录插到最前，最多保留 [MAX_COUNT] 条。 */
    fun add(list: List<JobRecord>, rec: JobRecord): List<JobRecord> = (listOf(rec) + list).take(MAX_COUNT)

    /**
     * 一行摘要：
     * - 抓取任务：`01-02 03:20 · 3 个群 · 命中 120 个（560.0 MB）· 完成 118 跳过 2 失败 0 · 用时 1 分 35 秒 · [已完成]`
     * - 只扫描任务（kind=scan，v1.0.9）：`01-02 03:20 · 3 个群 · 命中 120 个（560.0 MB）· 用时 1 分 35 秒 · [扫描完成]`
     */
    fun format(rec: JobRecord, locale: Locale = Locale.US): String {
        val time = SimpleDateFormat("MM-dd HH:mm", locale).format(Date(rec.atSec * 1000L))
        val isScan = rec.kind == KIND_SCAN
        val stateLabel = when (rec.state) {
            "cancelled" -> "已取消"
            "error" -> "出错"
            else -> if (isScan) "扫描完成" else "已完成"
        }
        val sb = StringBuilder()
            .append(time).append(" · ")
            .append(rec.groups).append(" 个群 · 命中 ").append(rec.matched)
            .append(" 个（").append(Formats.size(rec.matchedBytes)).append("）· ")
        if (!isScan) {
            sb.append("完成 ").append(rec.done)
                .append(" 跳过 ").append(rec.skipped).append(" 失败 ").append(rec.failed)
                .append(" · ")
        }
        return sb.append("用时 ").append(Formats.duration(rec.elapsedMs))
            .append(" · [").append(stateLabel).append(']')
            .toString()
    }
}
