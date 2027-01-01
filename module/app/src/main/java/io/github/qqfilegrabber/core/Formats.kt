package io.github.qqfilegrabber.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 小工具：大小/时间格式化、路径片段清洗。全部是纯 Kotlin，单元测试直接覆盖。 */
object Formats {
    private val ILLEGAL = Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]")

    /** 人类可读大小：B / KB / MB / GB / TB（保留两位小数，整数不带小数）。 */
    fun size(bytes: Long): String {
        if (bytes < 0) return "0 B"
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble() / 1024.0
        var idx = 0
        while (value >= 1024.0 && idx < units.size - 1) {
            value /= 1024.0
            idx++
        }
        return if (value >= 100) {
            String.format(Locale.US, "%.0f %s", value, units[idx])
        } else {
            String.format(Locale.US, "%.2f %s", value, units[idx])
        }
    }

    fun time(sec: Long): String {
        if (sec <= 0) return "-"
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        return fmt.format(Date(sec * 1000L))
    }

    /**
     * 清洗成可用的路径片段：替换 Windows/Android 非法字符与首尾空白。
     * blank 或全被替换成下划线时用 fallback；过长截断（保留前 80 个字符）。
     */
    fun pathSegment(raw: String?, fallback: String): String {
        var s = (raw ?: "").trim()
        s = ILLEGAL.replace(s, "_")
        s = s.trim('.', ' ')
        if (s.isEmpty() || s.all { it == '_' }) s = fallback
        if (s.length > 80) s = s.substring(0, 80).trimEnd()
        if (s.isEmpty()) s = fallback
        return s
    }

    /** 文件名清洗：保留扩展名（尽量），整体不超过 120 字符。 */
    fun fileName(raw: String?, fallback: String): String {
        var s = (raw ?: "").trim()
        s = ILLEGAL.replace(s, "_").trim('.', ' ')
        if (s.isEmpty()) s = fallback
        if (s.length > 120) {
            val ext = FileClassifier.extensionOf(s)
            if (ext.isNotEmpty() && ext.length <= 12) {
                val head = s.substring(0, 120 - ext.length - 1).trimEnd()
                s = "$head.$ext"
            } else {
                s = s.substring(0, 120).trimEnd()
            }
        }
        return s
    }

    /** 两段式群目录名：群名_群号，如「学习资料群_123456」。 */
    /** 时长：`95ms` → `0 秒`；`95300` → `1 分 35 秒`。 */
    fun duration(elapsedMs: Long): String {
        val sec = (elapsedMs.coerceAtLeast(0L)) / 1000L
        return if (sec < 60L) "$sec 秒" else "${sec / 60L} 分 ${sec % 60L} 秒"
    }

    fun groupDirName(groupName: String, groupCode: Long): String =
        pathSegment(groupName, "群") + "_" + groupCode

    /** 计算相对保存目录（默认按类型分目录）：<群名_群号>/<类型>。 */
    fun relativeDir(groupName: String, groupCode: Long, category: FileCategory): String =
        relativeDir(groupName, groupCode, category, DirLayout.CATEGORY, "", 0L)

    /**
     * 计算相对保存目录（v1.1.0 支持 4 种目录结构，v1.3.0 新增按扩展名，v1.3.2 新增按大小分档，见 [DirLayout]）：
     * - 按类型：<群名_群号>/<类型>
     * - 按上传者：<群名_群号>/<上传者>（空名字用「未知上传者」，非法字符清洗）
     * - 按上传年月：<群名_群号>/<yyyy-MM>（上传时间缺失用「未知时间」）
     * - 按扩展名：<群名_群号>/<扩展名小写>（无后缀用「无后缀」；[fileName] 不传时按无后缀算）
     * - 按大小：<群名_群号>/<大小档位>（见 [sizeBucket]；[sizeBytes] 不传按 0 算「小于1MB」）
     * - 不分目录：<群名_群号>
     */
    fun relativeDir(
        groupName: String,
        groupCode: Long,
        category: FileCategory,
        layout: DirLayout,
        uploader: String = "",
        uploadTimeSec: Long = 0L,
        fileName: String = "",
        sizeBytes: Long = 0L,
    ): String {
        val group = groupDirName(groupName, groupCode)
        return when (layout) {
            DirLayout.CATEGORY -> "$group/${category.label}"
            DirLayout.UPLOADER -> "$group/${pathSegment(uploader.ifBlank { "未知上传者" }, "未知上传者")}"
            DirLayout.MONTH -> "$group/${monthOf(uploadTimeSec)}"
            DirLayout.EXT -> {
                val ext = FileClassifier.extensionOf(fileName).lowercase(Locale.ROOT).ifEmpty { "无后缀" }
                "$group/${pathSegment(ext, "无后缀")}"
            }
            DirLayout.SIZE -> "$group/${sizeBucket(sizeBytes)}"
            DirLayout.FLAT -> group
        }
    }

    /** 文件大小档位（v1.3.2「按大小」目录结构用）：<1MB / 1-10MB / 10-100MB / ≥100MB；负数按 0 算。 */
    fun sizeBucket(sizeBytes: Long): String {
        val b = sizeBytes.coerceAtLeast(0L)
        val mb = 1024L * 1024L
        return when {
            b < mb -> "小于1MB"
            b < 10 * mb -> "1-10MB"
            b < 100 * mb -> "10-100MB"
            else -> "100MB以上"
        }
    }

    /**
     * 生成不重名的安全文件名（v1.3.3）：先用 [fileName] 清洗；如果 [relDir] 下的同名文件已经用过
     * （[used] 里存 `目录/文件小写名`），自动在扩展名前加 `(2)`、`(3)`……
     * 加序号前先按 120 字上限截断基名（<=12 位的扩展名保留），避免「已到 120 字的文件名 + (2)」撑破上限；
     * 重名判断仍忽略大小写。
     */
    fun uniqueFileName(rawName: String?, fallback: String, relDir: String, used: MutableSet<String>): String {
        fun keyOf(n: String): String = relDir + "/" + n.lowercase(Locale.ROOT)
        val name = fileName(rawName, fallback)
        if (used.add(keyOf(name))) return name
        val ext = FileClassifier.extensionOf(name)
        val keepExt = ext.isNotEmpty() && ext.length <= 12
        val base = if (keepExt) name.dropLast(ext.length + 1) else name
        val extPart = if (keepExt) ".$ext" else ""
        var i = 2
        while (true) {
            val suffix = "($i)"
            val maxBase = (120 - suffix.length - extPart.length).coerceAtLeast(1)
            val cut = if (base.length > maxBase) base.substring(0, maxBase).trimEnd('.', ' ') else base
            val head = cut.ifEmpty { "file" }
            val candidate = head + suffix + extPart
            if (used.add(keyOf(candidate))) return candidate
            i++
        }
    }

    /**
     * 保存文件名前缀（v1.3.2）：把前缀加在原文件名前面，支持 `{群名}` 占位（全角 `｛群名｝` 也认）。
     * 前缀为空（或只有空白）时原样返回；非法字符/长度由调用方随后交给 [fileName] 清洗。
     */
    fun prefixedFileName(prefix: String, groupName: String, fileName: String): String {
        val p = prefix.trim()
        if (p.isEmpty()) return fileName
        val g = groupName.trim()
        val resolved = p.replace("{群名}", g).replace("｛群名｝", g)
        return if (resolved.isEmpty()) fileName else resolved + fileName
    }

    /** 上传时间（秒）→ yyyy-MM；<=0 或无法格式化返回「未知时间」。 */
    fun monthOf(uploadTimeSec: Long): String {
        if (uploadTimeSec <= 0L) return "未知时间"
        return runCatching {
            SimpleDateFormat("yyyy-MM", Locale.US).format(Date(uploadTimeSec * 1000L))
        }.getOrDefault("未知时间")
    }

    /**
     * 文本类文件（清单 CSV / 运行日志 TXT）写到 MediaStore 时用的 MIME（v1.1.1 修复）：
     * `.csv`（不分大小写）→ `text/csv`，其余（`.txt` 日志等）→ `text/plain`。
     * 之前 writeText 的 MediaStore 分支固定写死 `text/csv`，导出的日志文件也被标成 CSV。
     */
    fun textMimeOf(fileName: String): String =
        if (fileName.endsWith(".csv", ignoreCase = true)) "text/csv" else "text/plain"
}
