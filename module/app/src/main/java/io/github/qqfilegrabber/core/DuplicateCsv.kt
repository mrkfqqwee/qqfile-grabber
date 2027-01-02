package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 重复文件清单 CSV（v1.4.8）：
 * 按当前扫描配置的判定方式（文件名 / MD5）把命中列表里「重复出现 ≥2 次」的条目单独导出，
 * 每行带判定方式、分组键、组内序号、组内数量，方便核对哪些文件重了、在哪个群/目录。
 * 和导出总清单一样带 UTF-8 BOM（Excel 直接打开不乱码）；没重复时 [Result.files] = 0。
 */
object DuplicateCsv {
    const val HEADER = "判定方式,分组键,组内序号,组内数量,文件名,大小(字节),群号,群名,上传者,上传时间,所在目录,类型,MD5,fileId"

    data class Result(val csv: String, val groups: Int, val files: Int) {
        val hasDuplicates: Boolean get() = files > 0
    }

    /**
     * @param matches 命中列表
     * @param byMd5 true = 按 MD5 归组（空 MD5 不参与）；false = 按文件名归组（去首尾空白、忽略大小写）
     */
    fun build(matches: List<MatchEntry>, byMd5: Boolean = false): Result {
        fun keyOf(m: MatchEntry): String? = if (byMd5) {
            m.md5.trim().lowercase(Locale.ROOT).ifEmpty { null }
        } else {
            m.name.trim().lowercase(Locale.ROOT).ifEmpty { null }
        }
        val counts = HashMap<String, Int>()
        for (m in matches) {
            val k = keyOf(m) ?: continue
            counts[k] = (counts[k] ?: 0) + 1
        }
        val mode = if (byMd5) "按MD5" else "按文件名"
        val seen = HashMap<String, Int>()
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        var groups = 0
        var files = 0
        for (m in matches) {
            val k = keyOf(m) ?: continue
            val total = counts[k] ?: 0
            if (total < 2) continue
            val idx = (seen[k] ?: 0) + 1
            seen[k] = idx
            if (idx == 1) groups++
            files++
            sb.append(mode).append(',')
            sb.append(ManifestCsv.escape(k)).append(',')
            sb.append(idx).append(',')
            sb.append(total).append(',')
            sb.append(ManifestCsv.escape(m.name)).append(',')
            sb.append(m.size.coerceAtLeast(0L)).append(',')
            sb.append(m.groupCode).append(',')
            sb.append(ManifestCsv.escape(m.groupName.ifBlank { "群" })).append(',')
            sb.append(ManifestCsv.escape(m.uploader)).append(',')
            sb.append(Formats.time(m.uploadTimeSec)).append(',')
            sb.append(ManifestCsv.escape(m.folderPath.ifEmpty { "/" })).append(',')
            sb.append(ManifestCsv.escape(m.category.label)).append(',')
            sb.append(ManifestCsv.escape(m.md5)).append(',')
            sb.append(ManifestCsv.escape(m.fileId)).append('\n')
        }
        return Result(sb.toString(), groups, files)
    }
}
