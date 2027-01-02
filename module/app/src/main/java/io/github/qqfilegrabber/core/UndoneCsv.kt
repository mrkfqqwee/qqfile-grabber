package io.github.qqfilegrabber.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 未下载清单 CSV（v1.5.0）：
 * 把当前命中里「本地还没有下载过」的文件按扫描原顺序导出成一张表，方便先看清单再决定下载。
 * 已下载判定由调用方传入（和「预览只看还没下载」「未下载文件名」同一套台账口径）。
 * 带 UTF-8 BOM；字段做 CSV 转义。
 */
object UndoneCsv {
    const val HEADER = "序号,群号,群名,所在文件夹,文件名,大小(字节),上传者,上传时间,下载次数,MD5,文件ID"

    data class Row(
        val index: Int,
        val groupCode: Long,
        val groupName: String,
        val folderPath: String,
        val name: String,
        val size: Long,
        val uploader: String,
        val uploadTime: String,
        val downloadTimes: Int,
        val md5: String,
        val fileId: String,
    )

    fun rows(matches: List<MatchEntry>, isDone: (MatchEntry) -> Boolean): List<Row> {
        val out = ArrayList<Row>()
        var idx = 0
        for (m in matches) {
            if (isDone(m)) continue
            idx++
            out.add(
                Row(
                    index = idx,
                    groupCode = m.groupCode,
                    groupName = m.groupName,
                    folderPath = m.folderPath.ifBlank { "/" },
                    name = m.name,
                    size = m.size.coerceAtLeast(0L),
                    uploader = m.uploader,
                    uploadTime = timeText(m.uploadTimeSec),
                    downloadTimes = m.downloadTimes.coerceAtLeast(0),
                    md5 = m.md5,
                    fileId = m.fileId,
                ),
            )
        }
        return out
    }

    private fun timeText(sec: Long): String {
        // v1.7.36：秒级时间戳超出 Long/1000 时乘 1000 会溢出，按未知时间处理
        if (sec <= 0L || sec > Long.MAX_VALUE / 1000L) return "未知时间"
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(sec * 1000L))
        }.getOrDefault("未知时间")
    }

    fun build(matches: List<MatchEntry>, isDone: (MatchEntry) -> Boolean): String =
        buildRows(rows(matches, isDone))

    /** v1.5.1：由已经算好的行直接拼 CSV，避免调用方重复查一遍本地已下载台账导致行数与落盘内容不一致。 */
    fun buildRows(rows: List<Row>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows) {
            sb.append(r.index).append(',')
            sb.append(r.groupCode).append(',')
            sb.append(ManifestCsv.escape(r.groupName)).append(',')
            sb.append(ManifestCsv.escape(r.folderPath)).append(',')
            sb.append(ManifestCsv.escape(r.name)).append(',')
            sb.append(r.size).append(',')
            sb.append(ManifestCsv.escape(r.uploader)).append(',')
            sb.append(ManifestCsv.escape(r.uploadTime)).append(',')
            sb.append(r.downloadTimes).append(',')
            sb.append(ManifestCsv.escape(r.md5)).append(',')
            sb.append(ManifestCsv.escape(r.fileId)).append('\n')
        }
        return sb.toString()
    }
}
