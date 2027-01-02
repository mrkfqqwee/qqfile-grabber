package io.github.qqfilegrabber.core

/**
 * 按群统计 CSV（v1.4.9）：
 * 把多群扫描时每个群的结果统计导出成一张表（扫描目录数、读取文件数、命中数、命中体积、错误数、状态）。
 * 保持扫描时传入的群顺序；带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object GroupStatsCsv {
    const val HEADER = "群号,群名,状态,目录数,文件数,命中数,命中体积(字节),错误数"

    data class Row(
        val code: Long,
        val name: String,
        val status: String,
        val folders: Int,
        val files: Int,
        val matched: Int,
        val matchedBytes: Long,
        val errors: Int,
    )

    fun rows(stats: List<GroupStat>): List<Row> = stats.map { gs ->
        // v1.5.1 修复：GroupBatch 对「扫描完成但有目录读取出错」的群会把 ok 设为 false（errors>0），
        // 之前先判 !ok 导致永远显示「失败」，「部分出错」永远走不到；只要已有进度（目录/文件/命中）就算部分出错。
        val hasProgress = gs.folders > 0 || gs.files > 0 || gs.matched > 0
        val status = when {
            gs.errors > 0 && (gs.ok || hasProgress) -> "部分出错"
            !gs.ok || gs.errors > 0 -> "失败"
            else -> "正常"
        }
        Row(
            code = gs.code,
            name = gs.name,
            status = status,
            folders = gs.folders,
            files = gs.files,
            matched = gs.matched,
            matchedBytes = gs.matchedBytes,
            errors = gs.errors,
        )
    }

    fun build(stats: List<GroupStat>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(stats)) {
            sb.append(r.code).append(',')
            sb.append(ManifestCsv.escape(r.name)).append(',')
            sb.append(ManifestCsv.escape(r.status)).append(',')
            sb.append(r.folders).append(',')
            sb.append(r.files).append(',')
            sb.append(r.matched).append(',')
            sb.append(r.matchedBytes).append(',')
            sb.append(r.errors).append('\n')
        }
        return sb.toString()
    }
}
