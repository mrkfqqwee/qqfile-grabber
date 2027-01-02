package io.github.qqfilegrabber.core

import java.text.Normalizer
import java.util.Locale

/**
 * 上传者 × 扩展名交叉统计 CSV（v1.7.19）：
 * 每位上传者各扩展名（扩展名小写；无后缀归「无后缀」，NFKC 开关和上次扫描保持一致）有多少文件、总大小，
 * 以及占该上传者文件数的比例（上传者内占比）。空上传者归「未知上传者」。
 * 排序：上传者合计文件数从多到少，同数量按上传者名字忽略大小写升序（未知上传者排最后）；
 * 同一上传者内文件数从多到少，同数量按扩展名升序（无后缀排最后）。带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object UploaderExtCsv {
    const val UNKNOWN_UPLOADER = ScanStats.UNKNOWN_UPLOADER_LABEL
    const val NO_EXT = ScanStats.NO_EXT_LABEL
    const val HEADER = "上传者,扩展名,文件数,总大小(字节),上传者内占比"

    data class Row(
        val uploader: String,
        val ext: String,
        val count: Int,
        val totalBytes: Long,
        val percent: String,
        val noExt: Boolean = false,
    )

    private class Acc(
        val rawUploader: String,
        val uploader: String,
        val rawExt: String,
        val ext: String,
        val noExt: Boolean,
        var count: Int = 0,
        var totalBytes: Long = 0L,
    )

    fun rows(matches: List<MatchEntry>, nfkc: Boolean = false): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<Pair<String, String>, Acc>()
        val uploaderTotals = HashMap<String, Int>()
        for (m in matches) {
            // v1.7.28 修复：按真实上传者（空白为空串）分组，真实名字「未知上传者」不再和空上传者合并
            val rawUploader = m.uploader.trim()
            val name = if (nfkc) Normalizer.normalize(m.name, Normalizer.Form.NFKC) else m.name
            // v1.7.26 修复：按真实扩展名（无后缀为空串）分组，真实扩展名「无后缀」不再和无后缀文件合并
            val rawExt = FileClassifier.extensionOf(name).lowercase(Locale.ROOT)
            val key = rawUploader to rawExt
            val a = map.getOrPut(key) {
                Acc(
                    rawUploader,
                    rawUploader.ifEmpty { UNKNOWN_UPLOADER },
                    rawExt,
                    rawExt.ifEmpty { NO_EXT },
                    rawExt.isEmpty(),
                )
            }
            a.count++
            a.totalBytes += m.size.coerceAtLeast(0L)
            uploaderTotals[rawUploader] = (uploaderTotals[rawUploader] ?: 0) + 1
        }
        return map.values.sortedWith(
            compareByDescending<Acc> { uploaderTotals[it.rawUploader] ?: it.count }
                .thenBy { if (it.rawUploader.isEmpty()) "\uFFFF" else it.rawUploader.lowercase(Locale.ROOT) }
                // v1.7.20 修复：大小写不同、合计文件数相同的上传者（如 Alice / alice）原来并列没有最终裁决，
                // 行序取决于 HashMap 遍历顺序；补原始上传者名（未知上传者仍排最后）保证每次导出一致。
                .thenBy { if (it.rawUploader.isEmpty()) "\uFFFF" else it.rawUploader }
                .thenByDescending { it.count }
                .thenBy { it.noExt }
                .thenBy { it.ext },
        ).map { a ->
            val total = uploaderTotals[a.rawUploader] ?: a.count
            val pct = if (total > 0) a.count * 100.0 / total else 0.0
            Row(
                uploader = a.uploader,
                ext = a.ext,
                count = a.count,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", pct),
                noExt = a.noExt,
            )
        }
    }

    fun build(matches: List<MatchEntry>, nfkc: Boolean = false): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches, nfkc)) {
            sb.append(ManifestCsv.escape(r.uploader)).append(',')
            sb.append(ManifestCsv.escape(r.ext)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
