package io.github.qqfilegrabber.core

/**
 * 总清单 CSV（v1.3.4）：把当前所有群的命中合并写成一个文件（保存根目录 总清单_时间.csv），
 * 比「导出扫描清单」（每个群各写一份到群目录）多出「群号、群名」两列，方便一眼看全部群的结果。
 */
object SummaryCsv {
    const val HEADER = "群号,群名,文件名,大小(字节),上传者,上传时间,所在目录,类型,MD5,fileId,状态"

    /**
     * v1.6.1 修复：重试失败项结束时自动导出总清单，用「上一次抓取的全量命中」而不是当前 GrabController.matches。
     * 用户抓取后又点了一次扫描的话，matches 已经是新扫描的命中，再拿来导出会写出不属于这次抓取的总清单；
     * 第一次抓取没有记录全量命中（空）时才退回本次重试任务对应的命中列表。
     */
    fun retryMatches(lastGrabMatches: List<MatchEntry>, tasks: List<DownloadTask>): List<MatchEntry> =
        lastGrabMatches.ifEmpty { tasks.map { it.match } }

    fun toCsv(matches: List<MatchEntry>, status: String = "已命中"): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (m in matches) {
            sb.append(m.groupCode).append(',')
            sb.append(ManifestCsv.escape(m.groupName.ifBlank { "群" })).append(',')
            sb.append(ManifestCsv.escape(m.name)).append(',')
            sb.append(m.size).append(',')
            sb.append(ManifestCsv.escape(m.uploader)).append(',')
            sb.append(Formats.time(m.uploadTimeSec)).append(',')
            sb.append(ManifestCsv.escape(m.folderPath.ifEmpty { "/" })).append(',')
            sb.append(ManifestCsv.escape(m.category.label)).append(',')
            sb.append(ManifestCsv.escape(m.md5)).append(',')
            sb.append(ManifestCsv.escape(m.fileId)).append(',')
            sb.append(ManifestCsv.escape(status)).append('\n')
        }
        return sb.toString()
    }
}
