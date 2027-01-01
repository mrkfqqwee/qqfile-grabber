package io.github.qqfilegrabber.core

/** 清单里的一行（扫描/下载结果都复用它）。 */
data class ManifestRow(
    val name: String,
    val size: Long,
    val uploader: String,
    val uploadTimeSec: Long,
    val folderPath: String,
    val category: String,
    val localPath: String = "",
    val md5: String = "",
    val fileId: String = "",
    val status: String = "",
    val error: String = "",
)

/** CSV 清单生成：UTF-8 BOM + 表头，Excel/WPS 直接打开不乱码。 */
object ManifestCsv {
    const val HEADER = "文件名,大小(字节),上传者,上传时间,所在目录,类型,本地路径,MD5,fileId,状态,备注"

    /**
     * 下载清单的「状态」列（v1.4.1 抽出，纯逻辑可单测）：失败优先于「文件在本地」——
     * 强制重新下载时旧文件还在盘上，本次重下失败不能再写成「已完成」。
     */
    fun statusOf(failed: Boolean, exists: Boolean, cancelled: Boolean): String = when {
        failed -> "失败"
        exists -> "已完成"
        cancelled -> "已取消"
        else -> "失败"
    }

    fun escape(s: String): String {
        val needQuote = s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        val body = s.replace("\"", "\"\"")
        return if (needQuote) "\"$body\"" else body
    }

    fun toCsv(rows: List<ManifestRow>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows) {
            sb.append(escape(r.name)).append(',')
            sb.append(r.size).append(',')
            sb.append(escape(r.uploader)).append(',')
            sb.append(Formats.time(r.uploadTimeSec)).append(',')
            sb.append(escape(r.folderPath.ifEmpty { "/" })).append(',')
            sb.append(escape(r.category)).append(',')
            sb.append(escape(r.localPath)).append(',')
            sb.append(r.md5).append(',')
            sb.append(escape(r.fileId)).append(',')
            sb.append(escape(r.status)).append(',')
            sb.append(escape(r.error)).append('\n')
        }
        return sb.toString()
    }

    /** 从扫描命中生成「仅扫描」清单行。 */
    fun rowsFromMatches(matches: List<MatchEntry>, status: String = "已命中"): List<ManifestRow> =
        matches.map { m ->
            ManifestRow(
                name = m.name,
                size = m.size,
                uploader = m.uploader,
                uploadTimeSec = m.uploadTimeSec,
                folderPath = m.folderPath,
                category = m.category.label,
                md5 = m.md5,
                fileId = m.fileId,
                status = status,
            )
        }
}
